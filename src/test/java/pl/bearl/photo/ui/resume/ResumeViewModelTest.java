package pl.bearl.photo.ui.resume;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import pl.bearl.photo.app.archive.ArchiveFixture;
import pl.bearl.photo.app.resume.ResumeFixture;
import pl.bearl.photo.app.resume.SavedRun;
import pl.bearl.photo.infra.FileSystemCardFiles;
import pl.bearl.photo.ui.ImmediateTasks;
import pl.bearl.photo.ui.resume.ResumeViewModel.Availability;

class ResumeViewModelTest {

    @TempDir
    Path root;

    private ArchiveFixture fixture;
    private ResumeFixture plan;
    private Path target;
    private final List<ResumeViewModel.Resume> continued = new ArrayList<>();

    @BeforeEach
    void setUp() throws Exception {
        fixture = new ArchiveFixture(root);
        plan = new ResumeFixture(fixture);
        target = Files.createDirectories(fixture.archive.resolve("Grudzień2026"));
    }

    @Test
    void showsProgressAndContinuesWithRemainingItems() {
        var model = model(plan.run(target.toString(), new HashSet<>(plan.copyItemsOf(plan.kept)), Set.of()));
        model.recheck();

        assertThat(model.progressText()).isEqualTo("2 z 9 pozycji wykonane");
        assertThat(model.progressDetails()).containsExactly("Kopiowanie: 2 z 4",
                "Usuwanie z karty: 0 z 5 (zacznie się po weryfikacji kompletu)", "Zapisano: 16.12.2026, 19:07");
        assertThat(model.folderStateProperty().get()).isEqualTo(Availability.AVAILABLE);
        assertThat(model.targetStateProperty().get()).isEqualTo(Availability.AVAILABLE);
        assertThat(model.canContinueProperty().get()).isTrue();

        model.continueRun();

        assertThat(continued).singleElement().satisfies(resume -> {
            assertThat(resume.run().remaining()).hasSize(7);
            assertThat(resume.report().target()).isEqualTo(target);
        });
    }

    @Test
    void missingTargetBlocksUntilPathIsCorrected() throws Exception {
        var model = model(plan.run(fixture.archive.resolve("nie-ma").toString(), Set.of(), Set.of()));
        model.recheck();

        assertThat(model.targetStateProperty().get()).isEqualTo(Availability.MISSING);
        assertThat(model.problemProperty().get()).startsWith("Folder docelowy jest niedostępny.");
        assertThat(model.canContinueProperty().get()).isFalse();

        model.targetProperty().set(target.toString());

        assertThat(model.targetStateProperty().get()).isEqualTo(Availability.AVAILABLE);
        assertThat(model.canContinueProperty().get()).isTrue();
    }

    @Test
    void planSavedBeforeChoosingTargetAsksForIt() {
        var model = model(plan.run("", Set.of(), Set.of()));
        model.recheck();

        assertThat(model.targetStateProperty().get()).isEqualTo(Availability.EMPTY);
        assertThat(model.problemProperty().get()).startsWith("Plan zapisano przed wyborem folderu docelowego.");
        assertThat(model.canContinueProperty().get()).isFalse();

        model.targetProperty().set(target.toString());

        assertThat(model.targetStateProperty().get()).isEqualTo(Availability.AVAILABLE);
        assertThat(model.canContinueProperty().get()).isTrue();
    }

    @Test
    void cardInAnotherFolderCanBePointedTo() throws Exception {
        Path moved = Files.createDirectories(root.resolve("inna-karta/DCIM/100EOSR5"));
        try (var files = Files.list(fixture.card)) {
            for (Path file : files.toList()) {
                Files.copy(file, moved.resolve(file.getFileName()), StandardCopyOption.COPY_ATTRIBUTES);
            }
        }
        var model = model(plan.run(target.toString(), Set.of(), Set.of())
                .withFolder(root.resolve("odlaczona/DCIM/100EOSR5")));
        model.recheck();
        assertThat(model.folderStateProperty().get()).isEqualTo(Availability.MISSING);

        model.folderProperty().set(moved.toString());

        assertThat(model.folderStateProperty().get()).isEqualTo(Availability.AVAILABLE);
        assertThat(model.problemProperty().get()).isEmpty();
        model.continueRun();
        assertThat(continued.getFirst().run().folder()).isEqualTo(moved);
    }

    @Test
    void changedFileOnCardBlocksResume() throws Exception {
        Files.writeString(fixture.card.resolve("IMG_0003.JPG"), "inne zdjęcie");
        var model = model(plan.run(target.toString(), Set.of(), Set.of()));
        model.recheck();

        assertThat(model.problemProperty().get()).contains("IMG_0003.JPG");
        assertThat(model.canContinueProperty().get()).isFalse();
    }

    private ResumeViewModel model(SavedRun run) {
        return new ResumeViewModel(root.resolve("plan.bearlplan"), run, new FileSystemCardFiles(), fixture.store,
                new ImmediateTasks(), ZoneId.of("Europe/Warsaw"), () -> { }, file -> { }, continued::add);
    }
}
