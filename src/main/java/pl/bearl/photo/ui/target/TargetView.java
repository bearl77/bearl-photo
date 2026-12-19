package pl.bearl.photo.ui.target;

import java.io.File;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.beans.binding.Bindings;
import javafx.beans.value.ChangeListener;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.DirectoryChooser;
import javafx.util.Duration;
import pl.bearl.photo.app.archive.TargetKind;
import pl.bearl.photo.ui.Messages;
import pl.bearl.photo.ui.components.AppShell;
import pl.bearl.photo.ui.components.Controls;
import pl.bearl.photo.ui.components.Icons;

/**
 * Widok ekranu E5 według makiety: po lewej formularz ścieżki (rodzaj lokalizacji,
 * ścieżka, nowy folder), po prawej sprawdzenie folderu (podfoldery, miejsce).
 */
public final class TargetView {

    private static final double ASIDE_WIDTH = 400;
    private static final Duration NETWORK_RECHECK = Duration.seconds(3);

    private final TargetViewModel model;

    public TargetView(TargetViewModel model) {
        this.model = model;
    }

    public Parent build() {
        var title = new VBox(6,
                Controls.label(Messages.get("target.title"), "plan-title"),
                Controls.label(Messages.get("target.subtitle"), "muted", "small"));
        var form = form();
        var aside = check();
        aside.setMinWidth(ASIDE_WIDTH);
        aside.setPrefWidth(ASIDE_WIDTH);
        aside.setMaxWidth(ASIDE_WIDTH);
        HBox.setHgrow(form, Priority.ALWAYS);
        var columns = new HBox(24, form, aside);
        VBox.setVgrow(columns, Priority.ALWAYS);
        var content = new VBox(20, title, columns);

        var back = new Button(Messages.get("target.back"));
        back.setOnAction(event -> model.back());
        var next = Controls.primaryButton(Messages.get("target.next"));
        next.textProperty().bind(Bindings.when(model.checkingProperty())
                .then(Messages.get("target.checking")).otherwise(Messages.get("target.next")));
        next.disableProperty().bind(model.canContinueProperty().not());
        next.setOnAction(event -> model.continueToConflicts());
        Parent screen = AppShell.workScreen(Messages.get("target.step"), model.folder().path().toString(), null,
                content, back, Controls.spacer(), next);
        recheckWhenWindowActivated(screen);
        return screen;
    }

    /**
     * Niedostępna ścieżka sieciowa jest sprawdzana ponownie po powrocie do okna i co
     * {@link #NETWORK_RECHECK} (menedżer plików montuje udział chwilę po zalogowaniu, często
     * już po powrocie do programu). Słuchacz okna i zegar działają tylko, gdy ekran jest na
     * scenie, żeby poprzednie ekrany nie reagowały.
     */
    private void recheckWhenWindowActivated(Parent screen) {
        ChangeListener<Boolean> onFocus = (obs, wasFocused, focused) -> {
            if (focused) {
                model.recheckNetwork();
            }
        };
        var timer = new Timeline(new KeyFrame(NETWORK_RECHECK, event -> model.recheckNetwork()));
        timer.setCycleCount(Animation.INDEFINITE);
        screen.sceneProperty().addListener((obs, oldScene, scene) -> {
            if (oldScene != null && oldScene.getWindow() != null) {
                oldScene.getWindow().focusedProperty().removeListener(onFocus);
            }
            timer.stop();
            if (scene != null && scene.getWindow() != null) {
                scene.getWindow().focusedProperty().addListener(onFocus);
                timer.play();
            }
        });
    }

    private VBox form() {
        var group = new ToggleGroup();
        var local = segment(Messages.get("target.kind.LOCAL"), TargetKind.LOCAL, group, "first");
        var network = segment(Messages.get("target.kind.NETWORK"), TargetKind.NETWORK, group, "last");
        group.selectToggle(model.kindProperty().get() == TargetKind.NETWORK ? network : local);
        group.selectedToggleProperty().addListener((obs, oldToggle, newToggle) -> {
            if (newToggle == null) {
                group.selectToggle(oldToggle);
            } else {
                model.kindProperty().set((TargetKind) newToggle.getUserData());
            }
        });
        var kindBox = new VBox(8, Controls.label(Messages.get("target.kind"), "form-label"), new HBox(local, network));

        var pathLabel = Controls.label("", "form-label");
        var hint = Controls.label("", "small");
        hint.setWrapText(true);
        Runnable kindTexts = () -> {
            String key = model.kindProperty().get().name();
            boolean unreachable = model.networkUnreachableProperty().get();
            pathLabel.setText(Messages.get("target.path." + key));
            hint.setText(unreachable ? Messages.get("target.networkUnreachable") : Messages.get("target.hint." + key));
            hint.getStyleClass().removeAll("muted", "field-error");
            hint.getStyleClass().add(unreachable ? "field-error" : "muted");
        };
        model.kindProperty().addListener((obs, oldKind, newKind) -> kindTexts.run());
        model.networkUnreachableProperty().addListener((obs, oldValue, newValue) -> kindTexts.run());
        kindTexts.run();
        var field = new TextField();
        field.textProperty().bindBidirectional(model.pathProperty());
        field.setPromptText(Messages.get("target.prompt"));
        HBox.setHgrow(field, Priority.ALWAYS);
        var browse = new Button(Messages.get("target.browse"));
        browse.setOnAction(event -> browse(field));
        var pathRow = new HBox(10, field, browse);
        var pathBox = new VBox(8, pathLabel, pathRow, hint);

        var create = new CheckBox(Messages.get("target.create"));
        create.selectedProperty().bindBidirectional(model.createFolderProperty());
        var nameField = new TextField();
        nameField.textProperty().bindBidirectional(model.folderNameProperty());
        nameField.setPrefWidth(320);
        nameField.setMaxWidth(320);
        var nameBox = new VBox(6, Controls.label(Messages.get("target.folderName"), "form-label"), nameField);
        nameBox.setPadding(new Insets(0, 0, 0, 30));
        nameBox.visibleProperty().bind(create.selectedProperty());
        nameBox.managedProperty().bind(create.selectedProperty());
        var newFolderBox = new VBox(10, create, nameBox);
        newFolderBox.getStyleClass().add("divided");

        var targetText = Controls.label("", "target-path");
        targetText.textProperty().bind(Bindings.when(model.targetProperty().isEmpty())
                .then("—").otherwise(model.targetProperty()));
        targetText.setWrapText(true);
        var targetBox = new VBox(4, Controls.label(Messages.get("target.target"), "muted", "small"), targetText);
        targetBox.getStyleClass().add("target-box");

        var form = new VBox(18, kindBox, pathBox, newFolderBox, Controls.spacer(), targetBox);
        form.getStyleClass().add("panel");
        return form;
    }

    private void browse(TextField field) {
        var chooser = new DirectoryChooser();
        chooser.setTitle(Messages.get("target.browseTitle"));
        model.browseStart().ifPresent(start -> chooser.setInitialDirectory(start.toFile()));
        File chosen = chooser.showDialog(field.getScene().getWindow());
        if (chosen != null) {
            model.choose(chosen.toPath());
        }
    }

    private VBox check() {
        var rows = new VBox(10);
        var needed = Controls.label(model.neededText(), "semibold");
        var free = Controls.label("—", "semibold");
        var space = new VBox(8, spaceRow(Messages.get("target.needed"), needed),
                spaceRow(Messages.get("target.free"), free));
        space.getStyleClass().add("divided");
        var status = Controls.label("", "notice");
        status.setWrapText(true);
        status.setMaxWidth(Double.MAX_VALUE);
        status.textProperty().bind(model.statusProperty());
        model.statusLevelProperty().addListener((obs, oldLevel, level) -> {
            status.getStyleClass().removeAll("info", "ok", "warning", "error");
            status.getStyleClass().add(level.name().toLowerCase());
        });
        status.getStyleClass().add("info");
        Runnable refresh = () -> {
            rows.getChildren().setAll(model.subfolderRows().stream().map(TargetView::subfolderRow).toList());
            free.setText(model.freeText());
        };
        model.resultProperty().addListener((obs, oldResult, newResult) -> refresh.run());
        refresh.run();
        var aside = Controls.panel(Messages.get("target.check"), rows, space, status);
        aside.setSpacing(16);
        return aside;
    }

    private static Node subfolderRow(String[] row) {
        var name = new Label(row[0], Icons.folder(18, "faint"));
        name.getStyleClass().add("medium");
        var box = new HBox(name, Controls.spacer(), Controls.label(row[1], "muted", "small"));
        box.setAlignment(Pos.CENTER_LEFT);
        box.getStyleClass().add("check-row");
        return box;
    }

    private static Node spaceRow(String label, Label value) {
        var box = new HBox(Controls.label(label, "muted"), Controls.spacer(), value);
        box.setAlignment(Pos.CENTER_LEFT);
        return box;
    }

    private static ToggleButton segment(String text, TargetKind kind, ToggleGroup group, String position) {
        var button = new ToggleButton(text);
        button.getStyleClass().addAll("segment", position);
        button.setUserData(kind);
        button.setToggleGroup(group);
        return button;
    }
}
