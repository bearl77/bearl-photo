package pl.bearl.photo.app.resume;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import pl.bearl.photo.domain.Mark;
import pl.bearl.photo.domain.Marks;
import pl.bearl.photo.domain.Photo;
import pl.bearl.photo.domain.PhotoFile;
import pl.bearl.photo.domain.plan.Plan;
import pl.bearl.photo.domain.plan.PlanItem;
import pl.bearl.photo.domain.plan.PlanItem.ArchiveFolder;
import pl.bearl.photo.domain.plan.PlanItem.CopyFile;
import pl.bearl.photo.domain.plan.PlanItem.DeleteFromCard;
import pl.bearl.photo.domain.plan.PlanItem.DeleteReason;
import pl.bearl.photo.domain.plan.PlanItem.WriteThumbnail;

/**
 * Odtwarza selekcję (E3) i poprawki planu (E4) z zapisanego planu, którego wykonanie
 * jeszcze się nie zaczęło. Zdjęcia z karty są dopasowywane do planu po nazwach plików,
 * więc karta może być zamontowana pod inną ścieżką.
 *
 * <p>Oznaczenie zdjęcia wynika z jego pozycji: usunięcie „oznaczone do usunięcia”
 * oznacza {@link Mark#DELETE}, kopia do RAW albo usunięcie JPG jako niezachowanej wersji
 * oznacza {@link Mark#KEEP_RAW}. Pozycje, które plan zbudowany z tych oznaczeń ma,
 * a zapisany plan nie, były wyłączone na E4. Zdjęcia zapisane jako ignorowane wracają z {@link Mark#IGNORE}. Zdjęcia spoza planu (np. dograne później)
 * zostają bez oznaczenia i bez wyłączeń.
 */
public final class PlanRestore {

    private PlanRestore() {
    }

    /** Oznaczenia dla selekcji i pozycje do wyłączenia w planie zbudowanym z tych oznaczeń. */
    public record Restored(Map<Photo, Mark> marks, Set<PlanItem> exclusions) {
        public Restored {
            marks = Map.copyOf(marks);
            exclusions = Set.copyOf(exclusions);
        }
    }

    public static Restored restore(SavedRun run, List<Photo> photos) {
        Objects.requireNonNull(run);
        Set<Key> saved = run.items().stream().map(Key::of).collect(Collectors.toSet());
        Set<String> plannedPhotos = run.items().stream().map(item -> item.photo().name()).collect(Collectors.toSet());

        Set<String> ignored = run.ignored().stream().map(Photo::name).collect(Collectors.toSet());
        var restored = new HashMap<Photo, Mark>();
        for (Photo photo : photos) {
            Mark mark = ignored.contains(photo.name()) ? Mark.IGNORE : markOf(photo, saved);
            if (mark != Mark.NONE) {
                restored.put(photo, mark);
            }
        }
        var marks = new Marks();
        marks.set(restored);
        List<Photo> planned = photos.stream().filter(photo -> plannedPhotos.contains(photo.name())).toList();
        Plan plan = Plan.build(planned, marks);

        // Najpierw kopie: wyłączona kopia ukrywa usunięcie skopiowanego pliku, więc tego
        // usunięcia nie wolno wyłączać osobno (wróciłoby wyłączone po przywróceniu kopii).
        var exclusions = new HashSet<PlanItem>();
        plan.includedItems().stream().filter(item -> item instanceof CopyFile)
                .filter(item -> !saved.contains(Key.of(item))).forEach(exclusions::add);
        plan.exclude(exclusions);
        plan.includedItems().stream().filter(item -> !saved.contains(Key.of(item))).forEach(exclusions::add);
        return new Restored(restored, exclusions);
    }

    private static Mark markOf(Photo photo, Set<Key> saved) {
        boolean marked = saved.contains(Key.delete(photo, photo.jpg(), DeleteReason.MARKED))
                || photo.raw().map(raw -> saved.contains(Key.delete(photo, raw, DeleteReason.MARKED))).orElse(false);
        if (marked) {
            return Mark.DELETE;
        }
        boolean keepRaw = photo.raw().map(raw -> saved.contains(Key.copy(photo, raw, ArchiveFolder.RAW))
                || saved.contains(Key.delete(photo, photo.jpg(), DeleteReason.UNKEPT_VERSION))).orElse(false);
        return keepRaw ? Mark.KEEP_RAW : Mark.NONE;
    }

    /** Pozycja planu opisana nazwami, niezależnie od ścieżki karty. */
    private record Key(String kind, String photo, String file, String detail) {

        static Key of(PlanItem item) {
            return switch (item) {
                case CopyFile copy -> copy(copy.photo(), copy.file(), copy.folder());
                case WriteThumbnail thumbnail -> new Key("thumbnail", thumbnail.photo().name(),
                        name(thumbnail.source()), "");
                case DeleteFromCard delete -> delete(delete.photo(), delete.file(), delete.reason());
            };
        }

        static Key copy(Photo photo, PhotoFile file, ArchiveFolder folder) {
            return new Key("copy", photo.name(), name(file), folder.name());
        }

        static Key delete(Photo photo, PhotoFile file, DeleteReason reason) {
            return new Key("delete", photo.name(), name(file), reason.name());
        }

        private static String name(PhotoFile file) {
            return file.path().getFileName().toString();
        }
    }
}
