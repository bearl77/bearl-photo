package pl.bearl.photo.app.resume;

import java.nio.file.Path;
import java.time.Instant;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import pl.bearl.photo.domain.Photo;
import pl.bearl.photo.domain.PhotoFile;
import pl.bearl.photo.domain.plan.PlanItem;

/**
 * Plan zapisany do wznowienia: parametry uruchomienia, wszystkie pozycje planu
 * i to, które z nich zostały wykonane przed przerwaniem.
 *
 * @param folder   folder na karcie, z którego pochodzą zdjęcia
 * @param target   folder docelowy tak, jak go wpisano (np. {@code smb://nas/zdjecia/Styczeń2026})
 * @param keepCard „Niczego nie usuwaj z karty”
 * @param items    wykonywane pozycje planu (po poprawkach z kroku 9), w kolejności planu
 * @param done     pozycje wykonane przed przerwaniem
 * @param skipped  zdjęcia pominięte w kroku 11 (konflikty nazw)
 * @param saved    kiedy zapisano plan
 * @param ignored  zdjęcia oznaczone w selekcji jako ignorowane: poza planem, zostają na karcie
 */
public record SavedRun(Path folder, String target, boolean keepCard, List<PlanItem> items, Set<PlanItem> done,
                       Set<Photo> skipped, Instant saved, List<Photo> ignored) {

    /** Plan bez zdjęć ignorowanych. */
    public SavedRun(Path folder, String target, boolean keepCard, List<PlanItem> items, Set<PlanItem> done,
                    Set<Photo> skipped, Instant saved) {
        this(folder, target, keepCard, items, done, skipped, saved, List.of());
    }

    public SavedRun {
        Objects.requireNonNull(folder);
        Objects.requireNonNull(target);
        items = List.copyOf(items);
        done = Set.copyOf(done);
        skipped = Set.copyOf(skipped);
        Objects.requireNonNull(saved);
        ignored = List.copyOf(ignored);
        if (!items.containsAll(done)) {
            throw new IllegalArgumentException("Wykonane pozycje muszą należeć do planu");
        }
    }

    /** Zdjęcia planu w kolejności pierwszego wystąpienia. */
    public List<Photo> photos() {
        return List.copyOf(items.stream().map(PlanItem::photo).collect(Collectors.toCollection(LinkedHashSet::new)));
    }

    /** Pozycje do wykonania po wznowieniu: niewykonane i nie z pominiętych zdjęć. */
    public List<PlanItem> remaining() {
        return items.stream().filter(item -> !done.contains(item) && !skipped.contains(item.photo())).toList();
    }

    /** Liczba pozycji kopiowania (kopie i miniaturki): wykonanych i wszystkich, bez pominiętych zdjęć. */
    public Progress copyProgress() {
        return progress(item -> !(item instanceof PlanItem.DeleteFromCard));
    }

    /** Liczba usunięć z karty: wykonanych i wszystkich, bez pominiętych zdjęć. */
    public Progress deleteProgress() {
        return progress(item -> item instanceof PlanItem.DeleteFromCard);
    }

    private Progress progress(Predicate<PlanItem> kind) {
        var counted = items.stream().filter(kind).filter(item -> !skipped.contains(item.photo())).toList();
        return new Progress((int) counted.stream().filter(done::contains).count(), counted.size());
    }

    /** Ten sam plan z innym folderem docelowym. */
    public SavedRun withTarget(String newTarget) {
        return new SavedRun(folder, newTarget, keepCard, items, done, skipped, saved, ignored);
    }

    /**
     * Ten sam plan dla innego położenia folderu na karcie (np. karta zamontowana pod inną
     * nazwą). Pliki zachowują nazwy, rozmiary i daty, zmienia się tylko folder.
     */
    public SavedRun withFolder(Path newFolder) {
        if (newFolder.equals(folder)) {
            return this;
        }
        Map<Photo, Photo> photos = new HashMap<>();
        for (Photo photo : photos()) {
            photos.put(photo, new Photo(moved(photo.jpg(), newFolder), photo.raw().map(raw -> moved(raw, newFolder))));
        }
        for (Photo photo : ignored) {
            photos.put(photo, new Photo(moved(photo.jpg(), newFolder), photo.raw().map(raw -> moved(raw, newFolder))));
        }
        Map<PlanItem, PlanItem> moved = new HashMap<>();
        for (PlanItem item : items) {
            Photo photo = photos.get(item.photo());
            moved.put(item, switch (item) {
                case PlanItem.CopyFile copy -> new PlanItem.CopyFile(photo, moved(copy.file(), newFolder), copy.folder());
                case PlanItem.WriteThumbnail thumbnail ->
                        new PlanItem.WriteThumbnail(photo, moved(thumbnail.source(), newFolder));
                case PlanItem.DeleteFromCard delete ->
                        new PlanItem.DeleteFromCard(photo, moved(delete.file(), newFolder), delete.reason());
            });
        }
        return new SavedRun(newFolder, target, keepCard, items.stream().map(moved::get).toList(),
                done.stream().map(moved::get).collect(Collectors.toSet()),
                skipped.stream().map(photos::get).collect(Collectors.toSet()), saved,
                ignored.stream().map(photos::get).toList());
    }

    private static PhotoFile moved(PhotoFile file, Path newFolder) {
        return new PhotoFile(newFolder.resolve(file.path().getFileName().toString()), file.format(), file.size(),
                file.lastModified());
    }

    /** Wykonane z wszystkich. */
    public record Progress(int done, int total) {
        public boolean complete() {
            return done == total;
        }
    }
}
