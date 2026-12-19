package pl.bearl.photo.app.execution;

import java.nio.file.Path;
import pl.bearl.photo.app.UserText;
import pl.bearl.photo.domain.plan.PlanItem;

/**
 * Wynik jednej pozycji kopiowania.
 *
 * @param item   pozycja planu (kopia pliku albo miniaturka)
 * @param target plik w archiwum
 * @param status co się stało
 * @param error  opis błędu dla {@link Status#FAILED}, inaczej {@link UserText#NONE}
 */
public record ItemOutcome(PlanItem item, Path target, Status status, UserText error) {

    public enum Status {
        /** Skopiowane i sprawdzone sumą kontrolną. */
        COPIED,
        /** Ten sam plik już był w archiwum (sprawdzone sumą w kroku 11). */
        DUPLICATE,
        /** Nie udało się: brak kopii albo niezgodna suma. */
        FAILED,
        /** Nie wykonano, bo kopiowanie przerwano. */
        NOT_DONE,
        /** Wykonane przed przerwaniem, w poprzednim uruchomieniu planu (wznowienie z pliku). */
        DONE_BEFORE
    }

    public boolean ok() {
        return status == Status.COPIED || status == Status.DUPLICATE || status == Status.DONE_BEFORE;
    }
}
