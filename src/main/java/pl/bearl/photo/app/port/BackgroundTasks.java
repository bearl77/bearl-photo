package pl.bearl.photo.app.port;

import java.util.concurrent.Callable;
import java.util.function.Consumer;

/**
 * Uruchamia pracę w tle i oddaje wynik w wątku okna.
 *
 * <p>Modele widoków korzystają z tego interfejsu zamiast bezpośrednio z wątków
 * JavaFX. W testach podstawiamy wersję, która wykonuje pracę od razu, w tym
 * samym wątku, więc testy nie potrzebują uruchomionego okna.
 */
public interface BackgroundTasks {

    /**
     * Wykonuje {@code work} w tle. Po zakończeniu wywołuje {@code onSuccess}
     * z wynikiem albo {@code onError} z błędem, zawsze w wątku okna.
     */
    <T> void run(Callable<T> work, Consumer<T> onSuccess, Consumer<Throwable> onError);

    /**
     * Wykonuje {@code action} w wątku okna. Praca w tle używa tego do pokazywania
     * postępu w trakcie działania (np. kopiowania kolejnych plików).
     */
    void onUiThread(Runnable action);
}
