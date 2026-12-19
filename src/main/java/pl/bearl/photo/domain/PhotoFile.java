package pl.bearl.photo.domain;

import java.nio.file.Path;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

/**
 * Jeden plik zdjęcia na karcie: RAW albo JPG.
 *
 * @param path         pełna ścieżka pliku
 * @param format       format rozpoznany po rozszerzeniu
 * @param size         rozmiar w bajtach
 * @param lastModified data ostatniej zmiany pliku (przy kopiowaniu się nie zmienia)
 */
public record PhotoFile(Path path, FileFormat format, long size, Instant lastModified) {

    public PhotoFile {
        Objects.requireNonNull(path, "path");
        Objects.requireNonNull(format, "format");
        Objects.requireNonNull(lastModified, "lastModified");
        if (size < 0) {
            throw new IllegalArgumentException("Rozmiar pliku nie może być ujemny: " + path);
        }
    }

    /**
     * Tworzy plik zdjęcia, jeśli rozszerzenie wskazuje na RAW lub JPG.
     * Dla innych plików (np. filmów) zwraca pusty wynik.
     */
    public static Optional<PhotoFile> of(Path path, long size, Instant lastModified) {
        return FileFormat.fromFileName(path.getFileName().toString())
                .map(format -> new PhotoFile(path, format, size, lastModified));
    }

    /** Nazwa pliku bez rozszerzenia, np. {@code IMG_0001} dla {@code IMG_0001.CR3}. */
    public String baseName() {
        String name = path.getFileName().toString();
        return name.substring(0, name.lastIndexOf('.'));
    }

    /** Folder, w którym leży plik. */
    public Path folder() {
        return path.getParent();
    }
}
