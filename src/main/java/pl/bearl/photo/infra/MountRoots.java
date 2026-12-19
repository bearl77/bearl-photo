package pl.bearl.photo.infra;

import java.io.File;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Miejsca, w których system montuje nośniki wymienne.
 *
 * <ul>
 *   <li>Ubuntu: {@code /media/<użytkownik>}, a w części dystrybucji {@code /run/media/<użytkownik>},</li>
 *   <li>Windows: litery dysków ({@code C:\}, {@code F:\}, …),</li>
 *   <li>macOS: {@code /Volumes}.</li>
 * </ul>
 *
 * <p>Na Linuksie i macOS zwracane są katalogi, w których leżą punkty montowania
 * (karta to ich podkatalog). Na Windows zwracane są same dyski.
 */
public record MountRoots(List<Path> parents, List<Path> drives) {

    public MountRoots {
        parents = List.copyOf(parents);
        drives = List.copyOf(drives);
    }

    public static MountRoots forCurrentSystem() {
        return forSystem(System.getProperty("os.name"), System.getProperty("user.name"));
    }

    static MountRoots forSystem(String osName, String userName) {
        String os = osName.toLowerCase(Locale.ROOT);
        if (os.contains("win")) {
            return new MountRoots(List.of(), Arrays.stream(File.listRoots()).map(File::toPath).toList());
        }
        if (os.contains("mac")) {
            return new MountRoots(List.of(Path.of("/Volumes")), List.of());
        }
        return new MountRoots(
                List.of(Path.of("/media", userName), Path.of("/run/media", userName)), List.of());
    }
}
