package pl.bearl.photo.ui.execution;

import javafx.beans.binding.BooleanExpression;
import javafx.beans.value.ObservableStringValue;
import javafx.collections.ListChangeListener;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import pl.bearl.photo.app.UserText;
import pl.bearl.photo.ui.Messages;
import pl.bearl.photo.ui.components.AppShell;
import pl.bearl.photo.ui.components.Controls;
import pl.bearl.photo.ui.resume.PlanFiles;

/**
 * Widok ekranu E7 według makiety: dwie sekcje z paskami postępu (kopiowanie
 * i weryfikacja, usuwanie z karty), lista błędów i okno potwierdzenia przerwania.
 */
public final class ExecutionView {

    private final ExecutionViewModel model;

    public ExecutionView(ExecutionViewModel model) {
        this.model = model;
    }

    public Parent build() {
        var subtitle = Controls.label(Messages.get(model.keepCard() ? "execution.subtitleKeepCard" : "execution.subtitle", model.target()), "muted", "small");
        subtitle.setWrapText(true);
        var title = new VBox(6, Controls.label(Messages.get("execution.title"), "plan-title"), subtitle);

        var bar = new ProgressBar();
        bar.progressProperty().bind(model.copyFractionProperty());
        var copy = section(Messages.get("execution.copy.title"), model.copyBadgeProperty(), bar,
                model.copyLeftProperty(), model.copyRightProperty());
        var deleteBar = new ProgressBar(0);
        deleteBar.progressProperty().bind(model.deleteFractionProperty());
        var delete = section(Messages.get("execution.delete.title"), model.deleteBadgeProperty(), deleteBar,
                model.deleteLeftProperty(), model.deleteRightProperty());
        model.stateProperty().addListener((obs, oldState, state) -> showState(copy, delete));
        model.deletePhaseProperty().addListener((obs, oldPhase, phase) -> showState(copy, delete));
        showState(copy, delete);

        var content = new VBox(18, title, copy, delete);
        if (!model.skippedInfo().isEmpty()) {
            var skipped = Controls.label(model.skippedInfo(), "muted", "small");
            skipped.setWrapText(true);
            content.getChildren().add(skipped);
        }
        content.getChildren().add(failureList());

        var stop = new Button(Messages.get("execution.stop"));
        stop.getStyleClass().add("danger");
        stop.setOnAction(event -> model.requestStop());
        stop.setFocusTraversable(false);
        stop.disableProperty().bind(model.stoppingProperty());
        var close = new Button(Messages.get("execution.close"));
        close.setOnAction(event -> model.close());
        close.setFocusTraversable(false);
        var info = Controls.label("", "footer-summary");
        info.textProperty().bind(model.statusProperty());
        info.setMaxWidth(Double.MAX_VALUE);
        info.setAlignment(Pos.CENTER_RIGHT);
        HBox.setHgrow(info, Priority.ALWAYS);
        var report = Controls.primaryButton(Messages.get("execution.report"));
        report.setOnAction(event -> model.showReport());
        report.setFocusTraversable(false);
        var running = model.busyProperty();
        bindShown(stop, running);
        bindShown(close, running.not());
        bindShown(report, running.not());

        var screen = AppShell.workScreen(Messages.get("execution.step"), model.folder().path().toString(), null,
                content, stop, close, info, report);
        return new StackPane(screen, stopDialog(), deleteDialog());
    }

    private void showState(Node copy, Node delete) {
        copy.getStyleClass().removeAll("active", "done", "failed");
        delete.getStyleClass().removeAll("active", "done", "failed");
        copy.getStyleClass().add(switch (model.stateProperty().get()) {
            case RUNNING -> "active";
            case DONE -> "done";
            case FAILED, CANCELLED -> "failed";
        });
        String deleteStyle = switch (model.deletePhaseProperty().get()) {
            case ASKING, RUNNING -> "active";
            case DONE -> "done";
            case FAILED, CANCELLED -> "failed";
            case WAITING, ABORTED, HELD, DISABLED -> null;
        };
        if (deleteStyle != null) {
            delete.getStyleClass().add(deleteStyle);
        }
    }

    private static VBox section(String title, ObservableStringValue badge, ProgressBar bar,
                                ObservableStringValue left, ObservableStringValue right) {
        var badgeLabel = Controls.label("", "badge");
        badgeLabel.textProperty().bind(badge);
        var header = new HBox(Controls.label(title, "semibold", "section-title"), Controls.spacer(), badgeLabel);
        header.setAlignment(Pos.CENTER_LEFT);
        bar.setMaxWidth(Double.MAX_VALUE);
        bar.getStyleClass().add("execution-bar");
        var leftLabel = Controls.label("", "muted", "small");
        leftLabel.textProperty().bind(left);
        leftLabel.setWrapText(true);
        leftLabel.setMaxWidth(Double.MAX_VALUE);
        var rightLabel = Controls.label("", "muted", "small");
        rightLabel.textProperty().bind(right);
        rightLabel.setMinWidth(Region.USE_PREF_SIZE);
        HBox.setHgrow(leftLabel, Priority.ALWAYS);
        var footer = new HBox(16, leftLabel, rightLabel);
        var section = new VBox(12, header, bar, footer);
        section.getStyleClass().add("execution-section");
        return section;
    }

    private Node failureList() {
        var rows = new VBox(6);
        var panel = new VBox(10, Controls.label(Messages.get("execution.failures"), "semibold", "warning-title"),
                new ScrollPane(rows));
        panel.getStyleClass().add("danger-frame");
        VBox.setVgrow(panel, Priority.ALWAYS);
        Runnable update = () -> {
            rows.getChildren().setAll(model.failures().stream().map(ExecutionView::failureRow).toList());
            panel.setVisible(!model.failures().isEmpty());
            panel.setManaged(!model.failures().isEmpty());
        };
        model.failures().addListener((ListChangeListener<ExecutionViewModel.Failure>) change -> update.run());
        update.run();
        return panel;
    }

    private static Node failureRow(ExecutionViewModel.Failure failure) {
        var label = new Label(Messages.get("execution.failure", failure.file(), Messages.text(failure.error())));
        label.getStyleClass().add("warning-line");
        label.setWrapText(true);
        return label;
    }

    private Node stopDialog() {
        var text = Controls.label(Messages.get("execution.stopDialog.text"), "small");
        text.setWrapText(true);
        var back = new Button(Messages.get("execution.stopDialog.back"));
        back.setOnAction(event -> model.cancelStop());
        var confirm = new Button(Messages.get("execution.stopDialog.confirm"));
        confirm.getStyleClass().add("danger");
        confirm.setOnAction(event -> model.confirmStop());
        var save = new Button(Messages.get("execution.stopDialog.save"));
        save.getStyleClass().add("danger");
        save.setOnAction(event -> PlanFiles.chooseSave(save, model.planFolder(), model.planFileName())
                .ifPresent(model::confirmStopAndSave));
        var buttons = new HBox(10, Controls.spacer(), back, confirm, save);
        var dialog = new VBox(16, Controls.label(Messages.get("execution.stopDialog.title"), "semibold", "dialog-title"),
                text, buttons);
        dialog.getStyleClass().add("dialog");
        dialog.setMaxSize(640, Region.USE_PREF_SIZE);
        dialog.setPrefWidth(640);
        var overlay = new StackPane(dialog);
        overlay.getStyleClass().add("dialog-overlay");
        overlay.visibleProperty().bind(model.stopDialogProperty());
        return overlay;
    }

    /** Ostatnie pytanie przed kasowaniem z karty, po potwierdzeniu kompletu plików w archiwum. */
    private Node deleteDialog() {
        var text = Controls.label(model.deleteDialogText(), "small");
        text.setWrapText(true);
        var abort = new Button(Messages.get("execution.deleteDialog.abort"));
        abort.setOnAction(event -> model.abortDelete());
        abort.setCancelButton(true);
        var confirm = new Button(Messages.get("execution.deleteDialog.confirm"));
        confirm.getStyleClass().add("danger");
        confirm.setOnAction(event -> model.confirmDelete());
        var buttons = new HBox(10, Controls.spacer(), abort, confirm);
        var dialog = new VBox(16,
                Controls.label(Messages.get("execution.deleteDialog.title"), "semibold", "dialog-title"),
                text, buttons);
        dialog.getStyleClass().add("dialog");
        dialog.setMaxSize(560, Region.USE_PREF_SIZE);
        dialog.setPrefWidth(560);
        var overlay = new StackPane(dialog);
        overlay.getStyleClass().add("dialog-overlay");
        overlay.visibleProperty().bind(model.deleteDialogProperty());
        return overlay;
    }

    private static void bindShown(Node node, BooleanExpression shown) {
        node.visibleProperty().bind(shown);
        node.managedProperty().bind(shown);
    }
}
