package pl.bearl.photo.app.resume;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import pl.bearl.photo.app.archive.ArchiveFixture;
import pl.bearl.photo.domain.plan.PlanItem;

class SavedRunTest {

    @TempDir
    Path root;

    private ResumeFixture plan;

    @BeforeEach
    void setUp() throws Exception {
        plan = new ResumeFixture(new ArchiveFixture(root));
    }

    @Test
    void remainingSkipsDoneItemsAndSkippedPhotos() {
        Set<PlanItem> done = new HashSet<>(plan.copyItemsOf(plan.kept));
        SavedRun run = plan.run("/srv/archiwum", done, Set.of(plan.jpgOnly));

        assertThat(run.remaining()).noneMatch(done::contains).noneMatch(item -> item.photo().equals(plan.jpgOnly));
        assertThat(run.copyProgress()).isEqualTo(new SavedRun.Progress(2, 2)); // kopia i miniaturka IMG_0001
        assertThat(run.deleteProgress()).isEqualTo(new SavedRun.Progress(0, 4));
        assertThat(run.photos()).containsExactly(plan.kept, plan.marked, plan.jpgOnly);
    }

    @Test
    void movingFolderKeepsNamesSizesAndDoneItems() {
        SavedRun run = plan.run("/srv/archiwum", new HashSet<>(plan.copyItemsOf(plan.kept)), Set.of(plan.jpgOnly));
        Path other = Path.of("/media/bearl/EOS_DIGITAL2/DCIM/100EOSR5");

        SavedRun moved = run.withFolder(other);

        assertThat(moved.folder()).isEqualTo(other);
        assertThat(moved.items()).hasSameSizeAs(run.items())
                .allMatch(item -> item.photo().jpg().path().getParent().equals(other));
        assertThat(moved.done()).hasSize(2);
        assertThat(moved.skipped()).singleElement()
                .satisfies(photo -> assertThat(photo.jpg().path()).isEqualTo(other.resolve("IMG_0003.JPG")));
        assertThat(moved.remaining()).hasSameSizeAs(run.remaining());
        assertThat(moved.items().getFirst().size()).isEqualTo(run.items().getFirst().size());
    }
}
