package pl.bearl.photo.app.port;

import java.io.IOException;
import java.nio.file.Path;

/** Bezpieczne odłączenie karty (krok 15): po nim kartę można wyjąć z czytnika. */
public interface CardEject {

    /**
     * Odłącza nośnik, na którym leży podana ścieżka (np. folder zdjęć na karcie).
     *
     * @throws IOException gdy systemu nie udało się odłączyć nośnika (np. jest jeszcze używany)
     */
    void eject(Path onCard) throws IOException;
}
