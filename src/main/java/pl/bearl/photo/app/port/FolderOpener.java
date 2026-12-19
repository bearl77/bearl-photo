package pl.bearl.photo.app.port;

import java.io.IOException;
import java.nio.file.Path;

/** Otwiera folder w menedżerze plików systemu. */
public interface FolderOpener {

    void open(Path folder) throws IOException;
}
