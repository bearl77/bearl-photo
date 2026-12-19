package pl.bearl.photo.app.execution;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import pl.bearl.photo.app.UserText;
import pl.bearl.photo.app.archive.StoredFile;
import pl.bearl.photo.app.port.ArchiveStore;
import pl.bearl.photo.app.port.CardFiles;
import pl.bearl.photo.domain.Photo;
import pl.bearl.photo.domain.PhotoFile;
import pl.bearl.photo.domain.plan.Plan;
import pl.bearl.photo.domain.plan.PlanItem;

/**
 * Usuwanie plików z karty (krok 13). Zaczyna się wyłącznie po potwierdzonym
 * komplecie kopii w archiwum, a przed każdym plikiem sprawdza jeszcze raz:
 *
 * <ul>
 *   <li>plik na karcie jest tym samym plikiem, który był w planie (rozmiar, data),</li>
 *   <li>zdjęcie ma w archiwum zachowaną wersję o rozmiarze oryginału.</li>
 * </ul>
 *
 * <p>Gdy któryś warunek nie jest spełniony, plik zostaje na karcie, a problem trafia
 * do wyniku. Usuwane są tylko pliki z pozycji planu: żadnych folderów ani innych plików.
 */
public final class DeleteRun {

    private final CardFiles card;
    private final ArchiveStore archive;
    private final List<PlanItem.DeleteFromCard> items;
    /** Zachowana wersja każdego archiwizowanego zdjęcia i jej plik w archiwum. */
    private final Map<Photo, ItemOutcome> keptCopies = new HashMap<>();

    /**
     * @throws IllegalStateException gdy kopiowanie nie potwierdziło kompletu plików
     */
    public DeleteRun(CardFiles card, ArchiveStore archive, Plan plan, CopyResult copied, Set<Photo> skipped) {
        this(card, archive, plan, copied, skipped, Set.of());
    }

    /** Wznowienie planu: pliki z {@code doneBefore} usunięto już przed przerwaniem. */
    public DeleteRun(CardFiles card, ArchiveStore archive, Plan plan, CopyResult copied, Set<Photo> skipped,
                     Set<PlanItem> doneBefore) {
        if (!copied.complete()) {
            throw new IllegalStateException("Usuwanie z karty wymaga potwierdzonego kompletu plików w archiwum");
        }
        this.card = card;
        this.archive = archive;
        for (ItemOutcome outcome : copied.outcomes()) {
            if (outcome.item() instanceof PlanItem.CopyFile) {
                keptCopies.put(outcome.item().photo(), outcome);
            }
        }
        this.items = plan.includedItems().stream()
                .filter(item -> item instanceof PlanItem.DeleteFromCard)
                .map(item -> (PlanItem.DeleteFromCard) item)
                .filter(item -> !skipped.contains(item.photo()))
                .filter(item -> !doneBefore.contains(item))
                .toList();
    }

    public int filesToDelete() {
        return items.size();
    }

    /** Usuwa pliki; {@code cancelled} jest sprawdzane przed każdym plikiem. */
    public DeleteResult run(Consumer<CopyProgress> progress, BooleanSupplier cancelled) {
        var outcomes = new ArrayList<DeleteOutcome>();
        long totalBytes = items.stream().mapToLong(PlanItem::size).sum();
        long doneBytes = 0;
        boolean stopped = false;
        for (int i = 0; i < items.size(); i++) {
            PlanItem.DeleteFromCard item = items.get(i);
            if (stopped || cancelled.getAsBoolean()) {
                stopped = true;
                outcomes.add(new DeleteOutcome(item, DeleteOutcome.Status.NOT_DONE, UserText.NONE));
                continue;
            }
            progress.accept(new CopyProgress(i, items.size(), doneBytes, totalBytes, item.fileName()));
            outcomes.add(delete(item));
            doneBytes += item.size();
        }
        progress.accept(new CopyProgress(items.size(), items.size(), totalBytes, totalBytes, ""));
        return new DeleteResult(outcomes, stopped);
    }

    private DeleteOutcome delete(PlanItem.DeleteFromCard item) {
        try {
            UserText problem = check(item);
            if (problem != null) {
                return new DeleteOutcome(item, DeleteOutcome.Status.FAILED, problem);
            }
            card.delete(item.file());
            return new DeleteOutcome(item, DeleteOutcome.Status.DELETED, UserText.NONE);
        } catch (IOException | RuntimeException e) {
            return new DeleteOutcome(item, DeleteOutcome.Status.FAILED, UserText.from(e));
        }
    }

    /** Powód, dla którego pliku nie wolno usunąć, albo {@code null}. */
    private UserText check(PlanItem.DeleteFromCard item) throws IOException {
        if (!card.unchanged(item.file())) {
            return UserText.of("problem.delete.changed");
        }
        if (item.reason() == PlanItem.DeleteReason.MARKED) {
            return null; // zdjęcie oznaczone do usunięcia nie ma trafić do archiwum
        }
        ItemOutcome kept = keptCopies.get(item.photo());
        if (kept == null || !kept.ok()) {
            return UserText.of("problem.delete.noKeptCopy");
        }
        PhotoFile original = ((PlanItem.CopyFile) kept.item()).file();
        Optional<StoredFile> stored = archive.find(kept.target());
        if (stored.isEmpty() || stored.get().size() != original.size()) {
            return UserText.of("problem.delete.keptCopyChanged", kept.target());
        }
        return null;
    }
}
