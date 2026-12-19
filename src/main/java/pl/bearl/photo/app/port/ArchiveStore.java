package pl.bearl.photo.app.port;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Optional;
import java.util.function.LongConsumer;
import pl.bearl.photo.app.archive.FolderState;
import pl.bearl.photo.app.archive.StoredFile;

/**
 * Dostęp do folderu docelowego (lokalnego albo sieciowego) i odczyt sum kontrolnych.
 * Zapis nigdy nie nadpisuje istniejącego pliku: plik powstaje pod nazwą tymczasową,
 * jest sprawdzany sumą kontrolną i dopiero wtedy dostaje docelową nazwę.
 */
public interface ArchiveStore {

    /**
     * Zamienia ścieżkę wpisaną przez użytkownika na ścieżkę w systemie plików.
     * Adres {@code smb://serwer/udział/...} wskazuje udział zamontowany przez
     * system (na Ubuntu: przez menedżer plików, w {@code /run/user/<uid>/gvfs}).
     *
     * @throws InvalidTargetException gdy ścieżki nie da się użyć, np. udział nie jest zamontowany
     */
    Path resolve(String text) throws InvalidTargetException;

    /**
     * Ścieżka do pokazania użytkownikowi: folder w udziale zamontowanym przez GVFS
     * wraca do postaci {@code smb://serwer/udział/...}, inne ścieżki bez zmian.
     */
    String display(Path path);

    /** Stan ścieżki: czy istnieje, czy można w niej zapisywać i ile jest wolnego miejsca. */
    FolderState inspect(Path folder);

    /** Plik w archiwum, jeśli istnieje. */
    Optional<StoredFile> find(Path file) throws IOException;

    /** Suma kontrolna SHA-256 pliku (z karty albo z archiwum), zapisana szesnastkowo. */
    String checksum(Path file) throws IOException;

    /** Zakłada folder razem z brakującymi folderami nadrzędnymi; istniejący zostawia. */
    void createFolders(Path folder) throws IOException;

    /**
     * Kopiuje plik i sprawdza kopię: suma SHA-256 odczytana z zapisanej kopii musi
     * być równa sumie oryginału liczonej w trakcie kopiowania.
     *
     * @param progress dostaje liczbę bajtów skopiowanych od ostatniego wywołania
     * @return suma kontrolna pliku
     * @throws java.nio.file.FileAlreadyExistsException gdy plik docelowy już istnieje
     * @throws VerificationException gdy kopia różni się od oryginału (kopia jest usuwana)
     */
    String copyVerified(Path source, Path target, LongConsumer progress) throws IOException;

    /** Zapisuje dane (np. miniaturkę) z tym samym sprawdzeniem co {@link #copyVerified}. */
    String writeVerified(byte[] data, Path target) throws IOException;

    /** Kopia w archiwum różni się od oryginału. */
    final class VerificationException extends IOException {
        public VerificationException(String message) {
            super(message);
        }
    }

    /** Ścieżki nie da się użyć jako folderu docelowego; {@code reason} to klucz tekstu dla użytkownika. */
    final class InvalidTargetException extends Exception {

        private final String reason;

        public InvalidTargetException(String reason, String message) {
            super(message);
            this.reason = reason;
        }

        public String reason() {
            return reason;
        }
    }
}
