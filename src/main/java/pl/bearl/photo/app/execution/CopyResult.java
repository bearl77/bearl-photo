package pl.bearl.photo.app.execution;

import java.util.List;

/**
 * Wynik kopiowania.
 *
 * @param outcomes  wynik każdej pozycji, w kolejności planu
 * @param cancelled czy użytkownik przerwał kopiowanie
 */
public record CopyResult(List<ItemOutcome> outcomes, boolean cancelled) {

    public CopyResult {
        outcomes = List.copyOf(outcomes);
    }

    /**
     * Komplet potwierdzony: wszystkie pliki są w archiwum i zgadzają się z oryginałami.
     * Tylko wtedy wolno usuwać pliki z karty (krok 13).
     */
    public boolean complete() {
        return !cancelled && outcomes.stream().allMatch(ItemOutcome::ok);
    }

    public long count(ItemOutcome.Status status) {
        return outcomes.stream().filter(outcome -> outcome.status() == status).count();
    }

    public List<ItemOutcome> failures() {
        return outcomes.stream().filter(outcome -> outcome.status() == ItemOutcome.Status.FAILED).toList();
    }
}
