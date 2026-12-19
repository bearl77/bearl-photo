package pl.bearl.photo.ui.conflicts;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import pl.bearl.photo.app.archive.ArchiveFixture;
import pl.bearl.photo.app.archive.ConflictFinder;
import pl.bearl.photo.app.port.PreviewImage;
import pl.bearl.photo.app.port.PreviewReader;
import pl.bearl.photo.domain.CardFolder;
import pl.bearl.photo.domain.Mark;
import pl.bearl.photo.domain.Photo;
import pl.bearl.photo.domain.plan.Plan;
import pl.bearl.photo.ui.ImmediateTasks;
import pl.bearl.photo.ui.target.TargetSelection;

class ConflictsViewModelTest {

    @TempDir
    Path root;

    private ConflictsViewModel model;
    private final List<Set<Photo>> started = new ArrayList<>();

    @BeforeEach
    void setUp() throws Exception {
        var fixture = new ArchiveFixture(root);
        Photo first = Photo.jpgOnly(fixture.cardFile("IMG_0001.JPG", "A"));
        // Z konfliktem i z RAW, który bez „Zachowaj RAW” zostanie usunięty.
        Photo second = Photo.withRaw(fixture.cardFile("IMG_0002.JPG", "B"), fixture.cardFile("IMG_0002.CR3", "R"));
        Photo rawKept = Photo.withRaw(fixture.cardFile("IMG_0003.JPG", "C"), fixture.cardFile("IMG_0003.CR3", "R"));
        Photo rawDropped = Photo.withRaw(fixture.cardFile("IMG_0004.JPG", "D"), fixture.cardFile("IMG_0004.CR3", "R"));
        Photo marked = Photo.withRaw(fixture.cardFile("IMG_0005.JPG", "E"), fixture.cardFile("IMG_0005.CR3", "R"));
        fixture.stored("JPG", "IMG_0001.JPG", "inne zdjęcie");
        fixture.stored("JPG", "IMG_0002.JPG", "inne zdjęcie");
        Plan plan = ArchiveFixture.plan(List.of(first, second, rawKept, rawDropped, marked),
                Map.of(rawKept, Mark.KEEP_RAW, marked, Mark.DELETE));
        var report = new ConflictFinder(fixture.store).find(plan, fixture.archive);
        model = new ConflictsViewModel(plan, false, new TargetSelection("/archiwum", report),
                new CardFolder(fixture.card, 2, 2, Optional.empty()), new NoPreviews(), new ImmediateTasks(),
                ZoneId.of("Europe/Warsaw"), () -> { }, started::add);
    }

    @Test
    void everyConflictMustBeSkippedBeforeExecution() {
        assertThat(model.conflicts()).hasSize(2);
        assertThat(model.resolvedProperty().get()).isFalse();
        assertThat(model.summaryProperty().get()).startsWith("Konflikty: 2 · rozwiązane: 0.");

        model.toggle(model.conflicts().getFirst());
        assertThat(model.summaryProperty().get()).startsWith("Konflikty: 2 · rozwiązane: 1.");
        assertThat(model.resolvedProperty().get()).isFalse();

        model.skipAll();
        assertThat(model.resolvedProperty().get()).isTrue();
        assertThat(model.skippedPhotos()).hasSize(2);

        model.toggle(model.conflicts().getFirst());
        assertThat(model.resolvedProperty().get()).isFalse();
    }

    @Test
    void deletionsWithoutArchiveCopyNeedConfirmation() {
        model.skipAll();

        // IMG_0002 jest pominięte, więc jego RAW zostaje na karcie: liczy się tylko IMG_0004.CR3.
        assertThat(model.deletionsProperty().get()).isEqualTo(new ConflictsViewModel.Deletions(2, 1, 1));
        assertThat(model.canStartProperty().get()).isFalse();

        model.start();
        assertThat(started).isEmpty();
        model.confirmedProperty().set(true);
        assertThat(model.canStartProperty().get()).isTrue();
        model.start();
        assertThat(started).singleElement().satisfies(skipped -> assertThat(skipped).hasSize(2));

        model.toggle(model.conflicts().get(1)); // IMG_0002 wraca do planu: zmienia się liczba RAW
        assertThat(model.deletionsProperty().get().unkeptRaw()).isEqualTo(2);
        assertThat(model.confirmedProperty().get()).isFalse();
        assertThat(model.canStartProperty().get()).isFalse();
    }

    @Test
    void detailShowsDatesAndSizesOfBothFiles() {
        assertThat(model.detail(model.conflicts().getFirst()))
                .startsWith("Na karcie: 14.12.2026, 1 B. W archiwum: inne zdjęcie z ")
                .endsWith(", 13 B.");
    }

    private static final class NoPreviews implements PreviewReader {
        @Override
        public PreviewImage thumbnail(Path file) throws java.io.IOException {
            throw new java.io.IOException("brak");
        }

        @Override
        public PreviewImage preview(Path file) throws java.io.IOException {
            throw new java.io.IOException("brak");
        }
    }
}
