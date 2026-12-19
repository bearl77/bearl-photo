package pl.bearl.photo.app.port;

import java.io.IOException;
import pl.bearl.photo.domain.PhotoFile;

/** Zmiany plików na karcie: tylko usuwanie pojedynczych plików zdjęć z zaakceptowanego planu. */
public interface CardFiles {

    /**
     * Czy plik na karcie jest taki sam jak przy wczytaniu folderu: istnieje, ma ten sam
     * rozmiar i tę samą datę zmiany. Inny plik nie zostanie usunięty.
     */
    boolean unchanged(PhotoFile file) throws IOException;

    /** Usuwa jeden plik z karty (nigdy folderu). */
    void delete(PhotoFile file) throws IOException;
}
