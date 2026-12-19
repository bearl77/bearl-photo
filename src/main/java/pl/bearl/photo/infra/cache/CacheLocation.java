package pl.bearl.photo.infra.cache;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/**
 * Folder pamięci podręcznej w systemowym folderze tymczasowym, który system
 * czyści też sam, niezależnie od aplikacji:
 * <ul>
 *   <li>Ubuntu: {@code /var/tmp/bearlphoto} (przetrwa restart, systemd usuwa pliki starsze niż 30 dni),</li>
 *   <li>Windows: {@code %TEMP%\bearlphoto},</li>
 *   <li>macOS: {@code $TMPDIR/bearlphoto}.</li>
 * </ul>
 */
public final class CacheLocation {

    static final String FOLDER_NAME = "bearlphoto";
    private static final Path LINUX_VAR_TMP = Path.of("/var/tmp");

    private CacheLocation() {
    }

    public static Path forCurrentSystem() {
        return forSystem(System.getProperty("os.name"), Path.of(System.getProperty("java.io.tmpdir")));
    }

    static Path forSystem(String osName, Path javaTempDir) {
        boolean linux = osName.toLowerCase(Locale.ROOT).contains("linux");
        Path base = linux && Files.isWritable(LINUX_VAR_TMP) ? LINUX_VAR_TMP : javaTempDir;
        return base.resolve(FOLDER_NAME);
    }
}
