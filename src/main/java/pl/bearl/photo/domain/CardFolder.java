package pl.bearl.photo.domain;

import java.nio.file.Path;
import java.util.Objects;
import java.util.Optional;

/**
 * Folder ze zdjęciami w DCIM, np. {@code 100CANON}.
 *
 * @param path       pełna ścieżka folderu
 * @param photoCount liczba zdjęć, czyli plików JPG (zgodnie z analizą to JPG wyznacza listę zdjęć)
 * @param totalSize  łączny rozmiar plików zdjęć (JPG i RAW) w bajtach
 * @param dates      dni, z których pochodzą zdjęcia (według dat plików); pusty dla folderu bez zdjęć
 */
public record CardFolder(Path path, int photoCount, long totalSize, Optional<DateRange> dates) {

    public CardFolder {
        Objects.requireNonNull(path, "path");
        Objects.requireNonNull(dates, "dates");
        if (photoCount < 0 || totalSize < 0) {
            throw new IllegalArgumentException("Liczba zdjęć i rozmiar nie mogą być ujemne: " + path);
        }
    }

    /** Nazwa folderu, np. {@code 100CANON}. */
    public String name() {
        return path.getFileName().toString();
    }
}
