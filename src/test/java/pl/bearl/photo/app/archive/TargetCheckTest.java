package pl.bearl.photo.app.archive;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import pl.bearl.photo.app.archive.TargetCheck.Problem;
import pl.bearl.photo.app.archive.TargetCheck.Subfolder;

class TargetCheckTest {

    @TempDir
    Path root;

    private ArchiveFixture fixture;

    @BeforeEach
    void setUp() throws Exception {
        fixture = new ArchiveFixture(root);
    }

    @Test
    void newFolderIsNotCreatedYetAndAllSubfoldersWillBe() {
        var result = check(fixture.archive.toString(), Optional.of("Grudzień2026"), 1000);

        assertThat(result.problem()).isEqualTo(Problem.NONE);
        assertThat(result.target()).isEqualTo(fixture.archive.resolve("Grudzień2026"));
        assertThat(result.targetExists()).isFalse();
        assertThat(result.subfolders()).extracting(Subfolder::exists).containsExactly(false, false, false);
        assertThat(result.free()).isPresent();
        assertThat(Files.exists(result.target())).isFalse();
    }

    @Test
    void existingSubfoldersAreReported() throws Exception {
        Files.createDirectories(fixture.archive.resolve("RAW"));

        var result = check(fixture.archive.toString(), Optional.empty(), 1000);

        assertThat(result.subfolders()).extracting(Subfolder::name, Subfolder::exists)
                .containsExactly(tuple("minis", false),
                        tuple("RAW", true),
                        tuple("JPG", false));
    }

    @Test
    void reportsWrongPaths() throws Exception {
        Path file = Files.writeString(root.resolve("plik.txt"), "x");

        assertThat(check(" ", Optional.empty(), 0).problem()).isEqualTo(Problem.EMPTY);
        assertThat(check("względna/ścieżka", Optional.empty(), 0).problem()).isEqualTo(Problem.INVALID_PATH);
        assertThat(check(root.resolve("brak").toString(), Optional.empty(), 0).problem()).isEqualTo(Problem.BASE_MISSING);
        assertThat(check(file.toString(), Optional.empty(), 0).problem()).isEqualTo(Problem.NOT_DIRECTORY);
        assertThat(check(fixture.archive.toString(), Optional.of("a/b"), 0).problem()).isEqualTo(Problem.BAD_NAME);
        assertThat(check(fixture.archive.toString(), Optional.of(" "), 0).problem()).isEqualTo(Problem.BAD_NAME);
    }

    @Test
    void notEnoughSpaceBlocksTarget() {
        var result = check(fixture.archive.toString(), Optional.empty(), Long.MAX_VALUE);

        assertThat(result.problem()).isEqualTo(Problem.NO_SPACE);
        assertThat(result.usable()).isFalse();
    }

    @Test
    void smbAddressUsesShareMountedByFileManager() throws Exception {
        Path share = Files.createDirectories(root.resolve("gvfs/smb-share:server=nas,share=zdjecia"));
        Files.createDirectories(share.resolve("2026"));

        var mounted = check("smb://NAS/zdjecia/2026", Optional.empty(), 0);
        var missing = check("smb://nas/inne", Optional.empty(), 0);

        assertThat(mounted.target()).isEqualTo(share.resolve("2026"));
        assertThat(mounted.problem()).isNotIn(Problem.NOT_MOUNTED, Problem.INVALID_PATH, Problem.BASE_MISSING);
        assertThat(missing.problem()).isEqualTo(Problem.NOT_MOUNTED);
        assertThat(check("smb://nas", Optional.empty(), 0).problem()).isEqualTo(Problem.INVALID_PATH);
    }

    private TargetCheck.Result check(String base, Optional<String> newFolder, long needed) {
        return TargetCheck.check(fixture.store, base, newFolder, needed);
    }
}
