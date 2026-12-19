package pl.bearl.photo.infra;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import pl.bearl.photo.app.port.FolderOpener;

/**
 * Otwiera folder w menedżerze plików systemu: {@code xdg-open} na Ubuntu,
 * {@code open} (Finder) na macOS.
 */
public final class SystemFolderOpener implements FolderOpener {

    private final String program;

    private SystemFolderOpener(String program) {
        this.program = program;
    }

    public static SystemFolderOpener forCurrentSystem() {
        return forSystem(System.getProperty("os.name"));
    }

    static SystemFolderOpener forSystem(String osName) {
        return new SystemFolderOpener(osName.toLowerCase(Locale.ROOT).contains("mac") ? "open" : "xdg-open");
    }

    List<String> command(Path folder) {
        return List.of(program, folder.toString());
    }

    @Override
    public void open(Path folder) throws IOException {
        new ProcessBuilder(command(folder)).redirectErrorStream(true)
                .redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
    }
}
