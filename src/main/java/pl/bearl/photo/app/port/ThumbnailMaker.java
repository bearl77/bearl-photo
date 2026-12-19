package pl.bearl.photo.app.port;

import java.io.IOException;
import java.nio.file.Path;

/** Przygotowuje miniaturkę do archiwum (dłuższy bok 1620 px, piksele obrócone według orientacji). */
public interface ThumbnailMaker {

    /** Dane JPEG miniaturki zdjęcia z podanego pliku (CR3 albo JPG). */
    byte[] archiveThumbnail(Path source) throws IOException;
}
