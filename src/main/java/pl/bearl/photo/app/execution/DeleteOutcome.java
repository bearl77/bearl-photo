package pl.bearl.photo.app.execution;

import pl.bearl.photo.app.UserText;
import pl.bearl.photo.domain.plan.PlanItem;

/**
 * Wynik usunięcia jednego pliku z karty.
 *
 * @param item   pozycja planu
 * @param status co się stało
 * @param error  opis błędu dla {@link Status#FAILED}, inaczej {@link UserText#NONE}
 */
public record DeleteOutcome(PlanItem.DeleteFromCard item, Status status, UserText error) {

    public enum Status {
        /** Usunięty z karty. */
        DELETED,
        /** Nie usunięty: plik zmienił się, brak kopii w archiwum albo błąd systemu plików. */
        FAILED,
        /** Nie wykonano, bo usuwanie przerwano. */
        NOT_DONE
    }
}
