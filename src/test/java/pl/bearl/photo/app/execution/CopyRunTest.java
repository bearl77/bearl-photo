package pl.bearl.photo.app.execution;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import pl.bearl.photo.app.UserText;
import pl.bearl.photo.app.archive.ArchiveFixture;
import pl.bearl.photo.app.archive.ConflictFinder;
import pl.bearl.photo.app.archive.TargetReport;
import pl.bearl.photo.app.execution.ItemOutcome.Status;
import pl.bearl.photo.app.port.ThumbnailMaker;
import pl.bearl.photo.domain.Mark;
import pl.bearl.photo.domain.Photo;
import pl.bearl.photo.domain.plan.Plan;

class CopyRunTest {

    @TempDir
    Path root;

    private ArchiveFixture fixture;
    private Photo pair;
    private Photo jpgOnly;
    private Plan plan;
    private Path target;
    private final List<CopyProgress> progress = new ArrayList<>();

    @BeforeEach
    void setUp() throws Exception {
        fixture = new ArchiveFixture(root);
        pair = Photo.withRaw(fixture.cardFile("IMG_0001.JPG", "jpg 1"), fixture.cardFile("IMG_0001.CR3", "raw 1"));
        jpgOnly = Photo.jpgOnly(fixture.cardFile("IMG_0002.JPG", "jpg 2"));
        plan = ArchiveFixture.plan(List.of(pair, jpgOnly), Map.of(pair, Mark.KEEP_RAW));
        target = fixture.archive.resolve("Grudzień2026");
    }

    @Test
    void createsFoldersCopiesFilesAndWritesThumbnails() throws Exception {
        CopyResult result = run(Set.of(), source -> ("miniaturka " + source.getFileName()).getBytes(StandardCharsets.UTF_8));

        assertThat(result.complete()).isTrue();
        assertThat(result.count(Status.COPIED)).isEqualTo(4);
        assertThat(target.resolve("RAW/IMG_0001.CR3")).hasContent("raw 1");
        assertThat(target.resolve("JPG/IMG_0002.JPG")).hasContent("jpg 2");
        assertThat(target.resolve("minis/IMG_0001.JPG")).hasContent("miniaturka IMG_0001.CR3");
        assertThat(target.resolve("minis/IMG_0002.JPG")).hasContent("miniaturka IMG_0002.JPG");
        assertThat(Files.exists(target.resolve("JPG/IMG_0001.JPG"))).isFalse(); // niezachowana wersja
        assertThat(progress.getLast()).satisfies(last -> {
            assertThat(last.doneFiles()).isEqualTo(4);
            assertThat(last.fraction()).isEqualTo(1.0);
            assertThat(last.current()).isEmpty();
        });
    }

    @Test
    void skippedPhotosAndDuplicatesAreNotWritten() throws Exception {
        Files.createDirectories(target.resolve("JPG"));
        Files.writeString(target.resolve("JPG/IMG_0002.JPG"), "jpg 2");

        CopyResult result = run(Set.of(pair), source -> new byte[] {1});

        assertThat(result.complete()).isTrue();
        assertThat(result.count(Status.DUPLICATE)).isEqualTo(1);
        assertThat(result.count(Status.COPIED)).isEqualTo(1); // tylko miniaturka IMG_0002
        assertThat(Files.exists(target.resolve("RAW/IMG_0001.CR3"))).isFalse();
    }

    @Test
    void failedFileDoesNotStopOthersButBlocksCompleteness() throws Exception {
        CopyResult result = run(Set.of(), source -> {
            throw new IOException("uszkodzony podgląd");
        });

        assertThat(result.complete()).isFalse();
        assertThat(result.failures()).hasSize(2)
                .allSatisfy(failure -> assertThat(failure.error()).isEqualTo(UserText.plain("uszkodzony podgląd")));
        assertThat(target.resolve("RAW/IMG_0001.CR3")).hasContent("raw 1");
    }

    @Test
    void cancellingStopsBeforeNextFile() throws Exception {
        TargetReport report = new ConflictFinder(fixture.store).find(plan, target);
        int[] asked = {0};

        CopyResult result = new CopyRun(fixture.store, source -> new byte[] {1}, plan, report, Set.of())
                .run(progress::add, () -> ++asked[0] > 1);

        assertThat(result.cancelled()).isTrue();
        assertThat(result.complete()).isFalse();
        assertThat(result.count(Status.COPIED)).isEqualTo(1);
        assertThat(result.count(Status.NOT_DONE)).isEqualTo(3);
    }

    private CopyResult run(Set<Photo> skipped, ThumbnailMaker thumbnails) throws IOException {
        TargetReport report = new ConflictFinder(fixture.store).find(plan, target);
        return new CopyRun(fixture.store, thumbnails, plan, report, skipped).run(progress::add, () -> false);
    }
}
