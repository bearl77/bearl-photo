package pl.bearl.photo.domain;

import java.util.List;

/**
 * Wynik łączenia plików w zdjęcia.
 *
 * @param photos    zdjęcia posortowane według nazwy
 * @param unmatched pliki, których nie dało się przypisać do zdjęcia: RAW bez
 *                  JPG albo drugi plik o tej samej nazwie i formacie (np.
 *                  {@code IMG_0001.JPG} i {@code IMG_0001.JPEG}). Aplikacja ich
 *                  nie kopiuje ani nie usuwa, tylko pokazuje użytkownikowi.
 */
public record PairingResult(List<Photo> photos, List<PhotoFile> unmatched) {

    public PairingResult {
        photos = List.copyOf(photos);
        unmatched = List.copyOf(unmatched);
    }

    /** Łączny rozmiar plików wszystkich zdjęć (bez plików nieprzypisanych). */
    public long totalSize() {
        return photos.stream().mapToLong(Photo::totalSize).sum();
    }
}
