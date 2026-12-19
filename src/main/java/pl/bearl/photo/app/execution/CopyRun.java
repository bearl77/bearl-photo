package pl.bearl.photo.app.execution;

import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import pl.bearl.photo.app.UserText;
import pl.bearl.photo.app.archive.StoredFile;
import pl.bearl.photo.app.archive.TargetReport;
import pl.bearl.photo.app.port.ArchiveStore;
import pl.bearl.photo.app.port.ThumbnailMaker;
import pl.bearl.photo.domain.Photo;
import pl.bearl.photo.domain.archive.ArchiveLayout;
import pl.bearl.photo.domain.plan.Plan;
import pl.bearl.photo.domain.plan.PlanItem;

/**
 * Kopiowanie i weryfikacja (krok 12): zakłada folder docelowy i podfoldery,
 * kopiuje zachowane pliki do RAW i JPG, zapisuje miniaturki, a na końcu sprawdza,
 * że w archiwum jest komplet plików. Niczego nie usuwa z karty.
 *
 * <p>Błąd jednego pliku nie zatrzymuje kopiowania pozostałych, ale komplet nie
 * jest wtedy potwierdzony, więc usuwanie z karty się nie rozpocznie.
 */
public final class CopyRun {

    private final ArchiveStore store;
    private final ThumbnailMaker thumbnails;
    private final Path target;
    private final List<PlanItem> items;
    private final Set<PlanItem> duplicates;
    private final Set<PlanItem> doneBefore;

    /**
     * @param plan    zaakceptowany plan
     * @param report  wynik sprawdzenia folderu docelowego (duplikaty)
     * @param skipped zdjęcia pominięte w E6: nic z nich nie jest kopiowane
     */
    public CopyRun(ArchiveStore store, ThumbnailMaker thumbnails, Plan plan, TargetReport report, Set<Photo> skipped) {
        this(store, thumbnails, plan, report, skipped, Set.of());
    }

    /**
     * Wznowienie planu: pozycje z {@code doneBefore} zostały wykonane przed przerwaniem.
     * Nie są kopiowane ponownie, ale sprawdzenie kompletu obejmuje i je.
     */
    public CopyRun(ArchiveStore store, ThumbnailMaker thumbnails, Plan plan, TargetReport report, Set<Photo> skipped,
                   Set<PlanItem> doneBefore) {
        this.store = store;
        this.doneBefore = Set.copyOf(doneBefore);
        this.thumbnails = thumbnails;
        this.target = report.target();
        this.duplicates = new HashSet<>(report.duplicates());
        this.items = plan.includedItems().stream()
                .filter(item -> item instanceof PlanItem.CopyFile || item instanceof PlanItem.WriteThumbnail)
                .filter(item -> !skipped.contains(item.photo()))
                .toList();
    }

    /** Liczba plików do zapisania w archiwum (bez duplikatów). */
    public int filesToWrite() {
        return (int) items.stream().filter(this::toWrite).count();
    }

    /**
     * Wykonuje kopiowanie. {@code cancelled} jest sprawdzane przed każdym plikiem:
     * przerwanie kończy pracę po bieżącym pliku.
     */
    public CopyResult run(Consumer<CopyProgress> progress, BooleanSupplier cancelled) throws IOException {
        for (String name : ArchiveLayout.SUBFOLDERS) {
            store.createFolders(target.resolve(name));
        }
        var toWrite = items.stream().filter(this::toWrite).toList();
        long totalBytes = toWrite.stream().mapToLong(PlanItem::size).sum();
        var tracker = new Tracker(progress, toWrite.size(), totalBytes);
        var outcomes = new ArrayList<ItemOutcome>();
        boolean stopped = false;
        for (PlanItem item : items) {
            Path file = ArchiveLayout.targetOf(item, target).orElseThrow();
            if (doneBefore.contains(item)) {
                outcomes.add(new ItemOutcome(item, file, ItemOutcome.Status.DONE_BEFORE, UserText.NONE));
                continue;
            }
            if (duplicates.contains(item)) {
                outcomes.add(new ItemOutcome(item, file, ItemOutcome.Status.DUPLICATE, UserText.NONE));
                continue;
            }
            if (stopped || cancelled.getAsBoolean()) {
                stopped = true;
                outcomes.add(new ItemOutcome(item, file, ItemOutcome.Status.NOT_DONE, UserText.NONE));
                continue;
            }
            outcomes.add(write(item, file, tracker));
        }
        tracker.finish();
        return new CopyResult(stopped ? outcomes : verifyAll(outcomes), stopped);
    }

    private boolean toWrite(PlanItem item) {
        return !duplicates.contains(item) && !doneBefore.contains(item);
    }

    private ItemOutcome write(PlanItem item, Path file, Tracker tracker) {
        tracker.start(item.fileName());
        long before = tracker.doneBytes;
        try {
            switch (item) {
                case PlanItem.CopyFile copy -> store.copyVerified(copy.file().path(), file, tracker::add);
                case PlanItem.WriteThumbnail thumbnail ->
                        store.writeVerified(thumbnails.archiveThumbnail(thumbnail.source().path()), file);
                case PlanItem.DeleteFromCard delete -> throw new IllegalArgumentException("Usuwanie to krok 13");
            }
            return new ItemOutcome(item, file, ItemOutcome.Status.COPIED, UserText.NONE);
        } catch (FileAlreadyExistsException e) {
            return new ItemOutcome(item, file, ItemOutcome.Status.FAILED, UserText.of("problem.copy.exists"));
        } catch (ArchiveStore.VerificationException e) {
            return new ItemOutcome(item, file, ItemOutcome.Status.FAILED, UserText.of("problem.copy.checksum"));
        } catch (IOException | RuntimeException e) {
            return new ItemOutcome(item, file, ItemOutcome.Status.FAILED, UserText.from(e));
        } finally {
            tracker.done(item.size() - (tracker.doneBytes - before));
        }
    }

    /**
     * Sprawdzenie kompletu: każdy plik, który ma być w archiwum, istnieje. Kopie mają
     * rozmiar oryginału (ich sumy sprawdzono przy zapisie, duplikatów w kroku 11).
     */
    private List<ItemOutcome> verifyAll(List<ItemOutcome> outcomes) {
        var verified = new ArrayList<ItemOutcome>();
        for (ItemOutcome outcome : outcomes) {
            if (!outcome.ok()) {
                verified.add(outcome);
                continue;
            }
            UserText problem = check(outcome);
            verified.add(problem == null ? outcome
                    : new ItemOutcome(outcome.item(), outcome.target(), ItemOutcome.Status.FAILED, problem));
        }
        return verified;
    }

    private UserText check(ItemOutcome outcome) {
        try {
            Optional<StoredFile> stored = store.find(outcome.target());
            if (stored.isEmpty()) {
                return UserText.of("problem.copy.missing");
            }
            if (outcome.item() instanceof PlanItem.CopyFile copy && stored.get().size() != copy.size()) {
                return UserText.of("problem.copy.size");
            }
            return null;
        } catch (IOException e) {
            return UserText.from(e);
        }
    }

    /** Liczy postęp i przekazuje go dalej. */
    private static final class Tracker {
        private final Consumer<CopyProgress> listener;
        private final int totalFiles;
        private final long totalBytes;
        private int doneFiles;
        private long doneBytes;
        private String current = "";

        Tracker(Consumer<CopyProgress> listener, int totalFiles, long totalBytes) {
            this.listener = listener;
            this.totalFiles = totalFiles;
            this.totalBytes = totalBytes;
            publish();
        }

        void start(String name) {
            current = name;
            publish();
        }

        void add(long bytes) {
            doneBytes += bytes;
            publish();
        }

        /** Plik skończony; {@code rest} to bajty, których nie zgłosiło kopiowanie (np. miniaturka). */
        void done(long rest) {
            doneFiles++;
            doneBytes += Math.max(0, rest);
            publish();
        }

        void finish() {
            current = "";
            publish();
        }

        private void publish() {
            listener.accept(new CopyProgress(doneFiles, totalFiles, doneBytes, totalBytes, current));
        }
    }
}
