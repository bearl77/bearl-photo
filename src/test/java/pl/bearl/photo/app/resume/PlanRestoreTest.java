package pl.bearl.photo.app.resume;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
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

class PlanRestoreTest {

    private static final Path SAVED_AT = Path.of("/media/bearl/EOS_DIGITAL/DCIM/100EOSR5");
    private static final Path NOW_AT = Path.of("/media/bearl/EOS_DIGITAL1/DCIM/100EOSR5");

    @Test
    void restoresMarksAndPlanCorrectionsOnCardMountedElsewhere() {
        List<Photo> before = photos(SAVED_AT);
        var marks = new Marks();
        marks.set(Map.of(before.get(0), Mark.KEEP_RAW, before.get(1), Mark.DELETE));
        Plan original = Plan.build(before, marks);
        Photo jpgOnly = before.get(2);
        Photo pair = before.get(3);
        original.setIncluded(new CopyFile(jpgOnly, jpgOnly.jpg(), ArchiveFolder.JPG), false);
        original.setIncluded(new DeleteFromCard(pair, pair.raw().orElseThrow(), DeleteReason.UNKEPT_VERSION), false);
        var run = new SavedRun(SAVED_AT, "", true, original.includedItems(), Set.of(), Set.of(), Instant.EPOCH);

        List<Photo> now = photos(NOW_AT);
        Photo added = Photo.jpgOnly(file(NOW_AT, "IMG_0009.JPG"));
        List<Photo> onCard = new ArrayList<>(now);
        onCard.add(added);
        PlanRestore.Restored restored = PlanRestore.restore(run, onCard);

        assertThat(restored.marks()).containsExactlyInAnyOrderEntriesOf(
                Map.of(now.get(0), Mark.KEEP_RAW, now.get(1), Mark.DELETE));
        var restoredMarks = new Marks();
        restoredMarks.set(restored.marks());
        Plan rebuilt = Plan.build(onCard, restoredMarks);
        rebuilt.exclude(restored.exclusions());

        assertThat(rebuilt.includedItems().stream().filter(item -> item.photo() != added).map(PlanRestoreTest::describe))
                .containsExactlyElementsOf(original.includedItems().stream().map(PlanRestoreTest::describe).toList());
        assertThat(rebuilt.includedItems()).filteredOn(item -> item.photo() == added).hasSize(3);

        // Wyłączona kopia: usunięcie skopiowanego pliku wraca razem z nią, a nie zostaje wyłączone osobno.
        rebuilt.setIncluded(new CopyFile(now.get(2), now.get(2).jpg(), ArchiveFolder.JPG), true);
        assertThat(rebuilt.isIncluded(new DeleteFromCard(now.get(2), now.get(2).jpg(), DeleteReason.ARCHIVED))).isTrue();
    }

    @Test
    void ignoredPhotosComeBackIgnored() {
        List<Photo> before = photos(SAVED_AT);
        var marks = new Marks();
        marks.set(Map.of(before.get(0), Mark.IGNORE));
        Plan original = Plan.build(before, marks);
        var run = new SavedRun(SAVED_AT, "", false, original.includedItems(), Set.of(), Set.of(), Instant.EPOCH,
                original.ignored());

        List<Photo> now = photos(NOW_AT);
        PlanRestore.Restored restored = PlanRestore.restore(run, now);

        assertThat(restored.marks()).containsExactly(Map.entry(now.get(0), Mark.IGNORE));
        assertThat(restored.exclusions()).isEmpty();
    }

    @Test
    void photoKeptAsRawIsRecognisedEvenWithItsCopyExcluded() {
        List<Photo> before = photos(SAVED_AT);
        var marks = new Marks();
        marks.set(Map.of(before.get(0), Mark.KEEP_RAW));
        Plan original = Plan.build(List.of(before.get(0)), marks);
        Photo photo = before.get(0);
        original.setIncluded(new CopyFile(photo, photo.raw().orElseThrow(), ArchiveFolder.RAW), false);
        var run = new SavedRun(SAVED_AT, "", false, original.includedItems(), Set.of(), Set.of(), Instant.EPOCH);

        PlanRestore.Restored restored = PlanRestore.restore(run, List.of(photo));

        assertThat(restored.marks()).containsExactly(Map.entry(photo, Mark.KEEP_RAW));
        assertThat(restored.exclusions()).containsExactly(new CopyFile(photo, photo.raw().orElseThrow(), ArchiveFolder.RAW));
    }

    private static String describe(PlanItem item) {
        String detail = switch (item) {
            case CopyFile copy -> copy.folder().name();
            case PlanItem.WriteThumbnail thumbnail -> "";
            case DeleteFromCard delete -> delete.reason().name();
        };
        return item.getClass().getSimpleName() + " " + item.photo().name() + " " + item.fileName() + " " + detail;
    }

    private static List<Photo> photos(Path folder) {
        return List.of(
                Photo.withRaw(file(folder, "IMG_0001.JPG"), file(folder, "IMG_0001.CR3")),
                Photo.withRaw(file(folder, "IMG_0002.JPG"), file(folder, "IMG_0002.CR3")),
                Photo.jpgOnly(file(folder, "IMG_0003.JPG")),
                Photo.withRaw(file(folder, "IMG_0004.JPG"), file(folder, "IMG_0004.CR3")));
    }

    private static PhotoFile file(Path folder, String name) {
        return PhotoFile.of(folder.resolve(name), 1_000_000, Instant.EPOCH).orElseThrow();
    }
}
