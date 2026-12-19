package pl.bearl.photo.ui.start;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import pl.bearl.photo.app.port.PlanStore;
import pl.bearl.photo.app.resume.SavedRun;
import pl.bearl.photo.ui.ImmediateTasks;
import pl.bearl.photo.ui.MemorySettings;

class StartViewModelTest {

    private static final SavedRun RUN = new SavedRun(Path.of("/media/bearl/EOS_DIGITAL/DCIM/100EOSR5"), "/srv/a",
            false, List.of(), Set.of(), Set.of(), Instant.parse("2026-12-16T18:00:00Z"));

    private final MemorySettings settings = new MemorySettings();
    private final List<SavedRun> loaded = new ArrayList<>();
    private int newImports;

    @Test
    void loadsPlanAndRemembersFolder() {
        var model = model(file -> RUN);
        model.load(Path.of("/home/bearl/plany/plan.bearlplan"));

        assertThat(loaded).containsExactly(RUN);
        assertThat(settings.planFolder).isEqualTo("/home/bearl/plany");
        assertThat(model.errorProperty().get()).isEmpty();
    }

    @Test
    void showsLoadError() {
        var model = model(file -> {
            throw new IOException("To nie jest plik planu Bearl Photo");
        });
        model.load(Path.of("/home/bearl/zdjecie.jpg"));

        assertThat(loaded).isEmpty();
        assertThat(model.errorProperty().get())
                .isEqualTo("Nie udało się wczytać planu zdjecie.jpg: To nie jest plik planu Bearl Photo");
        model.newImport();
        assertThat(newImports).isEqualTo(1);
    }

    private StartViewModel model(Loader loader) {
        PlanStore store = new PlanStore() {
            @Override
            public void save(SavedRun run, Path file) {
                throw new UnsupportedOperationException();
            }

            @Override
            public SavedRun load(Path file) throws IOException {
                return loader.load(file);
            }

            @Override
            public List<Path> findIn(Path folder) {
                return List.of();
            }
        };
        return new StartViewModel(store, settings, new ImmediateTasks(), () -> newImports++,
                (file, run) -> loaded.add(run));
    }

    private interface Loader {
        SavedRun load(Path file) throws IOException;
    }
}
