package pl.bearl.photo.domain.plan;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import pl.bearl.photo.domain.Mark;
import pl.bearl.photo.domain.Marks;
import pl.bearl.photo.domain.Photo;
import pl.bearl.photo.domain.PhotoFile;
import pl.bearl.photo.domain.plan.PlanItem.ArchiveFolder;
import pl.bearl.photo.domain.plan.PlanItem.CopyFile;
import pl.bearl.photo.domain.plan.PlanItem.DeleteFromCard;
import pl.bearl.photo.domain.plan.PlanItem.DeleteReason;
import pl.bearl.photo.domain.plan.PlanItem.WriteThumbnail;

class PlanTest {

    private static final long RAW_SIZE = 46_000_000;
    private static final long JPG_SIZE = 9_000_000;

    private static final Photo PAIR = pair("IMG_0001");
    private static final Photo JPG_ONLY = Photo.jpgOnly(file("IMG_0002.JPG", JPG_SIZE));

    private final Marks marks = new Marks();

    @Test
    void unmarkedPairKeepsJpgAndDeletesRaw() {
        Plan plan = Plan.build(List.of(PAIR), marks);

        assertThat(plan.includedItems()).containsExactly(
                new CopyFile(PAIR, PAIR.jpg(), ArchiveFolder.JPG),
                new WriteThumbnail(PAIR, PAIR.jpg()),
                new DeleteFromCard(PAIR, PAIR.raw().orElseThrow(), DeleteReason.UNKEPT_VERSION),
                new DeleteFromCard(PAIR, PAIR.jpg(), DeleteReason.ARCHIVED));
    }

    @Test
    void keptRawIsCopiedAndJpgDeleted() {
        marks.set(Map.of(PAIR, Mark.KEEP_RAW));

        Plan plan = Plan.build(List.of(PAIR), marks);

        PhotoFile raw = PAIR.raw().orElseThrow();
        assertThat(plan.includedItems()).containsExactly(
                new CopyFile(PAIR, raw, ArchiveFolder.RAW),
                new WriteThumbnail(PAIR, raw),
                new DeleteFromCard(PAIR, PAIR.jpg(), DeleteReason.UNKEPT_VERSION),
                new DeleteFromCard(PAIR, raw, DeleteReason.ARCHIVED));
    }

    @Test
    void ignoredPhotoHasNoItemsAndStaysOnCard() {
        marks.set(Map.of(PAIR, Mark.IGNORE));

        Plan plan = Plan.build(List.of(PAIR, JPG_ONLY), marks);

        assertThat(plan.includedItems()).allSatisfy(item -> assertThat(item.photo()).isEqualTo(JPG_ONLY));
        assertThat(plan.ignored()).containsExactly(PAIR);
    }

    @Test
    void markedPhotoIsDeletedInBothFormatsAndNotArchived() {
        marks.set(Map.of(PAIR, Mark.DELETE));

        Plan plan = Plan.build(List.of(PAIR), marks);

        assertThat(plan.includedItems()).containsExactly(
                new DeleteFromCard(PAIR, PAIR.jpg(), DeleteReason.MARKED),
                new DeleteFromCard(PAIR, PAIR.raw().orElseThrow(), DeleteReason.MARKED));
    }

    @Test
    void jpgOnlyPhotoHasNoUnkeptVersion() {
        Plan plan = Plan.build(List.of(JPG_ONLY), marks);

        assertThat(plan.items(PlanGroup.DELETE_UNKEPT)).isEmpty();
        assertThat(plan.items(PlanGroup.COPY_JPG)).hasSize(1);
    }

    @Test
    void thumbnailHasOriginalNameWithJpgExtension() {
        marks.set(Map.of(PAIR, Mark.KEEP_RAW));

        PlanItem thumbnail = Plan.build(List.of(PAIR), marks).items(PlanGroup.THUMBNAILS).getFirst();

        assertThat(thumbnail.fileName()).isEqualTo("IMG_0001.JPG");
    }

    @Test
    void everyFileOfTheFolderLeavesTheCard() {
        Photo third = pair("IMG_0003");
        marks.set(Map.of(PAIR, Mark.KEEP_RAW, JPG_ONLY, Mark.DELETE));

        Plan plan = Plan.build(List.of(PAIR, JPG_ONLY, third), marks);

        var deleted = plan.includedItems().stream()
                .filter(item -> item instanceof DeleteFromCard)
                .map(item -> ((DeleteFromCard) item).file())
                .toList();
        assertThat(deleted).containsExactlyInAnyOrder(
                PAIR.jpg(), PAIR.raw().orElseThrow(), JPG_ONLY.jpg(), third.jpg(), third.raw().orElseThrow());
    }

    @Test
    void excludingCopyAlsoKeepsTheFileOnCard() {
        Plan plan = Plan.build(List.of(PAIR), marks);
        PlanItem copy = plan.items(PlanGroup.COPY_JPG).getFirst();

        plan.setIncluded(copy, false);

        assertThat(plan.isIncluded(copy)).isFalse();
        assertThat(plan.items(PlanGroup.DELETE_ARCHIVED)).isEmpty();
        assertThat(plan.items(PlanGroup.COPY_JPG)).containsExactly(copy); // widoczna, ale wyłączona

        plan.setIncluded(copy, true);
        assertThat(plan.items(PlanGroup.DELETE_ARCHIVED)).hasSize(1);
    }

    @Test
    void summaryCountsPhotosFilesAndArchiveSize() {
        Photo third = pair("IMG_0003");
        marks.set(Map.of(PAIR, Mark.KEEP_RAW, JPG_ONLY, Mark.DELETE));

        Plan.Summary summary = Plan.build(List.of(PAIR, JPG_ONLY, third), marks).summary();

        assertThat(summary.asRaw()).isEqualTo(1);
        assertThat(summary.asJpg()).isEqualTo(1);
        assertThat(summary.deletedPhotos()).isEqualTo(1);
        assertThat(summary.filesToDelete()).isEqualTo(5);
        assertThat(summary.archiveSize()).isEqualTo(RAW_SIZE + JPG_SIZE + 2 * WriteThumbnail.ESTIMATED_SIZE);
    }

    @Test
    void previousExclusionsCanBeReappliedToNewPlan() {
        Plan first = Plan.build(List.of(PAIR, JPG_ONLY), marks);
        first.setIncluded(first.items(PlanGroup.THUMBNAILS).getFirst(), false);

        Plan second = Plan.build(List.of(PAIR, JPG_ONLY), marks);
        second.exclude(first.excluded());

        assertThat(second.total(PlanGroup.THUMBNAILS).count()).isEqualTo(1);
    }

    private static Photo pair(String name) {
        return Photo.withRaw(file(name + ".JPG", JPG_SIZE), file(name + ".CR3", RAW_SIZE));
    }

    private static PhotoFile file(String name, long size) {
        return PhotoFile.of(Path.of("/karta/DCIM/100EOSR5", name), size, Instant.EPOCH).orElseThrow();
    }
}
