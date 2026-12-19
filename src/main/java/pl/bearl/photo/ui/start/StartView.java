package pl.bearl.photo.ui.start;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import pl.bearl.photo.ui.Messages;
import pl.bearl.photo.ui.components.AppShell;
import pl.bearl.photo.ui.components.Controls;
import pl.bearl.photo.ui.components.Icons;
import pl.bearl.photo.ui.resume.PlanFiles;

/** Widok ekranu E1 według makiety: dwa duże kafelki na środku ekranu. */
public final class StartView {

    private static final double CARD_WIDTH = 388;

    private final StartViewModel model;

    public StartView(StartViewModel model) {
        this.model = model;
    }

    public Parent build() {
        var title = Controls.label(Messages.get("start.title"), "start-title");
        var subtitle = Controls.label(Messages.get("start.subtitle"), "muted", "start-subtitle");
        var heading = new VBox(12, title, subtitle);
        heading.setAlignment(Pos.CENTER);

        var newImport = card(Icons.memoryCard(30, "accent"), "new", Messages.get("start.new.title"),
                Messages.get("start.new.text"), Messages.get("start.new.action"));
        newImport.setOnMouseClicked(event -> model.newImport());
        var load = card(Icons.folder(30, "start-icon-load"), "load", Messages.get("start.load.title"),
                Messages.get("start.load.text"), Messages.get("start.load.action"));
        load.setOnMouseClicked(event -> PlanFiles.chooseOpen(load, model.planFolder()).ifPresent(model::load));
        load.disableProperty().bind(model.loadingProperty());
        var cards = new HBox(24, newImport, load);
        cards.setAlignment(Pos.CENTER);

        var error = Controls.label("", "notice", "error");
        error.textProperty().bind(model.errorProperty());
        error.setWrapText(true);
        error.setMaxWidth(800);
        error.visibleProperty().bind(model.errorProperty().isNotEmpty());
        error.managedProperty().bind(error.visibleProperty());

        var content = new VBox(40, heading, cards, error);
        content.setAlignment(Pos.CENTER);
        var centered = new StackPane(content);
        VBox.setVgrow(centered, Priority.ALWAYS);
        var footer = Controls.label(Messages.get("start.footer"), "muted", "caption");
        return AppShell.screen(Messages.get("start.step"), centered, footer);
    }

    /** Kafelek do kliknięcia: ikona w kolorowym kwadracie, tytuł, opis i wezwanie do działania. */
    private static VBox card(Node icon, String style, String title, String text, String action) {
        var iconBox = new StackPane(icon);
        iconBox.getStyleClass().add("start-icon");
        iconBox.setMaxSize(56, 56);
        iconBox.setMinSize(56, 56);
        var description = Controls.label(text, "muted", "start-card-text");
        description.setWrapText(true);
        var spacer = new VBox();
        VBox.setVgrow(spacer, Priority.ALWAYS);
        var card = new VBox(16, iconBox, Controls.label(title, "start-card-title"), description, spacer,
                Controls.label(action, "start-card-action"));
        card.getStyleClass().addAll("start-card", style);
        card.setPrefWidth(CARD_WIDTH);
        card.setMaxWidth(CARD_WIDTH);
        card.setMinHeight(240);
        return card;
    }
}
