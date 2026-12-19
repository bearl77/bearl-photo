package pl.bearl.photo.ui.report;

import java.util.Locale;
import javafx.beans.binding.BooleanExpression;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import pl.bearl.photo.ui.Messages;
import pl.bearl.photo.ui.components.AppShell;
import pl.bearl.photo.ui.components.Controls;
import pl.bearl.photo.ui.components.Icons;
import pl.bearl.photo.ui.report.ReportViewModel.EjectState;
import pl.bearl.photo.ui.resume.PlanFiles;
import pl.bearl.photo.ui.report.ReportViewModel.Level;

/**
 * Widok ekranu E8 według makiety: ramka z wynikiem i stanem karty, cztery kafelki,
 * szczegóły, ewentualne błędy i przyciski „Otwórz folder archiwum” oraz „Nowe zgrywanie”.
 */
public final class ReportView {

    private static final int STATS = 4;

    private final ReportViewModel model;

    public ReportView(ReportViewModel model) {
        this.model = model;
    }

    public Parent build() {
        var content = new VBox(18, banner(), stats(), details());
        if (!model.problems().isEmpty()) {
            content.getChildren().add(problems());
        }
        var scroll = new ScrollPane(content);
        scroll.setFitToWidth(true);
        scroll.getStyleClass().add("report-scroll");

        var open = new Button(Messages.get("report.openArchive"));
        open.setOnAction(event -> model.openArchive());
        open.setFocusTraversable(false);
        var eject = new Button(Messages.get("report.eject"));
        eject.setOnAction(event -> model.ejectCard());
        eject.setFocusTraversable(false);
        var state = model.ejectStateProperty();
        bindShown(eject, state.isEqualTo(EjectState.CONNECTED).or(state.isEqualTo(EjectState.FAILED)));
        var save = new Button(Messages.get("report.savePlan"));
        save.setOnAction(event -> PlanFiles.chooseSave(save, model.planFolder(), model.planFileName())
                .ifPresent(model::savePlan));
        save.setFocusTraversable(false);
        save.setVisible(model.resumable());
        save.setManaged(model.resumable());
        var note = Controls.label("", "footer-summary");
        note.textProperty().bind(model.noteProperty());
        note.setMaxWidth(Double.MAX_VALUE);
        note.setAlignment(Pos.CENTER_RIGHT);
        HBox.setHgrow(note, Priority.ALWAYS);
        var ejecting = state.isEqualTo(EjectState.EJECTING);
        var quit = new Button(Messages.get("report.quit"));
        quit.setOnAction(event -> model.quit());
        quit.setFocusTraversable(false);
        quit.disableProperty().bind(ejecting);
        var newImport = Controls.primaryButton(Messages.get("report.newImport"));
        newImport.setOnAction(event -> model.newImport());
        newImport.disableProperty().bind(ejecting);

        for (Button button : new Button[] {open, eject, save, quit, newImport}) {
            button.setMinWidth(Region.USE_PREF_SIZE);
        }
        note.setMinWidth(0);
        note.setWrapText(true);
        return AppShell.workScreen(Messages.get("report.step"), model.report().source(), null, scroll,
                open, eject, save, note, quit, newImport);
    }

    private Node banner() {
        Level level = model.level();
        String style = level.name().toLowerCase(Locale.ROOT);
        Node icon = level == Level.OK ? Icons.checkCircle(40, "banner-icon") : Icons.alertCircle(40, "banner-icon");
        var title = Controls.label(model.title(), "banner-title");
        var subtitle = Controls.label(model.subtitle(), "banner-text");
        subtitle.setWrapText(true);
        var card = Controls.label("", "banner-text", "semibold");
        card.textProperty().bind(model.cardInfoProperty());
        card.setWrapText(true);
        var text = new VBox(4, title, subtitle, card);
        HBox.setHgrow(text, Priority.ALWAYS);
        var banner = new HBox(16, icon, text);
        banner.setAlignment(Pos.CENTER_LEFT);
        banner.getStyleClass().addAll("report-banner", style);
        return banner;
    }

    private Node stats() {
        var grid = new GridPane();
        grid.setHgap(12);
        for (int i = 0; i < STATS; i++) {
            var column = new ColumnConstraints();
            column.setPercentWidth(100.0 / STATS);
            grid.getColumnConstraints().add(column);
        }
        var stats = model.stats();
        for (int i = 0; i < stats.size(); i++) {
            var stat = stats.get(i);
            var value = stat.style().isEmpty() ? Controls.label(stat.value(), "stat-value")
                    : Controls.label(stat.value(), "stat-value", stat.style());
            var caption = Controls.label(stat.caption(), "muted", "caption");
            caption.setWrapText(true);
            var card = new VBox(4, Controls.label(stat.title(), "muted", "small"), value, caption);
            card.getStyleClass().add("stat-card");
            card.setMaxHeight(Double.MAX_VALUE);
            grid.add(card, i, 0);
        }
        return grid;
    }

    private Node details() {
        var grid = new GridPane();
        grid.setHgap(16);
        grid.setVgap(10);
        var labels = new ColumnConstraints(220);
        var values = new ColumnConstraints();
        values.setHgrow(Priority.ALWAYS);
        grid.getColumnConstraints().addAll(labels, values);
        int row = 0;
        for (String[] detail : model.details()) {
            var value = new Label(detail[1]);
            value.setWrapText(true);
            grid.add(Controls.label(detail[0], "muted"), 0, row);
            grid.add(value, 1, row++);
        }
        var panel = Controls.panel(Messages.get("report.detail.title"), grid);
        panel.setSpacing(12);
        return panel;
    }

    private Node problems() {
        var rows = new VBox(6);
        for (String problem : model.problems()) {
            var label = new Label(problem);
            label.getStyleClass().add("warning-line");
            label.setWrapText(true);
            rows.getChildren().add(label);
        }
        var panel = new VBox(10, Controls.label(Messages.get("report.problems"), "semibold", "warning-title"), rows);
        panel.getStyleClass().add("danger-frame");
        return panel;
    }

    private static void bindShown(Node node, BooleanExpression shown) {
        node.visibleProperty().bind(shown);
        node.managedProperty().bind(shown);
    }
}
