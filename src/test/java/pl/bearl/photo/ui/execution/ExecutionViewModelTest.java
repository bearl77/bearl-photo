package pl.bearl.photo.ui.execution;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import pl.bearl.photo.app.archive.ArchiveFixture;
import pl.bearl.photo.app.archive.ConflictFinder;
import pl.bearl.photo.app.execution.CopyRun;
import pl.bearl.photo.app.execution.DeleteRun;
import pl.bearl.photo.app.execution.RunReport;
import pl.bearl.photo.app.execution.RunReport.Ending;
import pl.bearl.photo.app.port.PlanStore;
import pl.bearl.photo.app.resume.SavedRun;
import pl.bearl.photo.domain.CardFolder;
import pl.bearl.photo.domain.Photo;
import pl.bearl.photo.domain.plan.Plan;
import pl.bearl.photo.infra.FileSystemCardFiles;
import pl.bearl.photo.ui.ImmediateTasks;
import pl.bearl.photo.ui.MemorySettings;
import pl.bearl.photo.ui.execution.ExecutionViewModel.DeletePhase;
import pl.bearl.photo.ui.execution.ExecutionViewModel.State;
import pl.bearl.photo.ui.resume.PlanSaver;

class ExecutionViewModelTest {

    @TempDir
    Path root;

    private ArchiveFixture fixture;
    private Path cardFile;
    private int closed;
    private final List<RunReport> reports = new ArrayList<>();
    private final List<SavedRun> states = new ArrayList<>();
    private final MemorySettings settings = new MemorySettings();
    private final Map<Path, SavedRun> saved = new HashMap<>();
    private final PlanStore planStore = new PlanStore() {
        @Override
        public void save(SavedRun run, Path file) {
            saved.put(file, run);
        }

        @Override
        public SavedRun load(Path file) {
            return saved.get(file);
        }

        @Override
        public List<Path> findIn(Path folder) {
            return List.of();
        }
    };

    @BeforeEach
    void setUp() throws Exception {
        fixture = new ArchiveFixture(root);
        cardFile = fixture.card.resolve("IMG_0001.JPG");
    }

    @Test
    void asksBeforeDeletingAndDeletesAfterConfirmation() throws Exception {
        var model = model(false);
        model.close();
        assertThat(closed).isZero(); // w trakcie pracy nie ma powrotu

        model.start();

        assertThat(model.stateProperty().get()).isEqualTo(State.DONE);
        assertThat(model.copyBadgeProperty().get()).isEqualTo("Zakończone, komplet potwierdzony");
        assertThat(model.copyLeftProperty().get()).isEqualTo("2 z 2 plików skopiowano i zweryfikowano sumą kontrolną.");
        assertThat(model.deleteDialogProperty().get()).isTrue();
        assertThat(model.deleteDialogText()).contains("Plików do usunięcia: 1.");
        assertThat(cardFile).exists();
        model.close();
        assertThat(closed).isZero(); // najpierw odpowiedź na pytanie o kasowanie

        model.confirmDelete();

        assertThat(model.deletePhaseProperty().get()).isEqualTo(DeletePhase.DONE);
        assertThat(model.deleteLeftProperty().get()).isEqualTo("1 z 1 pliku usunięto z karty.");
        assertThat(cardFile).doesNotExist();
        model.close();
        assertThat(closed).isEqualTo(1);

        model.showReport();
        RunReport report = reports.getFirst();
        assertThat(report.ending()).isEqualTo(Ending.COMPLETE);
        assertThat(report.asJpg()).isEqualTo(1);
        assertThat(report.thumbnails()).isEqualTo(1);
        assertThat(report.copiedFiles()).isEqualTo(2);
        assertThat(report.deletedFiles()).isEqualTo(1);
        assertThat(report.problems()).isEmpty();
        assertThat(states.getFirst().done()).hasSize(3); // kopia, miniaturka i usunięcie z karty
    }

    @Test
    void abortingDeletionLeavesCardUntouched() throws Exception {
        var model = model(false);
        model.start();
        model.abortDelete();

        assertThat(model.deletePhaseProperty().get()).isEqualTo(DeletePhase.ABORTED);
        assertThat(model.deleteLeftProperty().get()).contains("karta zostaje nietknięta");
        assertThat(cardFile).exists();
        model.showReport();
        assertThat(reports.getFirst().ending()).isEqualTo(Ending.CARD_KEPT);
        assertThat(reports.getFirst().deletedFiles()).isZero();
        assertThat(states.getFirst().done()).hasSize(2);
        assertThat(states.getFirst().remaining()).hasSize(1);
    }

    @Test
    void keepCardSkipsDeletionQuestion() throws Exception {
        var model = model(true);
        model.start();

        assertThat(model.stateProperty().get()).isEqualTo(State.DONE);
        assertThat(model.deleteDialogProperty().get()).isFalse();
        assertThat(model.deleteBadgeProperty().get()).isEqualTo("Wyłączone");
        model.confirmDelete();
        assertThat(cardFile).exists();
    }

    @Test
    void stopNeedsConfirmationAndHoldsDeletion() throws Exception {
        var model = model(false);
        model.requestStop();
        assertThat(model.stopDialogProperty().get()).isTrue();
        model.cancelStop();
        assertThat(model.stopDialogProperty().get()).isFalse();

        model.requestStop();
        model.confirmStopAndSave(root.resolve("plany/przerwany"));
        model.start();

        assertThat(model.stateProperty().get()).isEqualTo(State.CANCELLED);
        Path planFile = root.resolve("plany/przerwany.bearlplan"); // rozszerzenie dopisane
        assertThat(saved).containsKey(planFile);
        assertThat(saved.get(planFile).done()).isEmpty();
        assertThat(settings.planFolder).isEqualTo(root.resolve("plany").toString());
        assertThat(model.statusProperty().get()).isEqualTo("Plan zapisany: " + planFile);
        assertThat(model.deletePhaseProperty().get()).isEqualTo(DeletePhase.HELD);
        assertThat(cardFile).exists();
        model.showReport();
        assertThat(reports.getFirst().ending()).isEqualTo(Ending.COPY_CANCELLED);
    }

    @Test
    void remainingTimeIsRoundedToMinutes() {
        assertThat(ExecutionViewModel.remaining(20)).isEqualTo("mniej niż minuta");
        assertThat(ExecutionViewModel.remaining(150)).isEqualTo("ok. 3 min");
    }

    private ExecutionViewModel model(boolean keepCard) throws Exception {
        Photo photo = Photo.jpgOnly(fixture.cardFile("IMG_0001.JPG", "jpg"));
        Plan plan = ArchiveFixture.plan(List.of(photo), Map.of());
        Path target = fixture.archive.resolve(keepCard ? "bez-usuwania" : "nowy");
        var report = new ConflictFinder(fixture.store).find(plan, target);
        var run = new CopyRun(fixture.store, source -> new byte[] {1, 2}, plan, report, Set.of());
        return new ExecutionViewModel(run,
                copied -> new DeleteRun(new FileSystemCardFiles(), fixture.store, plan, copied, Set.of()),
                target.toString(), new CardFolder(fixture.card, 1, 3, Optional.empty()), List.of(),
                keepCard ? 0 : 1, keepCard, new ImmediateTasks(), () -> 0L, () -> closed++,
                new RunReport.Context(fixture.card.toString(), target.toString(), target, Set.of()),
                (runReport, state) -> {
                    reports.add(runReport);
                    states.add(state);
                },
                new PlanSaver(planStore, settings, new ImmediateTasks()),
                done -> new SavedRun(fixture.card, target.toString(), keepCard, plan.includedItems(), done, Set.of(),
                        Instant.parse("2026-12-16T18:00:00Z")));
    }
}
