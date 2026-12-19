package pl.bearl.photo.domain;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Oznaczenia zdjęć jednego folderu. Zdjęcie bez wpisu ma {@link Mark#NONE}.
 *
 * <p>Zmiany robią tylko polecenia (zob. {@code app.marking}), żeby każdą dało
 * się cofnąć. Słuchacze dostają zbiór zdjęć, których oznaczenie się zmieniło.
 */
public final class Marks {

    private final Map<Photo, Mark> marks = new HashMap<>();
    private final List<Consumer<Set<Photo>>> listeners = new ArrayList<>();

    public Mark of(Photo photo) {
        return marks.getOrDefault(photo, Mark.NONE);
    }

    /** Ustawia oznaczenia wielu zdjęć naraz i raz powiadamia słuchaczy. */
    public void set(Map<Photo, Mark> changes) {
        changes.forEach(Marks::requireAllowed);
        changes.forEach((photo, mark) -> {
            if (mark == Mark.NONE) {
                marks.remove(photo);
            } else {
                marks.put(photo, mark);
            }
        });
        Set<Photo> changed = Set.copyOf(changes.keySet());
        listeners.forEach(listener -> listener.accept(changed));
    }

    /** Liczba zdjęć z danym oznaczeniem (bez {@link Mark#NONE}). */
    public long count(Mark mark) {
        return marks.values().stream().filter(mark::equals).count();
    }

    public void addListener(Consumer<Set<Photo>> listener) {
        listeners.add(listener);
    }

    private static void requireAllowed(Photo photo, Mark mark) {
        if (mark == Mark.KEEP_RAW && !photo.hasRaw()) {
            throw new IllegalArgumentException("Zdjęcie " + photo.name() + " nie ma pliku RAW");
        }
    }
}
