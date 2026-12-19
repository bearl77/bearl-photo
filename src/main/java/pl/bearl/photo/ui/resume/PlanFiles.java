package pl.bearl.photo.ui.resume;

import java.io.File;
import java.nio.file.Path;
import java.util.Optional;
import javafx.scene.Node;
import javafx.stage.FileChooser;
import pl.bearl.photo.app.port.PlanStore;
import pl.bearl.photo.ui.Messages;

/** Okna wyboru pliku planu (zapis i odczyt), z filtrem {@code *.bearlplan}. */
public final class PlanFiles {

    private PlanFiles() {
    }

    public static Optional<Path> chooseSave(Node owner, Path folder, String fileName) {
        var chooser = chooser(Messages.get("plan.file.saveTitle"), folder);
        chooser.setInitialFileName(fileName);
        return Optional.ofNullable(chooser.showSaveDialog(owner.getScene().getWindow())).map(File::toPath);
    }

    public static Optional<Path> chooseOpen(Node owner, Path folder) {
        var chooser = chooser(Messages.get("plan.file.openTitle"), folder);
        return Optional.ofNullable(chooser.showOpenDialog(owner.getScene().getWindow())).map(File::toPath);
    }

    private static FileChooser chooser(String title, Path folder) {
        var chooser = new FileChooser();
        chooser.setTitle(title);
        chooser.setInitialDirectory(folder.toFile());
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(Messages.get("plan.file.filter"),
                "*" + PlanStore.EXTENSION));
        return chooser;
    }
}
