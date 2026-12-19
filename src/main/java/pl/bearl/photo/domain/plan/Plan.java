package pl.bearl.photo.domain.plan;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import pl.bearl.photo.domain.Mark;
import pl.bearl.photo.domain.Marks;
import pl.bearl.photo.domain.Photo;
import pl.bearl.photo.domain.PhotoFile;
import pl.bearl.photo.domain.plan.PlanItem.ArchiveFolder;
import pl.bearl.photo.domain.plan.PlanItem.CopyFile;
import pl.bearl.photo.domain.plan.PlanItem.DeleteFromCard;
import pl.bearl.photo.domain.plan.PlanItem.DeleteReason;
import pl.bearl.photo.domain.plan.PlanItem.WriteThumbnail;

/**
 * Plan archiwizacji folderu (kroki 6–9): co skopiować do podfolderów RAW, JPG
 * i miniaturki oraz co usunąć z karty. Powstaje z oznaczeń według zasad
 * zachowania plików z analizy:
 *
 * <ul>
 *   <li>oznaczone do usunięcia: usuwany JPG i RAW,</li>
 *   <li>z zachowanym RAW: kopia CR3 do RAW, JPG usuwany z karty,</li>
 *   <li>pozostałe: kopia JPG do JPG, RAW (jeśli jest) usuwany z karty,</li>
 *   <li>każde zachowane zdjęcie dostaje miniaturkę,</li>
 *   <li>skopiowane pliki są usuwane z karty po weryfikacji kopii,</li>
 *   <li>ignorowane: brak pozycji, zdjęcie zostaje na karcie nietknięte.</li>
 * </ul>
 *
 * <p>Użytkownik może wyłączać pozycje z planu (krok 9). Wyłączenie kopii
 * usuwa też z planu usunięcie tego pliku po archiwizacji, więc plik, który
 * nie trafi do archiwum, zostaje na karcie.
 */
public final class Plan {

    private final List<PlanItem> items;
    private final List<Photo> ignored;
    private final Set<PlanItem> excluded = new HashSet<>();

    private Plan(List<PlanItem> items, List<Photo> ignored) {
        this.items = List.copyOf(items);
        this.ignored = List.copyOf(ignored);
    }

    /** Buduje plan dla zdjęć folderu (w podanej kolejności) i ich oznaczeń. */
    public static Plan build(List<Photo> photos, Marks marks) {
        var items = new ArrayList<PlanItem>();
        var ignored = new ArrayList<Photo>();
        for (Photo photo : photos) {
            Mark mark = marks.of(photo);
            if (mark == Mark.IGNORE) {
                ignored.add(photo);
                continue;
            }
            if (mark == Mark.DELETE) {
                items.add(new DeleteFromCard(photo, photo.jpg(), DeleteReason.MARKED));
                photo.raw().ifPresent(raw -> items.add(new DeleteFromCard(photo, raw, DeleteReason.MARKED)));
                continue;
            }
            boolean keepRaw = mark == Mark.KEEP_RAW;
            PhotoFile kept = keepRaw ? photo.raw().orElseThrow() : photo.jpg();
            items.add(new CopyFile(photo, kept, keepRaw ? ArchiveFolder.RAW : ArchiveFolder.JPG));
            items.add(new WriteThumbnail(photo, kept));
            (keepRaw ? Optional.of(photo.jpg()) : photo.raw())
                    .ifPresent(unkept -> items.add(new DeleteFromCard(photo, unkept, DeleteReason.UNKEPT_VERSION)));
            items.add(new DeleteFromCard(photo, kept, DeleteReason.ARCHIVED));
        }
        return new Plan(items, ignored);
    }

    /**
     * Plan z gotowych pozycji, np. wczytany z pliku przy wznowieniu. Wszystkie
     * pozycje są włączone; poprawki z kroku 9 zostały już w nich uwzględnione.
     */
    public static Plan of(List<PlanItem> items) {
        return new Plan(items, List.of());
    }

    /** Plan z gotowych pozycji i zdjęć ignorowanych w selekcji (zapisywanych razem z planem). */
    public static Plan of(List<PlanItem> items, List<Photo> ignored) {
        return new Plan(items, ignored);
    }

    /** Zdjęcia ignorowane w selekcji: bez pozycji w planie, zostają na karcie. */
    public List<Photo> ignored() {
        return ignored;
    }

    /** Pozycje grupy w kolejności zdjęć, razem z wyłączonymi (widok pokazuje je przekreślone). */
    public List<PlanItem> items(PlanGroup group) {
        return items.stream().filter(item -> PlanGroup.of(item) == group).filter(this::isVisible).toList();
    }

    /** Pozycje, które zostaną wykonane: bez wyłączonych i bez usunięć plików, których kopia jest wyłączona. */
    public List<PlanItem> includedItems() {
        return items.stream().filter(this::isVisible).filter(item -> !excluded.contains(item)).toList();
    }

    public boolean isIncluded(PlanItem item) {
        return isVisible(item) && !excluded.contains(item);
    }

    /** Wyłącza pozycję z planu albo przywraca ją do planu. */
    public void setIncluded(PlanItem item, boolean included) {
        if (included) {
            excluded.remove(item);
        } else {
            excluded.add(item);
        }
    }

    /** Wyłączone pozycje; pozwalają odtworzyć poprawki w planie zbudowanym na nowo po powrocie z E3. */
    public Set<PlanItem> excluded() {
        return Set.copyOf(excluded);
    }

    /** Wyłącza z planu podane pozycje, o ile w nim są (np. poprawki z poprzedniej wersji planu). */
    public void exclude(Collection<PlanItem> previous) {
        previous.stream().filter(items::contains).forEach(excluded::add);
    }

    /** Liczba wykonywanych pozycji i ich łączny rozmiar w grupie. */
    public GroupTotal total(PlanGroup group) {
        var included = items(group).stream().filter(item -> !excluded.contains(item)).toList();
        return new GroupTotal(included.size(), included.stream().mapToLong(PlanItem::size).sum());
    }

    /** Podsumowanie planu do kafelków na górze E4. */
    public Summary summary() {
        long markedPhotos = items(PlanGroup.DELETE_MARKED).stream().map(PlanItem::photo).distinct().count();
        long filesToDelete = 0;
        for (PlanGroup group : PlanGroup.values()) {
            if (group.section() == PlanGroup.Section.DELETE) {
                filesToDelete += total(group).count();
            }
        }
        long archiveSize = total(PlanGroup.COPY_RAW).size() + total(PlanGroup.COPY_JPG).size()
                + total(PlanGroup.THUMBNAILS).size();
        return new Summary(total(PlanGroup.COPY_RAW).count(), total(PlanGroup.COPY_JPG).count(),
                markedPhotos, filesToDelete, archiveSize);
    }

    /** Usunięcie po archiwizacji istnieje tylko wtedy, gdy kopia tego pliku jest w planie. */
    private boolean isVisible(PlanItem item) {
        if (item instanceof DeleteFromCard delete && delete.reason() == DeleteReason.ARCHIVED) {
            // Do każdego takiego usunięcia plan zawiera kopię tego samego pliku.
            return excluded.stream().noneMatch(other -> other instanceof CopyFile copy
                    && copy.file().equals(delete.file()));
        }
        return true;
    }

    /** Liczba pozycji i ich rozmiar. */
    public record GroupTotal(int count, long size) {
    }

    /**
     * @param asRaw         zdjęcia archiwizowane jako RAW
     * @param asJpg         zdjęcia archiwizowane jako JPG
     * @param deletedPhotos zdjęcia oznaczone do usunięcia
     * @param filesToDelete pliki do usunięcia z karty, ze wszystkich grup
     * @param archiveSize   rozmiar archiwum: RAW + JPG + miniaturki (szacunkowo)
     */
    public record Summary(int asRaw, int asJpg, long deletedPhotos, long filesToDelete, long archiveSize) {
    }
}
