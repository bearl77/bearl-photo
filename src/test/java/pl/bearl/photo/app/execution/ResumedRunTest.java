package pl.bearl.photo.app.execution;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import pl.bearl.photo.app.UserText;
import pl.bearl.photo.app.archive.ArchiveFixture;
import pl.bearl.photo.app.archive.ConflictFinder;
import pl.bearl.photo.app.resume.ResumeFixture;
import pl.bearl.photo.app.resume.SavedRun;
import pl.bearl.photo.domain.plan.Plan;
import pl.bearl.photo.domain.plan.PlanItem;
import pl.bearl.photo.infra.FileSystemCardFiles;

/** Przerwanie po części plików i wznowienie: wykonane pozycje nie są powtarzane. */
class ResumedRunTest {

    @TempDir
    Path root;

    private ArchiveFixture fixture;
    private ResumeFixture plan;
    private Path target;

    @BeforeEach
    void setUp() throws Exception {
        fixture = new ArchiveFixture(root);
        plan = new ResumeFixture(fixture);
        target = fixture.archive.resolve("nowy");
    }

    @Test
    void resumeCopiesOnlyRemainingFilesAndThenDeletes() throws Exception {
        SavedRun interrupted = interruptAfterTwoFiles();
        assertThat(interrupted.done()).hasSize(2);

        Plan whole = Plan.of(interrupted.items());
        var report = new ConflictFinder(fixture.store).find(Plan.of(interrupted.remaining()), target);
        assertThat(report.conflicts()).isEmpty();
        assertThat(report.duplicates()).isEmpty(); // wykonane pozycje nie są sprawdzane ponownie
        var copy = new CopyRun(fixture.store, source -> new byte[] {7}, whole, report, Set.of(), interrupted.done());
        assertThat(copy.filesToWrite()).isEqualTo(2);

        CopyResult copied = copy.run(p -> { }, () -> false);

        assertThat(copied.complete()).isTrue();
        assertThat(copied.count(ItemOutcome.Status.DONE_BEFORE)).isEqualTo(2);
        assertThat(copied.count(ItemOutcome.Status.COPIED)).isEqualTo(2);
        DeleteResult deleted = new DeleteRun(new FileSystemCardFiles(), fixture.store, whole, copied, Set.of(),
                interrupted.done()).run(p -> { }, () -> false);
        assertThat(deleted.complete()).isTrue();
        try (var left = Files.list(fixture.card)) {
            assertThat(left).isEmpty();
        }
    }

    @Test
    void fileCopiedBeforeButMissingNowBlocksCompleteness() throws Exception {
        SavedRun interrupted = interruptAfterTwoFiles();
        Files.delete(target.resolve("RAW/IMG_0001.CR3"));
        Plan whole = Plan.of(interrupted.items());
        var report = new ConflictFinder(fixture.store).find(Plan.of(interrupted.remaining()), target);

        CopyResult copied = new CopyRun(fixture.store, source -> new byte[] {7}, whole, report, Set.of(),
                interrupted.done()).run(p -> { }, () -> false);

        assertThat(copied.complete()).isFalse();
        assertThat(copied.failures()).singleElement()
                .satisfies(failure -> assertThat(failure.error()).isEqualTo(UserText.of("problem.copy.missing")));
    }

    /** Pierwsze uruchomienie przerwane po dwóch plikach (kopia i miniaturka IMG_0001). */
    private SavedRun interruptAfterTwoFiles() throws Exception {
        var report = new ConflictFinder(fixture.store).find(plan.plan, target);
        int[] started = {0};
        CopyResult first = new CopyRun(fixture.store, source -> new byte[] {7}, plan.plan, report, Set.of())
                .run(p -> { }, () -> started[0]++ >= 2);
        assertThat(first.cancelled()).isTrue();
        Set<PlanItem> done = new HashSet<>();
        first.outcomes().stream().filter(ItemOutcome::ok).map(ItemOutcome::item).forEach(done::add);
        return plan.run(target.toString(), done, Set.of());
    }
}
