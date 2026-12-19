package pl.bearl.photo.app.archive;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import pl.bearl.photo.domain.Mark;
import pl.bearl.photo.domain.Photo;
import pl.bearl.photo.domain.plan.Plan;
import pl.bearl.photo.domain.plan.PlanItem;

class ConflictFinderTest {

    @TempDir
    Path root;

    private ArchiveFixture fixture;
    private ConflictFinder finder;

    @BeforeEach
    void setUp() throws Exception {
        fixture = new ArchiveFixture(root);
        finder = new ConflictFinder(fixture.store);
    }

    @Test
    void emptyArchiveHasNoDuplicatesAndNoConflicts() throws Exception {
        Photo photo = Photo.jpgOnly(fixture.cardFile("IMG_0001.JPG", "zdjęcie 1"));

        TargetReport report = finder.find(ArchiveFixture.plan(List.of(photo), Map.of()), fixture.archive);

        assertThat(report.duplicates()).isEmpty();
        assertThat(report.conflicts()).isEmpty();
    }

    @Test
    void sameFileAlreadyArchivedIsDuplicateTogetherWithItsThumbnail() throws Exception {
        Photo photo = Photo.jpgOnly(fixture.cardFile("IMG_0001.JPG", "zdjęcie 1"));
        fixture.stored("JPG", "IMG_0001.JPG", "zdjęcie 1");
        fixture.stored("minis", "IMG_0001.JPG", "miniaturka");

        TargetReport report = finder.find(ArchiveFixture.plan(List.of(photo), Map.of()), fixture.archive);

        assertThat(report.duplicates()).hasSize(2)
                .hasExactlyElementsOfTypes(PlanItem.CopyFile.class, PlanItem.WriteThumbnail.class);
        assertThat(report.duplicatePhotos()).isEqualTo(1);
        assertThat(report.conflicts()).isEmpty();
    }

    @Test
    void otherFileWithSameNameAndSizeIsConflict() throws Exception {
        Photo photo = Photo.jpgOnly(fixture.cardFile("IMG_0001.JPG", "zdjęcie A"));
        Path other = fixture.stored("JPG", "IMG_0001.JPG", "zdjęcie B");
        fixture.stored("minis", "IMG_0001.JPG", "miniaturka");

        TargetReport report = finder.find(ArchiveFixture.plan(List.of(photo), Map.of()), fixture.archive);

        assertThat(report.duplicates()).isEmpty();
        assertThat(report.conflicts()).singleElement().satisfies(conflict -> {
            assertThat(conflict.photo()).isEqualTo(photo);
            assertThat(conflict.isThumbnail()).isFalse();
            assertThat(conflict.stored().path()).isEqualTo(other);
        });
    }

    @Test
    void keptRawIsComparedInRawFolder() throws Exception {
        Photo photo = Photo.withRaw(fixture.cardFile("IMG_0001.JPG", "jpg"), fixture.cardFile("IMG_0001.CR3", "raw"));
        fixture.stored("JPG", "IMG_0001.JPG", "inny jpg o innym rozmiarze");
        fixture.stored("RAW", "IMG_0001.CR3", "inny raw");

        TargetReport report = finder.find(ArchiveFixture.plan(List.of(photo), Map.of(photo, Mark.KEEP_RAW)),
                fixture.archive);

        assertThat(report.conflicts()).singleElement()
                .satisfies(conflict -> assertThat(conflict.item().fileName()).isEqualTo("IMG_0001.CR3"));
    }

    @Test
    void thumbnailOfPhotoMissingFromArchiveIsConflict() throws Exception {
        Photo photo = Photo.jpgOnly(fixture.cardFile("IMG_0001.JPG", "zdjęcie 1"));
        fixture.stored("minis", "IMG_0001.JPG", "miniaturka innego zdjęcia");

        TargetReport report = finder.find(ArchiveFixture.plan(List.of(photo), Map.of()), fixture.archive);

        assertThat(report.conflicts()).singleElement().satisfies(conflict -> assertThat(conflict.isThumbnail()).isTrue());
    }

    @Test
    void excludedCopyAndMarkedPhotosAreNotChecked() throws Exception {
        Photo excluded = Photo.jpgOnly(fixture.cardFile("IMG_0001.JPG", "A"));
        Photo marked = Photo.jpgOnly(fixture.cardFile("IMG_0002.JPG", "B"));
        fixture.stored("JPG", "IMG_0001.JPG", "inne");
        fixture.stored("JPG", "IMG_0002.JPG", "inne");
        Plan plan = ArchiveFixture.plan(List.of(excluded, marked), Map.of(marked, Mark.DELETE));
        plan.includedItems().stream()
                .filter(item -> item.photo().equals(excluded) && !(item instanceof PlanItem.DeleteFromCard))
                .forEach(item -> plan.setIncluded(item, false));

        TargetReport report = finder.find(plan, fixture.archive);

        assertThat(report.conflicts()).isEmpty();
    }
}
