package pl.bearl.photo.infra;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import pl.bearl.photo.app.archive.ArchiveFixture;
import pl.bearl.photo.app.resume.ResumeFixture;
import pl.bearl.photo.app.resume.SavedRun;
import pl.bearl.photo.domain.Photo;

class JsonPlanStoreTest {

    @TempDir
    Path root;

    private ResumeFixture plan;
    private ArchiveFixture archive;
    private final JsonPlanStore store = new JsonPlanStore();

    @BeforeEach
    void setUp() throws Exception {
        archive = new ArchiveFixture(root);
        plan = new ResumeFixture(archive);
    }

    @Test
    void savedPlanReadsBackEqual() throws IOException {
        SavedRun run = plan.run("smb://nas/zdjęcia/Grudzień2026", new HashSet<>(plan.copyItemsOf(plan.kept)),
                Set.of(plan.jpgOnly));
        Path file = root.resolve("plan.bearlplan");

        store.save(run, file);
        SavedRun loaded = store.load(file);

        assertThat(loaded).isEqualTo(run);
        assertThat(Files.readString(file)).contains("\"format\" : \"bearlphoto-plan\"", "\"action\" : \"thumbnail\"",
                "Grudzień2026");
        try (var files = Files.list(root)) {
            assertThat(files).noneMatch(path -> path.getFileName().toString().endsWith(".tmp"));
        }
    }

    @Test
    void findsPlanFilesDirectlyInFolder() throws IOException {
        Path folder = Files.createDirectories(root.resolve("100EOSR5"));
        Files.writeString(folder.resolve("b.bearlplan"), "{}");
        Files.writeString(folder.resolve("A.BEARLPLAN"), "{}");
        Files.writeString(folder.resolve(".c.bearlplan.tmp"), "{}");
        Files.writeString(folder.resolve(".ukryty.bearlplan"), "{}");
        Files.writeString(folder.resolve("IMG_0001.JPG"), "x");
        Files.createDirectories(folder.resolve("katalog.bearlplan"));
        Files.writeString(Files.createDirectories(folder.resolve("pod")).resolve("d.bearlplan"), "{}");

        assertThat(store.findIn(folder)).containsExactly(folder.resolve("A.BEARLPLAN"), folder.resolve("b.bearlplan"));
        assertThat(store.findIn(Files.createDirectories(root.resolve("pusty")))).isEmpty();
    }

    @Test
    void ignoredPhotosAreSavedWithPlan() throws Exception {
        Photo ignored = Photo.withRaw(archive.cardFile("IMG_0009.JPG", "jpg 9"), archive.cardFile("IMG_0009.CR3", "raw 9"));
        SavedRun base = plan.run("", Set.of(), Set.of());
        SavedRun run = new SavedRun(base.folder(), "", false, base.items(), Set.of(), Set.of(), base.saved(),
                List.of(ignored));
        Path file = root.resolve("plan.bearlplan");

        store.save(run, file);
        SavedRun loaded = store.load(file);

        assertThat(loaded).isEqualTo(run);
        assertThat(loaded.ignored()).containsExactly(ignored);
        assertThat(loaded.photos()).doesNotContain(ignored);
        assertThat(loaded.withFolder(root.resolve("inna")).ignored()).singleElement()
                .satisfies(photo -> assertThat(photo.jpg().path()).isEqualTo(root.resolve("inna/IMG_0009.JPG")));
    }

    @Test
    void rejectsOtherFiles() throws IOException {
        Path notJson = Files.writeString(root.resolve("zdjecie.bearlplan"), "to nie jest JSON");
        Path otherJson = Files.writeString(root.resolve("inny.bearlplan"), "{\"format\": \"inny\"}");

        assertThatThrownBy(() -> store.load(notJson)).isInstanceOf(IOException.class)
                .hasMessageContaining("problem.plan.badJson");
        assertThatThrownBy(() -> store.load(otherJson)).isInstanceOf(IOException.class)
                .hasMessageContaining("problem.plan.notPlan");
    }

    @Test
    void refusesFileNamesOutsideCardFolder() throws IOException {
        SavedRun run = plan.run("/srv", Set.of(), Set.of());
        Path file = root.resolve("plan.bearlplan");
        store.save(run, file);
        Files.writeString(file, Files.readString(file).replace("\"IMG_0003.JPG\"", "\"../IMG_0003.JPG\""));

        assertThatThrownBy(() -> store.load(file)).isInstanceOf(IOException.class)
                .hasMessageContaining("problem.plan.badFileName[../IMG_0003.JPG]");
    }
}
