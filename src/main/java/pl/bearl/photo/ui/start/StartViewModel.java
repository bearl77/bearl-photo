package pl.bearl.photo.ui.start;

import java.nio.file.Path;
import java.util.Objects;
import java.util.function.BiConsumer;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.SimpleBooleanProperty;
import pl.bearl.photo.app.UserText;
import pl.bearl.photo.app.port.BackgroundTasks;
import pl.bearl.photo.app.port.PlanStore;
import pl.bearl.photo.app.port.Settings;
import pl.bearl.photo.app.resume.SavedRun;
import pl.bearl.photo.ui.LocalizedText;
import pl.bearl.photo.ui.Messages;
import pl.bearl.photo.ui.resume.PlanSaver;

/** Stan i akcje ekranu E1 (start): nowe zgrywanie albo wczytanie zapisanego planu. */
public final class StartViewModel {

    private final PlanStore store;
    private final Settings settings;
    private final BackgroundTasks tasks;
    private final Runnable onNewImport;
    private final BiConsumer<Path, SavedRun> onLoaded;

    private final BooleanProperty loading = new SimpleBooleanProperty(false);
    private final LocalizedText error = new LocalizedText();

    public StartViewModel(PlanStore store, Settings settings, BackgroundTasks tasks, Runnable onNewImport,
                          BiConsumer<Path, SavedRun> onLoaded) {
        this.store = Objects.requireNonNull(store);
        this.settings = Objects.requireNonNull(settings);
        this.tasks = Objects.requireNonNull(tasks);
        this.onNewImport = Objects.requireNonNull(onNewImport);
        this.onLoaded = Objects.requireNonNull(onLoaded);
    }

    public void newImport() {
        if (!loading.get()) {
            onNewImport.run();
        }
    }

    /** Folder, od którego zaczyna okno wyboru pliku planu. */
    public Path planFolder() {
        return PlanSaver.initialFolder(settings);
    }

    /** Wczytuje plik planu w tle; po sukcesie przechodzi do E9. */
    public void load(Path file) {
        if (loading.get()) {
            return;
        }
        loading.set(true);
        error.set("");
        tasks.run(() -> store.load(file), run -> {
            loading.set(false);
            if (file.getParent() != null) {
                settings.setPlanFolder(file.getParent().toString());
            }
            onLoaded.accept(file, run);
        }, failure -> {
            loading.set(false);
            error.setLocalized(() -> Messages.get("start.loadFailed", file.getFileName().toString(), Messages.text(UserText.from(failure))));
        });
    }

    public ReadOnlyBooleanProperty loadingProperty() {
        return loading;
    }

    public ReadOnlyStringProperty errorProperty() {
        return error;
    }
}
