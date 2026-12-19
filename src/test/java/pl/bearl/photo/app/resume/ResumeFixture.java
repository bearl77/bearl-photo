package pl.bearl.photo.app.resume;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import pl.bearl.photo.app.archive.ArchiveFixture;
import pl.bearl.photo.domain.Mark;
import pl.bearl.photo.domain.Photo;
import pl.bearl.photo.domain.plan.Plan;
import pl.bearl.photo.domain.plan.PlanItem;

/**
 * Plan trzech zdjęć na karcie z {@link ArchiveFixture}: IMG_0001 z zachowanym RAW,
 * IMG_0002 oznaczone do usunięcia i IMG_0003 tylko w JPG.
 */
public final class ResumeFixture {

    public static final Instant SAVED = Instant.parse("2026-12-16T18:07:00Z");

    public final Photo kept;
    public final Photo marked;
    public final Photo jpgOnly;
    public final Plan plan;

    public ResumeFixture(ArchiveFixture fixture) throws Exception {
        kept = Photo.withRaw(fixture.cardFile("IMG_0001.JPG", "jpg 1"), fixture.cardFile("IMG_0001.CR3", "raw 1"));
        marked = Photo.withRaw(fixture.cardFile("IMG_0002.JPG", "jpg 2"), fixture.cardFile("IMG_0002.CR3", "raw 2"));
        jpgOnly = Photo.jpgOnly(fixture.cardFile("IMG_0003.JPG", "jpg 3"));
        plan = ArchiveFixture.plan(List.of(kept, marked, jpgOnly), Map.of(kept, Mark.KEEP_RAW, marked, Mark.DELETE));
    }

    /** Pozycje kopiowania zdjęcia (kopia i miniaturka). */
    public List<PlanItem> copyItemsOf(Photo photo) {
        return plan.includedItems().stream()
                .filter(item -> item.photo().equals(photo) && !(item instanceof PlanItem.DeleteFromCard))
                .toList();
    }

    public SavedRun run(String target, Set<PlanItem> done, Set<Photo> skipped) {
        return new SavedRun(kept.jpg().folder(), target, false, plan.includedItems(), done, skipped, SAVED);
    }
}
