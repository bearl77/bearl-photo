package pl.bearl.photo.app.archive;

import java.nio.file.Path;
import java.time.Instant;

/**
 * Plik, który już jest w folderze docelowym.
 *
 * @param path         pełna ścieżka pliku w archiwum
 * @param size         rozmiar w bajtach
 * @param lastModified data ostatniej zmiany
 */
public record StoredFile(Path path, long size, Instant lastModified) {
}
