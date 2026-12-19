package pl.bearl.photo.domain;

import java.nio.file.Path;
import java.util.Objects;

/**
 * Podłączony nośnik z folderem DCIM, czyli karta z aparatu.
 *
 * @param root       katalog, w którym nośnik jest zamontowany, np. {@code /media/bearl/EOS_DIGITAL} albo {@code F:\}
 * @param label      nazwa pokazywana użytkownikowi, np. {@code EOS_DIGITAL}
 * @param totalSpace pojemność nośnika w bajtach
 * @param usedSpace  zajęte miejsce w bajtach
 */
public record Card(Path root, String label, long totalSpace, long usedSpace) {

    public Card {
        Objects.requireNonNull(root, "root");
        Objects.requireNonNull(label, "label");
        if (totalSpace < 0 || usedSpace < 0) {
            throw new IllegalArgumentException("Pojemność nie może być ujemna: " + root);
        }
    }

    /** Folder DCIM na karcie. */
    public Path dcim() {
        return root.resolve("DCIM");
    }
}
