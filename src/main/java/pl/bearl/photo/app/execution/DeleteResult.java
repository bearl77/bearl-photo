package pl.bearl.photo.app.execution;

import java.util.List;

/**
 * Wynik usuwania z karty.
 *
 * @param outcomes  wynik każdej pozycji, w kolejności planu
 * @param cancelled czy użytkownik przerwał usuwanie
 */
public record DeleteResult(List<DeleteOutcome> outcomes, boolean cancelled) {

    public DeleteResult {
        outcomes = List.copyOf(outcomes);
    }

    public long count(DeleteOutcome.Status status) {
        return outcomes.stream().filter(outcome -> outcome.status() == status).count();
    }

    public List<DeleteOutcome> failures() {
        return outcomes.stream().filter(outcome -> outcome.status() == DeleteOutcome.Status.FAILED).toList();
    }

    /** Wszystko usunięte, bez błędów i bez przerwania. */
    public boolean complete() {
        return !cancelled && outcomes.stream().allMatch(outcome -> outcome.status() == DeleteOutcome.Status.DELETED);
    }
}
