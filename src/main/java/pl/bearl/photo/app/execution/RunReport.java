package pl.bearl.photo.app.execution;

import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import pl.bearl.photo.app.UserText;
import pl.bearl.photo.domain.Photo;
import pl.bearl.photo.domain.plan.PlanItem;

/**
 * Raport z wykonania planu (krok 14): co trafiło do archiwum, co usunięto z karty,
 * co pominięto i jakie były błędy.
 *
 * @param source          folder na karcie
 * @param target          folder docelowy, tak jak go wpisano (np. {@code smb://nas/zdjecia/Styczeń2026})
 * @param targetRoot      folder docelowy w systemie plików (do otwarcia w menedżerze plików)
 * @param ending          jak zakończyło się wykonanie
 * @param asRaw           zdjęcia w archiwum jako RAW (skopiowane albo już wcześniej obecne)
 * @param asJpg           zdjęcia w archiwum jako JPG
 * @param thumbnails      miniaturki w archiwum
 * @param copiedFiles     pliki zapisane teraz (kopie i miniaturki)
 * @param duplicatePhotos zdjęcia pominięte, bo ta sama kopia już była w archiwum
 * @param copiedBytes     rozmiar skopiowanych plików zdjęć
 * @param deletedFiles    pliki usunięte z karty (także przed przerwaniem, przy wznowieniu)
 * @param skippedPhotos   zdjęcia pominięte w kroku 11 (konflikt nazw); zostały na karcie
 * @param problems        pliki, przy których wystąpił błąd, i ogólne błędy wykonania
 * @param elapsed         czas wykonania
 */
public record RunReport(String source, String target, Path targetRoot, Ending ending,
                        long asRaw, long asJpg, long thumbnails, long copiedFiles, long duplicatePhotos,
                        long copiedBytes, long deletedFiles, List<String> skippedPhotos, List<Problem> problems,
                        Duration elapsed) {

    public RunReport {
        Objects.requireNonNull(source);
        Objects.requireNonNull(target);
        Objects.requireNonNull(targetRoot);
        Objects.requireNonNull(ending);
        skippedPhotos = List.copyOf(skippedPhotos);
        problems = List.copyOf(problems);
        Objects.requireNonNull(elapsed);
    }

    /** Jak zakończyło się wykonanie planu. */
    public enum Ending {
        /** Wszystko skopiowane i sprawdzone, pliki z planu usunięte z karty. */
        COMPLETE,
        /** Wszystko skopiowane i sprawdzone; karta zostaje bez zmian (wybór użytkownika). */
        CARD_KEPT,
        /** Kopiowanie przerwane przez użytkownika; nic nie usunięto z karty. */
        COPY_CANCELLED,
        /** Kopiowanie nie potwierdziło kompletu; nic nie usunięto z karty. */
        COPY_FAILED,
        /** Usuwanie z karty przerwane przez użytkownika. */
        DELETE_CANCELLED,
        /** Część plików nie została usunięta z karty. */
        DELETE_FAILED;

        /** Czy archiwizacja przebiegła w całości, więc kartę można odłączyć od razu. */
        public boolean finished() {
            return this == COMPLETE || this == CARD_KEPT;
        }
    }

    /** Plik (albo pusty tekst przy błędzie ogólnym) i opis problemu. */
    public record Problem(String file, UserText error) {
    }

    /**
     * Dane potrzebne do raportu, znane przed wykonaniem planu.
     *
     * @param doneBefore pozycje wykonane przed przerwaniem (przy wznowieniu z pliku), inaczej pusty zbiór
     */
    public record Context(String source, String target, Path targetRoot, Set<Photo> skipped, Set<PlanItem> doneBefore) {
        public Context {
            skipped = Set.copyOf(skipped);
            doneBefore = Set.copyOf(doneBefore);
        }

        public Context(String source, String target, Path targetRoot, Set<Photo> skipped) {
            this(source, target, targetRoot, skipped, Set.of());
        }
    }

    /**
     * Składa raport z wyników kopiowania i usuwania.
     *
     * @param copy   wynik kopiowania; pusty, gdy kopiowanie przerwał błąd ogólny
     * @param delete wynik usuwania; pusty, gdy usuwania nie było
     * @param error  błąd ogólny (np. utrata połączenia z folderem sieciowym), jeśli wystąpił
     */
    public static RunReport of(Context context, Ending ending, Optional<CopyResult> copy, Optional<DeleteResult> delete,
                               Optional<UserText> error, Duration elapsed) {
        List<ItemOutcome> copied = copy.map(CopyResult::outcomes).orElse(List.of());
        var raw = new HashSet<Photo>();
        var jpg = new HashSet<Photo>();
        var duplicates = new HashSet<Photo>();
        long thumbnails = 0;
        long copiedFiles = 0;
        long copiedBytes = 0;
        var problems = new ArrayList<Problem>();
        for (ItemOutcome outcome : copied) {
            if (outcome.status() == ItemOutcome.Status.FAILED) {
                problems.add(new Problem(outcome.target().toString(), outcome.error()));
            }
            if (!outcome.ok()) {
                continue;
            }
            if (outcome.status() == ItemOutcome.Status.COPIED) {
                copiedFiles++;
            }
            switch (outcome.item()) {
                case PlanItem.CopyFile file -> {
                    (file.folder() == PlanItem.ArchiveFolder.RAW ? raw : jpg).add(file.photo());
                    if (outcome.status() == ItemOutcome.Status.DUPLICATE) {
                        duplicates.add(file.photo());
                    } else if (outcome.status() == ItemOutcome.Status.COPIED) {
                        copiedBytes += file.size();
                    }
                }
                case PlanItem.WriteThumbnail thumbnail -> thumbnails++;
                case PlanItem.DeleteFromCard ignored -> { }
            }
        }
        long deleted = delete.map(result -> result.count(DeleteOutcome.Status.DELETED)).orElse(0L)
                + context.doneBefore().stream().filter(item -> item instanceof PlanItem.DeleteFromCard).count();
        delete.ifPresent(result -> result.failures().forEach(failure ->
                problems.add(new Problem(failure.item().file().path().toString(), failure.error()))));
        error.ifPresent(message -> problems.add(new Problem("", message)));
        List<String> skipped = context.skipped().stream()
                .sorted(Comparator.comparing(Photo::name))
                .map(RunReport::describe)
                .collect(Collectors.toList());
        return new RunReport(context.source(), context.target(), context.targetRoot(), ending,
                raw.size(), jpg.size(), thumbnails, copiedFiles, duplicates.size(), copiedBytes, deleted,
                skipped, problems, elapsed);
    }

    /** „IMG_4106 (CR3, JPG)” albo „IMG_4107 (JPG)”. */
    private static String describe(Photo photo) {
        return photo.name() + (photo.hasRaw() ? " (CR3, JPG)" : " (JPG)");
    }

    /** Wszystkie zdjęcia w archiwum (RAW i JPG). */
    public long archivedPhotos() {
        return asRaw + asJpg;
    }
}
