package pl.bearl.photo.ui.components;

import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/**
 * Małe, powtarzalne elementy ekranów w stylu makiety: teksty, przyciski, panele.
 * Wygląd ustawia {@code bearlphoto.css} przez klasy stylu.
 */
public final class Controls {

    private Controls() {
    }

    /** Etykieta z klasami stylu, np. {@code label("Folder", "muted", "small")}. */
    public static Label label(String text, String... styleClasses) {
        var label = new Label(text);
        label.getStyleClass().addAll(styleClasses);
        return label;
    }

    /** Główny przycisk ekranu (niebieski). */
    public static Button primaryButton(String text) {
        var button = new Button(text);
        button.getStyleClass().add("primary");
        button.setDefaultButton(true);
        return button;
    }

    /** Kwadratowy przycisk z samą ikoną; {@code description} pokazuje się w podpowiedzi. */
    public static Button iconButton(Node icon, String description) {
        var button = new Button(null, icon);
        button.getStyleClass().add("icon-button");
        button.setTooltip(new Tooltip(description));
        button.setAccessibleText(description);
        return button;
    }

    /** Zwykły przycisk z ikoną. */
    public static Button button(String text, Node icon) {
        return new Button(text, icon);
    }

    /**
     * Przełącznik włącz/wyłącz z opisem (styl {@code switch}): suwak po lewej,
     * tekst po prawej. Stan odczytuje się z {@code selectedProperty()}.
     */
    public static ToggleButton toggleSwitch(String text) {
        var knob = new Region();
        knob.getStyleClass().add("switch-knob");
        var track = new StackPane(knob);
        track.getStyleClass().add("switch-track");
        var toggle = new ToggleButton(text, track);
        toggle.getStyleClass().setAll("switch");
        return toggle;
    }

    /** Biały panel z nagłówkiem pisanym wielkimi literami, np. „1. KARTA”. */
    public static VBox panel(String title, Node... children) {
        var panel = new VBox(label(title.toUpperCase(), "panel-title"));
        panel.getChildren().addAll(children);
        panel.getStyleClass().add("panel");
        return panel;
    }

    /** Pusty element, który zajmuje całe wolne miejsce w wierszu lub kolumnie. */
    public static Region spacer() {
        var spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        VBox.setVgrow(spacer, Priority.ALWAYS);
        return spacer;
    }
}
