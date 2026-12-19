package pl.bearl.photo.app.execution;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import pl.bearl.photo.app.UserText;
import pl.bearl.photo.app.archive.ArchiveFixture;
import pl.bearl.photo.app.archive.ConflictFinder;
import pl.bearl.photo.app.execution.RunReport.Ending;
import pl.bearl.photo.domain.Mark;
import pl.bearl.photo.domain.Photo;
import pl.bearl.photo.domain.plan.Plan;
import pl.bearl.photo.infra.FileSystemCardFiles;

class RunReportTest {

    @TempDir
    Path root;

    private ArchiveFixture fixture;
    private Photo kept;
    private Photo jpgOnly;
    private Plan plan;
    private Path target;

    @BeforeEach
    void setUp() throws Exception {
        fixture = new ArchiveFixture(root);
        kept = Photo.withRaw(fixture.cardFile("IMG_0001.JPG", "jpg 1"), fixture.cardFile("IMG_0001.CR3", "raw 1"));
        Photo marked = Photo.withRaw(fixture.cardFile("IMG_0002.JPG", "jpg 2"), fixture.cardFile("IMG_0002.CR3", "raw 2"));
        jpgOnly = Photo.jpgOnly(fixture.cardFile("IMG_0003.JPG", "jpg 3"));
        plan = ArchiveFixture.plan(List.of(kept, marked, jpgOnly), Map.of(kept, Mark.KEEP_RAW, marked, Mark.DELETE));
        target = fixture.archive.resolve("nowy");
    }

    @Test
    void countsArchivedDeletedAndSkippedPhotos() throws Exception {
        Set<Photo> skipped = Set.of(jpgOnly);
        CopyResult copy = copy(skipped);
        DeleteResult delete = new DeleteRun(new FileSystemCardFiles(), fixture.store, plan, copy, skipped)
                .run(p -> { }, () -> false);

        RunReport report = RunReport.of(context(skipped), Ending.COMPLETE, Optional.of(copy), Optional.of(delete),
                Optional.empty(), Duration.ofSeconds(112));

        assertThat(report.asRaw()).isEqualTo(1);
        assertThat(report.asJpg()).isZero();
        assertThat(report.archivedPhotos()).isEqualTo(1);
        assertThat(report.thumbnails()).isEqualTo(1);
        assertThat(report.copiedFiles()).isEqualTo(2);
        assertThat(report.copiedBytes()).isEqualTo("raw 1".length());
        assertThat(report.deletedFiles()).isEqualTo(4); // JPG i CR3 zachowanego oraz oba pliki usuwanego zdjęcia
        assertThat(report.skippedPhotos()).containsExactly("IMG_0003 (JPG)");
        assertThat(report.problems()).isEmpty();
    }

    @Test
    void duplicatesCountAsArchivedButNotAsCopied() throws Exception {
        Files.createDirectories(target.resolve("RAW"));
        Files.writeString(target.resolve("RAW/IMG_0001.CR3"), "raw 1");

        RunReport report = RunReport.of(context(Set.of()), Ending.CARD_KEPT, Optional.of(copy(Set.of())),
                Optional.empty(), Optional.empty(), Duration.ZERO);

        assertThat(report.asRaw()).isEqualTo(1);
        assertThat(report.asJpg()).isEqualTo(1);
        assertThat(report.duplicatePhotos()).isEqualTo(1);
        assertThat(report.copiedFiles()).isEqualTo(3); // JPG i dwie miniaturki
        assertThat(report.deletedFiles()).isZero();
    }

    @Test
    void generalErrorIsReportedWithoutResults() {
        RunReport report = RunReport.of(context(Set.of()), Ending.COPY_FAILED, Optional.empty(), Optional.empty(),
                Optional.of(UserText.plain("Brak połączenia z serwerem")), Duration.ofSeconds(3));

        assertThat(report.archivedPhotos()).isZero();
        assertThat(report.problems()).containsExactly(new RunReport.Problem("", UserText.plain("Brak połączenia z serwerem")));
        assertThat(report.ending().finished()).isFalse();
    }

    private RunReport.Context context(Set<Photo> skipped) {
        return new RunReport.Context(fixture.card.toString(), "smb://nas/zdjecia/nowy", target, skipped);
    }

    private CopyResult copy(Set<Photo> skipped) throws Exception {
        var report = new ConflictFinder(fixture.store).find(plan, target);
        return new CopyRun(fixture.store, source -> new byte[] {1}, plan, report, skipped).run(p -> { }, () -> false);
    }
}
