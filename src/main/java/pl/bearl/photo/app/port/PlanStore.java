package pl.bearl.photo.app.port;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import pl.bearl.photo.app.resume.SavedRun;

/** Zapis planu do pliku i jego odczyt przy wznowieniu. */
public interface PlanStore {

    /** Rozszerzenie pliku planu, z kropką. */
    String EXTENSION = ".bearlplan";

    void save(SavedRun run, Path file) throws IOException;

    /** @throws IOException gdy plik nie jest planem Bearl Photo albo jest uszkodzony */
    SavedRun load(Path file) throws IOException;

    /** Pliki planów leżące bezpośrednio w folderze (bez podfolderów i plików ukrytych), posortowane. */
    List<Path> findIn(Path folder) throws IOException;
}
