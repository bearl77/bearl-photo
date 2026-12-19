package pl.bearl.photo.ui.resume;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import pl.bearl.photo.app.port.PlanStore;
import pl.bearl.photo.app.resume.SavedRun;
import pl.bearl.photo.ui.ImmediateTasks;
import pl.bearl.photo.ui.MemorySettings;

class PlanSaverTest {

    @TempDir
    Path root;

    private final MemorySettings settings = new MemorySettings();
    private final PlanSaver saver = new PlanSaver(new PlanStore() {
        @Override
        public void save(SavedRun run, Path file) {
        }

        @Override
        public SavedRun load(Path file) {
            throw new UnsupportedOperationException();
        }

        @Override
        public List<Path> findIn(Path folder) {
            return List.of();
        }
    }, settings, new ImmediateTasks());

    @Test
    void saveDialogStartsInCardFolder() throws Exception {
        Path card = Files.createDirectories(root.resolve("EOS_DIGITAL/DCIM/100EOSR5"));
        settings.setPlanFolder(Files.createDirectories(root.resolve("plany")).toString());

        assertThat(saver.initialFolder(card)).isEqualTo(card);
    }

    @Test
    void removedCardFallsBackToLastPlanFolder() throws Exception {
        Path plans = Files.createDirectories(root.resolve("plany"));
        settings.setPlanFolder(plans.toString());

        assertThat(saver.initialFolder(root.resolve("nie-ma/DCIM/100EOSR5"))).isEqualTo(plans);
    }
}
