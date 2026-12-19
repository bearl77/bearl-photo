package pl.bearl.photo.app.port;

import java.util.List;
import pl.bearl.photo.domain.Card;
import pl.bearl.photo.domain.CardFolder;
import pl.bearl.photo.domain.PhotoFile;

/**
 * Dostęp do kart podłączonych do komputera.
 *
 * <p>Interfejs (port) pozwala testować logikę bez prawdziwej karty: w testach
 * podstawiamy katalog tymczasowy, w aplikacji system plików.
 */
public interface CardScanner {

    /** Podłączone nośniki, na których jest folder DCIM. */
    List<Card> findCards();

    /** Foldery ze zdjęciami w DCIM wybranej karty, posortowane według nazwy. */
    List<CardFolder> listFolders(Card card);

    /** Pliki zdjęć (RAW i JPG) w folderze; inne pliki są pomijane. */
    List<PhotoFile> listPhotoFiles(CardFolder folder);
}
