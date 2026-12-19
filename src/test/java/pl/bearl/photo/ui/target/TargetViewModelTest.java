package pl.bearl.photo.ui.target;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import pl.bearl.photo.app.archive.ArchiveFixture;
import pl.bearl.photo.app.archive.TargetKind;
import pl.bearl.photo.domain.CardFolder;
import pl.bearl.photo.domain.Photo;
import pl.bearl.photo.ui.ImmediateTasks;
import pl.bearl.photo.ui.MemorySettings;
import pl.bearl.photo.ui.target.TargetViewModel.StatusLevel;

class TargetViewModelTest {

    @TempDir
    Path root;

    private ArchiveFixture fixture;
    private final MemorySettings settings = new MemorySettings();
    private final List<TargetSelection> checked = new ArrayList<>();
    private TargetViewModel model;

    @BeforeEach
    void setUp() throws Exception {
        fixture = new ArchiveFixture(root);
        Photo photo = Photo.jpgOnly(fixture.cardFile("IMG_0001.JPG", "zdjęcie"));
        model = new TargetViewModel(ArchiveFixture.plan(List.of(photo), Map.of()),
                new CardFolder(fixture.card, 1, 7, Optional.empty()), fixture.store, new ImmediateTasks(), settings,
                LocalDate.of(2026, 12, 16), () -> { }, checked::add);
        model.recheck();
    }

    @Test
    void suggestsFolderNamedAfterCurrentMonth() {
        assertThat(model.folderNameProperty().get()).isEqualTo("Grudzień2026");
        assertThat(TargetViewModel.defaultFolderName(LocalDate.of(2027, 1, 3))).isEqualTo("Styczeń2027");
    }

    @Test
    void emptyPathAsksForFolder() {
        assertThat(model.canContinueProperty().get()).isFalse();
        assertThat(model.statusLevelProperty().get()).isEqualTo(StatusLevel.INFO);
    }

    @Test
    void goodFolderAllowsCheckingConflictsAndIsRemembered() {
        model.pathProperty().set(fixture.archive.toString());
        model.createFolderProperty().set(true);

        assertThat(model.canContinueProperty().get()).isTrue();
        assertThat(model.statusLevelProperty().get()).isEqualTo(StatusLevel.OK);
        assertThat(model.targetProperty().get()).isEqualTo(fixture.archive + "/Grudzień2026");
        assertThat(model.subfolderRows()).extracting(row -> row[1]).containsOnly("zostanie utworzony");

        model.continueToConflicts();

        assertThat(checked).singleElement().satisfies(selection -> {
            assertThat(selection.display()).isEqualTo(fixture.archive + "/Grudzień2026");
            assertThat(selection.report().conflicts()).isEmpty();
        });
        assertThat(settings.targetPath(TargetKind.LOCAL)).isEqualTo(fixture.archive.toString());
        assertThat(Files.exists(fixture.archive.resolve("Grudzień2026"))).isFalse();
    }

    @Test
    void missingFolderBlocksContinuing() {
        model.pathProperty().set(root.resolve("brak").toString());

        assertThat(model.canContinueProperty().get()).isFalse();
        assertThat(model.statusLevelProperty().get()).isEqualTo(StatusLevel.ERROR);
        assertThat(model.statusProperty().get()).isEqualTo("Taki folder nie istnieje.");
        model.continueToConflicts();
        assertThat(checked).isEmpty();
    }

    @Test
    void browsingStartsAtNetworkPathAndReturnsSmbAddress() throws Exception {
        Path share = Files.createDirectories(root.resolve("gvfs/smb-share:server=nas,share=zdjecia/2026"));
        model.kindProperty().set(TargetKind.NETWORK);
        model.pathProperty().set("smb://nas/zdjecia/2026/jeszcze-nie-ma");

        assertThat(model.browseStart()).contains(share);

        model.choose(share.resolve("Grudzień"));
        assertThat(model.pathProperty().get()).isEqualTo("smb://nas/zdjecia/2026/Grudzień");

        model.pathProperty().set("smb://nas/niezamontowany");
        assertThat(model.browseStart()).isEmpty();
    }

    @Test
    void unmountedShareIsReportedAndCheckedAgainLater() throws Exception {
        model.kindProperty().set(TargetKind.NETWORK);
        model.pathProperty().set("smb://nas/zdjecia");

        assertThat(model.networkUnreachableProperty().get()).isTrue();
        assertThat(model.canContinueProperty().get()).isFalse();

        // Użytkownik loguje się do udziału w menedżerze plików i wraca do programu.
        Files.createDirectories(root.resolve("gvfs/smb-share:server=nas,share=zdjecia"));
        model.recheckNetwork();

        assertThat(model.networkUnreachableProperty().get()).isFalse();
        assertThat(model.canContinueProperty().get()).isTrue();
    }

    @Test
    void localProblemsAreNotReportedAsNetworkAccess() {
        model.pathProperty().set(root.resolve("brak").toString());

        assertThat(model.networkUnreachableProperty().get()).isFalse();
    }

    @Test
    void eachKindRemembersItsOwnPath() {
        settings.setTargetPath(TargetKind.NETWORK, "smb://nas/zdjecia");

        model.kindProperty().set(TargetKind.NETWORK);

        assertThat(model.pathProperty().get()).isEqualTo("smb://nas/zdjecia");
        assertThat(settings.targetKind()).isEqualTo(TargetKind.NETWORK);
        assertThat(model.statusProperty().get()).contains("nie jest zamontowany");
    }

    @Test
    void draftRestoresEnteredValuesWithoutSavingPath() {
        model.pathProperty().set(fixture.archive.toString());
        model.createFolderProperty().set(true);
        model.folderNameProperty().set("Wyjazd");
        TargetDraft draft = model.draft();

        var again = new TargetViewModel(ArchiveFixture.plan(List.of(), Map.of()),
                new CardFolder(fixture.card, 1, 7, Optional.empty()), fixture.store, new ImmediateTasks(), settings,
                LocalDate.of(2026, 12, 16), () -> { }, checked::add);
        again.restore(draft);
        again.recheck();

        assertThat(again.pathProperty().get()).isEqualTo(fixture.archive.toString());
        assertThat(again.createFolderProperty().get()).isTrue();
        assertThat(again.folderNameProperty().get()).isEqualTo("Wyjazd");
        assertThat(again.targetProperty().get()).endsWith("Wyjazd");
        assertThat(settings.targetPath(TargetKind.LOCAL)).isEmpty();
    }
}
