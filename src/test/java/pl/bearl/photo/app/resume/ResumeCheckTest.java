package pl.bearl.photo.app.resume;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import pl.bearl.photo.app.archive.ArchiveFixture;
import pl.bearl.photo.infra.FileSystemCardFiles;

class ResumeCheckTest {

    @TempDir
    Path root;

    private ArchiveFixture fixture;
    private ResumeFixture plan;

    @BeforeEach
    void setUp() throws Exception {
        fixture = new ArchiveFixture(root);
        plan = new ResumeFixture(fixture);
    }

    @Test
    void unchangedCardAllowsResume() throws Exception {
        var result = ResumeCheck.check(plan.run("/srv", Set.of(), Set.of()), new FileSystemCardFiles());

        assertThat(result.ok()).isTrue();
        assertThat(result.warnings()).isEmpty();
    }

    @Test
    void missingFileToCopyBlocksAndMissingFileToDeleteWarns() throws Exception {
        Files.delete(fixture.card.resolve("IMG_0001.CR3")); // do skopiowania (zachowany RAW)
        Files.delete(fixture.card.resolve("IMG_0002.JPG")); // tylko do usunięcia

        var result = ResumeCheck.check(plan.run("/srv", Set.of(), Set.of()), new FileSystemCardFiles());

        assertThat(result.ok()).isFalse();
        assertThat(result.blocking()).containsExactly("IMG_0001.CR3");
        assertThat(result.warnings()).containsExactly("IMG_0002.JPG");
    }

    @Test
    void doneItemsAreNotChecked() throws Exception {
        Files.delete(fixture.card.resolve("IMG_0001.CR3"));
        var done = new HashSet<>(plan.copyItemsOf(plan.kept));
        plan.plan.includedItems().stream()
                .filter(item -> item.photo().equals(plan.kept)).forEach(done::add);

        var result = ResumeCheck.check(plan.run("/srv", done, Set.of()), new FileSystemCardFiles());

        assertThat(result.ok()).isTrue();
    }
}
