package pl.bearl.photo.ui.resume;

import java.io.File;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.BooleanBinding;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.StringProperty;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.DirectoryChooser;
import pl.bearl.photo.ui.Messages;
import pl.bearl.photo.ui.components.AppShell;
import pl.bearl.photo.ui.components.Controls;
import pl.bearl.photo.ui.resume.ResumeViewModel.Availability;

/** Widok ekranu E9 według makiety: plik planu, postęp, parametry uruchomienia i problemy. */
public final class ResumeView {

    private final ResumeViewModel model;

    public ResumeView(ResumeViewModel model) {
        this.model = model;
    }

    public Parent build() {
        var subtitle = Controls.label(Messages.get("resume.subtitle"), "muted");
        subtitle.setWrapText(true);
        var title = new VBox(6, Controls.label(Messages.get("resume.title"), "plan-title"), subtitle);
        var content = new VBox(18, title, fileSection(), progressSection(), paramsSection());
        var scroll = new ScrollPane(content);
        scroll.setFitToWidth(true);
        scroll.getStyleClass().add("report-scroll");

        var back = new Button(Messages.get("resume.back"));
        back.setOnAction(event -> model.back());
        back.setFocusTraversable(false);
        var status = Controls.label("", "footer-summary");
        status.textProperty().bind(Bindings.when(model.workingProperty())
                .then(Messages.get("resume.working")).otherwise(""));
        status.setMaxWidth(Double.MAX_VALUE);
        status.setAlignment(Pos.CENTER_RIGHT);
        HBox.setHgrow(status, Priority.ALWAYS);
        var next = Controls.primaryButton(Messages.get("resume.continue"));
        next.disableProperty().bind(model.canContinueProperty().not());
        next.setOnAction(event -> model.continueRun());
        return AppShell.workScreen(Messages.get("resume.step"), "", null, scroll, back, status, next);
    }

    private Node fileSection() {
        var file = new Label(model.planFileText());
        file.getStyleClass().add("semibold");
        file.setWrapText(true);
        var text = new VBox(4, Controls.label(Messages.get("resume.file"), "muted", "small"), file);
        HBox.setHgrow(text, Priority.ALWAYS);
        var other = new Button(Messages.get("resume.otherFile"));
        other.setFocusTraversable(false);
        other.setOnAction(event -> PlanFiles.chooseOpen(other, Path.of(model.planFileText()).getParent())
                .ifPresent(model::otherFile));
        other.setMinWidth(Region.USE_PREF_SIZE);
        var row = new HBox(16, text, other);
        row.setAlignment(Pos.CENTER_LEFT);
        row.getStyleClass().add("panel");
        return row;
    }

    private Node progressSection() {
        var header = new HBox(Controls.label(Messages.get("resume.progressTitle"), "semibold"), Controls.spacer(),
                Controls.label(model.progressText(), "muted"));
        var bar = new ProgressBar(model.progressFraction());
        bar.setMaxWidth(Double.MAX_VALUE);
        bar.getStyleClass().add("execution-bar");
        var details = new HBox(24);
        model.progressDetails().forEach(detail -> details.getChildren().add(Controls.label(detail, "muted", "small")));
        var box = new VBox(10, header, bar, details);
        if (!model.skippedText().isEmpty()) {
            var skipped = Controls.label(model.skippedText(), "muted", "small");
            skipped.setWrapText(true);
            box.getChildren().add(skipped);
        }
        box.getStyleClass().add("panel");
        return box;
    }

    private Node paramsSection() {
        var grid = new GridPane();
        grid.setHgap(16);
        grid.setVgap(14);
        var labels = new ColumnConstraints(220);
        var fields = new ColumnConstraints();
        fields.setHgrow(Priority.ALWAYS);
        grid.getColumnConstraints().addAll(labels, fields, new ColumnConstraints(), new ColumnConstraints(130));
        addParam(grid, 0, Messages.get("resume.param.folder"), model.folderProperty(), model.folderStateProperty(),
                model::folderBrowseStart, model::chooseFolder);
        addParam(grid, 1, Messages.get("resume.param.target"), model.targetProperty(), model.targetStateProperty(),
                model::targetBrowseStart, model::chooseTarget);

        var problem = notice(model.problemProperty().isEmpty(), "error");
        problem.textProperty().bind(model.problemProperty());
        var warning = notice(model.warningProperty().isEmpty(), "warning");
        warning.textProperty().bind(model.warningProperty());
        var panel = Controls.panel(Messages.get("resume.params"), grid, problem, warning);
        panel.setSpacing(16);
        return panel;
    }

    private static Label notice(BooleanBinding empty, String level) {
        var label = Controls.label("", "notice", level);
        label.setWrapText(true);
        label.setMaxWidth(Double.MAX_VALUE);
        label.visibleProperty().bind(empty.not());
        label.managedProperty().bind(empty.not());
        return label;
    }

    private static void addParam(GridPane grid, int row, String label, StringProperty value,
                                 ReadOnlyObjectProperty<Availability> state, Supplier<Optional<Path>> browseStart,
                                 Consumer<Path> choose) {
        var field = new TextField();
        field.textProperty().bindBidirectional(value);
        field.setMaxWidth(Double.MAX_VALUE);
        var browse = new Button(Messages.get("resume.browse"));
        browse.setFocusTraversable(false);
        browse.setOnAction(event -> {
            var chooser = new DirectoryChooser();
            chooser.setTitle(label);
            browseStart.get().ifPresent(start -> chooser.setInitialDirectory(start.toFile()));
            File chosen = chooser.showDialog(browse.getScene().getWindow());
            if (chosen != null) {
                choose.accept(chosen.toPath());
            }
        });
        var status = Controls.label("", "resume-state");
        Runnable update = () -> {
            status.setText(Messages.get("resume.state." + state.get().name()));
            status.getStyleClass().removeAll("available", "missing", "empty");
            if (state.get() != Availability.CHECKING) {
                status.getStyleClass().add(state.get().name().toLowerCase(Locale.ROOT));
            }
        };
        state.addListener((obs, oldState, newState) -> update.run());
        update.run();
        grid.add(Controls.label(label, "form-label"), 0, row);
        grid.add(field, 1, row);
        grid.add(browse, 2, row);
        grid.add(status, 3, row);
    }
}
