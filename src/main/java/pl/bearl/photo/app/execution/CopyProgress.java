package pl.bearl.photo.app.execution;

/**
 * Postęp kopiowania.
 *
 * @param doneFiles  pliki skopiowane i sprawdzone (także te z błędem)
 * @param totalFiles wszystkie pliki do zapisania w archiwum
 * @param doneBytes  przetworzone bajty
 * @param totalBytes wszystkie bajty (rozmiar miniaturek jest szacowany)
 * @param current    nazwa pliku, który jest teraz kopiowany; pusta po zakończeniu
 */
public record CopyProgress(int doneFiles, int totalFiles, long doneBytes, long totalBytes, String current) {

    /** Postęp od 0 do 1. */
    public double fraction() {
        return totalBytes == 0 ? 1 : Math.min(1, (double) doneBytes / totalBytes);
    }
}
