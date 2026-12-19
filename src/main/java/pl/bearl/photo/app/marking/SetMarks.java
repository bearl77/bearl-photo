package pl.bearl.photo.app.marking;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import pl.bearl.photo.app.command.Command;
import pl.bearl.photo.domain.Mark;
import pl.bearl.photo.domain.Marks;
import pl.bearl.photo.domain.Photo;

/**
 * Polecenie zmiany oznaczeń jednego lub wielu zdjęć. Zapamiętuje
 * poprzednie oznaczenia, więc cofnięcie przywraca je dokładnie.
 * Akcja zbiorcza (P10) to jedno takie polecenie, czyli jedna pozycja w historii.
 */
public final class SetMarks implements Command {

    private final Marks marks;
    private final Map<Photo, Mark> after;
    private final Map<Photo, Mark> before = new HashMap<>();

    public SetMarks(Marks marks, Map<Photo, Mark> after) {
        this.marks = marks;
        this.after = Map.copyOf(after);
        after.keySet().forEach(photo -> before.put(photo, marks.of(photo)));
    }

    /** X: oznacza do usunięcia albo cofa to oznaczenie (usunięcie zastępuje zachowanie RAW). */
    public static SetMarks toggleDelete(Marks marks, Photo photo) {
        Mark next = marks.of(photo) == Mark.DELETE ? Mark.NONE : Mark.DELETE;
        return new SetMarks(marks, Map.of(photo, next));
    }

    /** R: zachowuje RAW albo cofa to; dla zdjęcia bez RAW nie ma polecenia. */
    public static Optional<SetMarks> toggleKeepRaw(Marks marks, Photo photo) {
        if (!photo.hasRaw()) {
            return Optional.empty();
        }
        Mark next = marks.of(photo) == Mark.KEEP_RAW ? Mark.NONE : Mark.KEEP_RAW;
        return Optional.of(new SetMarks(marks, Map.of(photo, next)));
    }

    /**
     * X na zaznaczeniu: oznacza wszystkie zaznaczone zdjęcia do usunięcia (zastępując
     * inne oznaczenia), a gdy wszystkie już są oznaczone, cofa to. Pusta lista nie daje polecenia.
     */
    public static Optional<SetMarks> toggleDeleteSelected(Marks marks, Collection<Photo> photos) {
        return toggleAll(marks, photos, Mark.DELETE);
    }

    /** R na zaznaczeniu: jak {@link #toggleDeleteSelected}, dla zachowania RAW; zdjęcia bez RAW pomija. */
    public static Optional<SetMarks> toggleKeepRawSelected(Marks marks, Collection<Photo> photos) {
        return toggleAll(marks, photos.stream().filter(Photo::hasRaw).toList(), Mark.KEEP_RAW);
    }

    /** I na zaznaczeniu: ignoruje zaznaczone zdjęcia w planie albo, gdy wszystkie już są ignorowane, cofa to. */
    public static Optional<SetMarks> toggleIgnoreSelected(Marks marks, Collection<Photo> photos) {
        return toggleAll(marks, photos, Mark.IGNORE);
    }

    /**
     * Shift+X: oznacza wszystkie podane zdjęcia do usunięcia, a gdy wszystkie
     * już są oznaczone, cofa to oznaczenie. Zdjęcia ignorowane pomija.
     * Pusta lista nie daje polecenia.
     */
    public static Optional<SetMarks> toggleDeleteAll(Marks marks, Collection<Photo> photos) {
        return toggleAll(marks, photos.stream().filter(photo -> marks.of(photo) != Mark.IGNORE).toList(), Mark.DELETE);
    }

    /**
     * Shift+R: zachowuje RAW wszystkich podanych zdjęć, które mają RAW i nie są
     * oznaczone do usunięcia ani ignorowane (inne pomija), a gdy wszystkie takie już
     * mają RAW zachowany, cofa to. Oznaczenia do usunięcia i ignorowanie zostają bez zmian.
     */
    public static Optional<SetMarks> toggleKeepRawAll(Marks marks, Collection<Photo> photos) {
        return toggleAll(marks, photos.stream().filter(Photo::hasRaw)
                .filter(photo -> marks.of(photo) != Mark.DELETE && marks.of(photo) != Mark.IGNORE).toList(),
                Mark.KEEP_RAW);
    }

    private static Optional<SetMarks> toggleAll(Marks marks, Collection<Photo> photos, Mark mark) {
        if (photos.isEmpty()) {
            return Optional.empty();
        }
        boolean allMarked = photos.stream().allMatch(photo -> marks.of(photo) == mark);
        Mark next = allMarked ? Mark.NONE : mark;
        Map<Photo, Mark> changes = new HashMap<>();
        photos.forEach(photo -> changes.put(photo, next));
        return Optional.of(new SetMarks(marks, changes));
    }

    @Override
    public void execute() {
        marks.set(after);
    }

    @Override
    public void undo() {
        marks.set(before);
    }
}
