package pl.bearl.photo.ui.report;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import pl.bearl.photo.app.UserText;
import pl.bearl.photo.app.execution.RunReport;
import pl.bearl.photo.app.execution.RunReport.Ending;
import pl.bearl.photo.app.port.PlanStore;
import pl.bearl.photo.app.resume.SavedRun;
import pl.bearl.photo.ui.ImmediateTasks;
import pl.bearl.photo.ui.Language;
import pl.bearl.photo.ui.MemorySettings;
import pl.bearl.photo.ui.Messages;
import pl.bearl.photo.ui.report.ReportViewModel.EjectState;
import pl.bearl.photo.ui.report.ReportViewModel.Level;
import pl.bearl.photo.ui.resume.PlanSaver;

class ReportViewModelTest {

    private static final Path CARD = Path.of("/media/bearl/EOS_DIGITAL/DCIM/101CANON");
    private static final Path TARGET = Path.of("/srv/zdjecia/Styczeń2026");
    private static final SavedRun STATE = new SavedRun(CARD, "smb://nas/zdjecia/Styczeń2026", false, List.of(),
            Set.of(), Set.of(), Instant.parse("2026-12-16T18:00:00Z"));

    private final List<Path> ejected = new ArrayList<>();
    private final List<Path> opened = new ArrayList<>();
    private int newImports;
    private final List<Path> savedPlans = new ArrayList<>();

    @Test
    void finishedArchiveKeepsCardConnectedUntilAsked() {
        var model = model(report(Ending.COMPLETE, List.of("IMG_4106 (CR3, JPG)"), List.of()), null);

        assertThat(model.resumable()).isFalse();
        assertThat(ejected).isEmpty();
        assertThat(model.ejectStateProperty().get()).isEqualTo(EjectState.CONNECTED);
        assertThat(model.cardInfoProperty().get()).isEqualTo("Karta jest nadal podłączona.");

        model.ejectCard();
        assertThat(ejected).containsExactly(CARD);
        assertThat(model.ejectStateProperty().get()).isEqualTo(EjectState.EJECTED);
        assertThat(model.cardInfoProperty().get()).isEqualTo("Karta została bezpiecznie odłączona. Możesz ją wyjąć z czytnika.");
        assertThat(model.level()).isEqualTo(Level.OK);
        assertThat(model.title()).isEqualTo("Archiwizacja zakończona");
        var stats = model.stats();
        assertThat(stats.get(0).value()).isEqualTo("17");
        assertThat(stats.get(0).caption()).isEqualTo("3 jako RAW, 14 jako JPG, plus 17 miniaturek");
        assertThat(stats.get(1).value()).isEqualTo("39");
        assertThat(stats.get(2).value()).isEqualTo("1");
        assertThat(stats.get(3).caption()).isEqualTo("wszystkie sumy kontrolne zgodne");
        assertThat(model.details()).extracting(row -> row[1])
                .contains("IMG_4106 (CR3, JPG): konflikt nazw w folderze docelowym", "1 min 52 s");
    }

    @Test
    void interruptedRunKeepsCardConnectedUntilAsked() {
        var model = model(report(Ending.COPY_CANCELLED, List.of(), List.of()), null);

        assertThat(ejected).isEmpty();
        assertThat(model.ejectStateProperty().get()).isEqualTo(EjectState.CONNECTED);
        assertThat(model.resumable()).isTrue();
        model.savePlan(Path.of("/tmp/plan.bearlplan"));
        assertThat(savedPlans).containsExactly(Path.of("/tmp/plan.bearlplan"));
        assertThat(model.noteProperty().get()).isEqualTo("Plan zapisany: /tmp/plan.bearlplan");
        assertThat(model.level()).isEqualTo(Level.WARNING);
        assertThat(model.stats().get(1).caption()).isEqualTo("nic nie usunięto, brak kompletu");

        model.ejectCard();
        assertThat(ejected).containsExactly(CARD);
    }

    @Test
    void ejectFailureIsShownAndCanBeRetried() {
        var model = model(report(Ending.DELETE_FAILED,
                List.of(), List.of(new RunReport.Problem("IMG_0001.JPG", UserText.of("problem.delete.changed")))), "target is busy");

        assertThat(model.ejectStateProperty().get()).isEqualTo(EjectState.CONNECTED);
        model.ejectCard();
        assertThat(model.ejectStateProperty().get()).isEqualTo(EjectState.FAILED);
        assertThat(model.cardInfoProperty().get()).contains("target is busy");
        assertThat(model.level()).isEqualTo(Level.ERROR);
        assertThat(model.problems()).containsExactly(
                "IMG_0001.JPG: plik na karcie zmienił się od wczytania folderu albo go nie ma");
        Messages.setLanguage(Language.ENGLISH);
        try {
            assertThat(model.problems()).containsExactly(
                    "IMG_0001.JPG: the file on the card has changed since the folder was loaded, or it is gone");
        } finally {
            Messages.setLanguage(Language.POLISH);
        }
    }

    @Test
    void opensArchiveAndStartsNewImport() {
        var model = model(report(Ending.CARD_KEPT, List.of(), List.of()), null);
        model.openArchive();
        model.newImport();

        assertThat(opened).containsExactly(TARGET);
        assertThat(newImports).isEqualTo(1);
        assertThat(model.stats().get(1).caption()).isEqualTo("karta bez zmian");
    }

    private ReportViewModel model(RunReport report, String ejectError) {
        return new ReportViewModel(report, CARD, card -> {
            if (ejectError != null) {
                throw new IOException(ejectError);
            }
            ejected.add(card);
        }, opened::add, new ImmediateTasks(), () -> newImports++, () -> { }, STATE,
                new PlanSaver(new PlanStore() {
                    @Override
                    public void save(SavedRun run, Path file) {
                        savedPlans.add(file);
                    }

                    @Override
                    public SavedRun load(Path file) {
                        throw new UnsupportedOperationException();
                    }

                    @Override
                    public List<Path> findIn(Path folder) {
                        return List.of();
                    }
                }, new MemorySettings(), new ImmediateTasks()));
    }

    private static RunReport report(Ending ending, List<String> skipped, List<RunReport.Problem> problems) {
        return new RunReport(CARD.toString(), "smb://nas/zdjecia/Styczeń2026", TARGET, ending,
                3, 14, 17, 34, 0, 279_200_000, ending == Ending.COMPLETE ? 39 : 0, skipped, problems,
                Duration.ofSeconds(112));
    }
}
