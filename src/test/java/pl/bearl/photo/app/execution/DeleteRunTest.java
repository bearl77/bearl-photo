package pl.bearl.photo.app.execution;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import pl.bearl.photo.app.archive.ArchiveFixture;
import pl.bearl.photo.app.archive.ConflictFinder;
import pl.bearl.photo.domain.Mark;
import pl.bearl.photo.domain.Photo;
import pl.bearl.photo.domain.plan.Plan;
import pl.bearl.photo.infra.FileSystemCardFiles;

class DeleteRunTest {

    @TempDir
    Path root;

    private ArchiveFixture fixture;
    private Photo kept;
    private Photo marked;
    private Photo jpgOnly;
    private Plan plan;
    private Path target;
    private final List<CopyProgress> progress = new ArrayList<>();

    @BeforeEach
    void setUp() throws Exception {
        fixture = new ArchiveFixture(root);
        kept = Photo.withRaw(fixture.cardFile("IMG_0001.JPG", "jpg 1"), fixture.cardFile("IMG_0001.CR3", "raw 1"));
        marked = Photo.withRaw(fixture.cardFile("IMG_0002.JPG", "jpg 2"), fixture.cardFile("IMG_0002.CR3", "raw 2"));
        jpgOnly = Photo.jpgOnly(fixture.cardFile("IMG_0003.JPG", "jpg 3"));
        plan = ArchiveFixture.plan(List.of(kept, marked, jpgOnly), Map.of(kept, Mark.KEEP_RAW, marked, Mark.DELETE));
        target = fixture.archive.resolve("nowy");
    }

    @Test
    void deletesEveryPlannedFileAfterCompleteCopy() throws Exception {
        DeleteResult result = deleteRun(copy(Set.of()), Set.of()).run(progress::add, () -> false);

        assertThat(result.complete()).isTrue();
        assertThat(result.count(DeleteOutcome.Status.DELETED)).isEqualTo(5);
        try (var left = Files.list(fixture.card)) {
            assertThat(left).isEmpty(); // po wykonaniu planu w folderze nie zostaje żaden plik zdjęcia
        }
        assertThat(target.resolve("RAW/IMG_0001.CR3")).hasContent("raw 1");
        assertThat(progress.getLast().doneFiles()).isEqualTo(5);
    }

    @Test
    void refusesToStartWithoutCompleteCopy() throws Exception {
        CopyResult incomplete = new CopyResult(List.of(), true);

        assertThatThrownBy(() -> deleteRun(incomplete, Set.of())).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void skippedPhotosStayOnCard() throws Exception {
        DeleteResult result = deleteRun(copy(Set.of(jpgOnly)), Set.of(jpgOnly)).run(progress::add, () -> false);

        assertThat(result.complete()).isTrue();
        assertThat(fixture.card.resolve("IMG_0003.JPG")).exists();
    }

    @Test
    void changedCardFileOrMissingArchiveCopyIsNotDeleted() throws Exception {
        CopyResult copied = copy(Set.of());
        Files.writeString(fixture.card.resolve("IMG_0003.JPG"), "zmieniony plik"); // ktoś podmienił plik
        Files.delete(target.resolve("RAW/IMG_0001.CR3")); // kopia zniknęła z archiwum

        DeleteResult result = deleteRun(copied, Set.of()).run(progress::add, () -> false);

        assertThat(result.complete()).isFalse();
        assertThat(result.failures()).extracting(failure -> failure.item().fileName())
                .containsExactlyInAnyOrder("IMG_0001.JPG", "IMG_0001.CR3", "IMG_0003.JPG");
        assertThat(fixture.card.resolve("IMG_0001.CR3")).exists();
        assertThat(fixture.card.resolve("IMG_0001.JPG")).exists();
        assertThat(fixture.card.resolve("IMG_0003.JPG")).exists();
        assertThat(fixture.card.resolve("IMG_0002.CR3")).doesNotExist(); // oznaczone X: usunięte
    }

    @Test
    void cancellingStopsBeforeNextFile() throws Exception {
        int[] asked = {0};

        DeleteResult result = deleteRun(copy(Set.of()), Set.of()).run(progress::add, () -> ++asked[0] > 2);

        assertThat(result.cancelled()).isTrue();
        assertThat(result.count(DeleteOutcome.Status.DELETED)).isEqualTo(2);
        assertThat(result.count(DeleteOutcome.Status.NOT_DONE)).isEqualTo(3);
    }

    private CopyResult copy(Set<Photo> skipped) throws Exception {
        var report = new ConflictFinder(fixture.store).find(plan, target);
        CopyResult result = new CopyRun(fixture.store, source -> new byte[] {1}, plan, report, skipped)
                .run(p -> { }, () -> false);
        assertThat(result.complete()).isTrue();
        return result;
    }

    private DeleteRun deleteRun(CopyResult copied, Set<Photo> skipped) {
        return new DeleteRun(new FileSystemCardFiles(), fixture.store, plan, copied, skipped);
    }
}
