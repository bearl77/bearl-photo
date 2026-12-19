package pl.bearl.photo.infra;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import pl.bearl.photo.app.UserText;
import pl.bearl.photo.app.LocalizedIOException;
import pl.bearl.photo.app.port.CardEject;

/**
 * Odłączenie karty na macOS przez {@code diskutil eject}, tak jak robi to Finder.
 * Karta jest zamontowana jako {@code /Volumes/<nazwa>}, więc punkt montowania
 * to pierwsze dwa elementy ścieżki.
 */
public final class MacCardEject implements CardEject {

    private static final Path VOLUMES = Path.of("/Volumes");

    private final SystemCommand.Runner runner;

    public MacCardEject() {
        this(SystemCommand::run);
    }

    MacCardEject(SystemCommand.Runner runner) {
        this.runner = runner;
    }

    @Override
    public void eject(Path onCard) throws IOException {
        runner.run(List.of("diskutil", "eject", volumeOf(onCard).toString()));
    }

    /** Wolumin w /Volumes, na którym leży ścieżka. */
    static Path volumeOf(Path onCard) throws IOException {
        Path path = onCard.toAbsolutePath().normalize();
        if (!path.startsWith(VOLUMES) || path.getNameCount() < 2) {
            throw new LocalizedIOException(UserText.of("problem.eject.noMedium", onCard));
        }
        return path.getRoot().resolve(path.subpath(0, 2));
    }
}
