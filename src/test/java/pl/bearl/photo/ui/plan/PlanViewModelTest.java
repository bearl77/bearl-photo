package pl.bearl.photo.ui.plan;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import pl.bearl.photo.app.port.PlanStore;
import pl.bearl.photo.app.resume.SavedRun;
import pl.bearl.photo.domain.CardFolder;
import pl.bearl.photo.domain.Mark;
import pl.bearl.photo.domain.Marks;
import pl.bearl.photo.domain.Photo;
import pl.bearl.photo.domain.PhotoFile;
import pl.bearl.photo.domain.plan.Plan;
import pl.bearl.photo.domain.plan.PlanGroup.Section;
import pl.bearl.photo.ui.ImmediateTasks;
import pl.bearl.photo.ui.MemorySettings;
import pl.bearl.photo.ui.resume.PlanSaver;

class PlanViewModelTest {

    private static final Path FOLDER = Path.of("/karta/DCIM/100EOSR5");
    private static final Photo PAIR = Photo.withRaw(file("IMG_0001.JPG"), file("IMG_0001.CR3"));
    private static final Photo JPG_ONLY = Photo.jpgOnly(file("IMG_0002.JPG"));

    @Test
    void copyTabShowsGroupsWithItems() {
        var model = model(Map.of(PAIR, Mark.KEEP_RAW));

        assertThat(model.rows()).extracting(PlanViewModelTest::describe).containsExactly(
                "RAW: 1 plik · 1,0 MB",
                "IMG_0001.CR3 kopiuj do RAW",
                "JPG: 1 plik · 1,0 MB",
                "IMG_0002.JPG kopiuj do JPG",
                "minis: 2 pliki · 600,0 KB",
                "IMG_0001.JPG miniaturka 1620 px do minis (szacunkowo)",
                "IMG_0002.JPG miniaturka 1620 px do minis (szacunkowo)");
        assertThat(model.copyTabProperty().get()).isEqualTo("Kopiowanie do archiwum (4)");
        assertThat(model.deleteTabProperty().get()).isEqualTo("Usunięcia z karty (3)");
    }

    @Test
    void deleteTabExplainsEveryDeletion() {
        var model = model(Map.of(PAIR, Mark.KEEP_RAW));

        model.sectionProperty().set(Section.DELETE);

        assertThat(model.rows()).extracting(PlanViewModelTest::describe).containsExactly(
                "Zdjęcia oznaczone do usunięcia: 0 plików · 0 B",
                "Niezachowane wersje: 1 plik · 1,0 MB",
                "IMG_0001.JPG zachowany RAW, JPG niepotrzebny",
                "Pliki po archiwizacji: 2 pliki · 2,0 MB",
                "IMG_0001.CR3 po skopiowaniu i weryfikacji sumą kontrolną",
                "IMG_0002.JPG po skopiowaniu i weryfikacji sumą kontrolną");
    }

    @Test
    void excludingItemUpdatesRowCountersAndInfo() {
        var model = model(Map.of());
        var copy = (PlanRow.Entry) model.rows().get(3); // IMG_0001.JPG w grupie JPG

        model.toggle(copy.item());

        assertThat(((PlanRow.Entry) model.rows().get(3)).included()).isFalse();
        assertThat(model.summaryProperty().get().asJpg()).isEqualTo(1);
        assertThat(model.deleteTabProperty().get()).isEqualTo("Usunięcia z karty (2)");
        assertThat(model.excludedInfoProperty().get()).isEqualTo("Wyłączone z planu pozycje: 1");

        model.toggle(copy.item());
        assertThat(model.excludedInfoProperty().get()).isEqualTo("Plan bez zmian.");
    }

    @Test
    void planCanBeAcceptedOnlyWithSomethingToDo() {
        var marks = new Marks();
        Plan plan = Plan.build(List.of(JPG_ONLY), marks);
        int[] accepted = {0};
        var model = new PlanViewModel(plan, new CardFolder(FOLDER, 1, 0, Optional.empty()), () -> { },
                keepCard -> accepted[0] += keepCard ? 10 : 1, saver());

        model.accept();
        assertThat(accepted[0]).isEqualTo(1);
        model.keepCardProperty().set(true);
        model.accept();
        assertThat(accepted[0]).isEqualTo(11);

        plan.includedItems().forEach(model::toggle);
        assertThat(model.canAcceptProperty().get()).isFalse();
        model.accept();
        assertThat(accepted[0]).isEqualTo(11);
    }

    @Test
    void planCanBeSavedBeforeChoosingTarget() {
        var model = model(Map.of(PAIR, Mark.KEEP_RAW));
        model.keepCardProperty().set(true);
        Path file = Path.of("/plany/plan.bearlplan");

        model.savePlan(file);

        SavedRun run = SAVED.get(file);
        assertThat(run.folder()).isEqualTo(FOLDER);
        assertThat(run.target()).isEmpty();
        assertThat(run.keepCard()).isTrue();
        assertThat(run.done()).isEmpty();
        assertThat(run.items()).hasSize(7);
        assertThat(model.saveNoteProperty().get()).isEqualTo("Plan zapisany: " + file);
        assertThat(model.planFileName()).startsWith("plan-100EOSR5-").endsWith(".bearlplan");

        model.keepCardProperty().set(false);
        assertThat(model.saveNoteProperty().get()).isEmpty();
    }

    private static final Map<Path, SavedRun> SAVED = new HashMap<>();

    private static PlanSaver saver() {
        PlanStore store = new PlanStore() {
            @Override
            public void save(SavedRun run, Path file) {
                SAVED.put(file, run);
            }

            @Override
            public SavedRun load(Path file) {
                return SAVED.get(file);
            }

            @Override
            public List<Path> findIn(Path folder) {
                return List.of();
            }
        };
        return new PlanSaver(store, new MemorySettings(), new ImmediateTasks());
    }

    private static PlanViewModel model(Map<Photo, Mark> marked) {
        var marks = new Marks();
        marks.set(marked);
        Plan plan = Plan.build(List.of(PAIR, JPG_ONLY), marks);
        return new PlanViewModel(plan, new CardFolder(FOLDER, 2, 0, Optional.empty()), () -> { }, keepCard -> { }, saver());
    }

    private static String describe(PlanRow row) {
        return switch (row) {
            case PlanRow.Header header -> header.title() + ": " + header.info();
            case PlanRow.Entry entry -> entry.item().fileName() + " " + entry.detail();
        };
    }

    private static PhotoFile file(String name) {
        return PhotoFile.of(FOLDER.resolve(name), 1_000_000, Instant.EPOCH).orElseThrow();
    }
}
