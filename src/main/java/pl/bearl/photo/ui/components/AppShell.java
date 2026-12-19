package pl.bearl.photo.ui.components;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import pl.bearl.photo.AppInfo;
import pl.bearl.photo.ui.Language;
import pl.bearl.photo.ui.Messages;

/**
 * Wspólna rama każdego ekranu z makiety: pasek górny z nazwą aplikacji, krokiem
 * procesu i przełącznikiem języka, treść ekranu i stopka z przyciskami.
 */
public final class AppShell {

    private static final double HEADER_GAP = 12;

    private AppShell() {
    }

    /**
     * Składa ekran.
     *
     * @param step    tekst kroku po prawej stronie paska, np. „Krok 1–2 z 15 · Wybór karty i folderu”
     * @param content treść ekranu (dostaje marginesy z makiety)
     * @param footer  elementy stopki, od lewej do prawej
     */
    public static Parent screen(String step, Node content, Node... footer) {
        var root = new BorderPane(content(content, "app-content"));
        root.setTop(header(step, ""));
        root.setBottom(footer(footer));
        return root;
    }

    /**
     * Ekran roboczy (np. selekcja zdjęć): w pasku górnym dodatkowo ścieżka
     * folderu, pod nim biały pasek narzędzi, a treść z mniejszymi marginesami.
     *
     * @param location ścieżka pokazywana obok nazwy aplikacji
     * @param toolbar  zawartość paska narzędzi albo {@code null}, gdy ekran go nie ma
     */
    public static Parent workScreen(String step, String location, Node toolbar, Node content, Node... footer) {
        var top = new VBox(header(step, location));
        if (toolbar != null) {
            var bar = new HBox(toolbar);
            HBox.setHgrow(toolbar, Priority.ALWAYS);
            bar.getStyleClass().add("app-toolbar");
            top.getChildren().add(bar);
        }
        var root = new BorderPane(content(content, "work-content"));
        root.setTop(top);
        root.setBottom(footer(footer));
        return root;
    }

    private static Node header(String step, String location) {
        var logo = new HBox(HEADER_GAP, Icons.camera(28, "accent"), Controls.label(AppInfo.NAME, "app-name"));
        if (!location.isEmpty()) {
            var path = Controls.label(location, "muted", "location");
            path.setMinWidth(0);
            logo.getChildren().add(path);
        }
        logo.setAlignment(Pos.CENTER_LEFT);
        var header = new HBox(HEADER_GAP, logo, Controls.spacer(), Controls.label(step, "muted", "small"),
                languageSwitch());
        header.setAlignment(Pos.CENTER_LEFT);
        header.getStyleClass().add("app-header");
        return header;
    }

    /** Przełącznik języka „PL | EN”; zmiana od razu przebudowuje ekran w nowym języku. */
    private static Node languageSwitch() {
        var group = new ToggleGroup();
        var box = new HBox();
        Language[] languages = Language.values();
        for (int i = 0; i < languages.length; i++) {
            Language language = languages[i];
            var button = new ToggleButton(language.label());
            button.getStyleClass().add("language-segment");
            if (i == 0) {
                button.getStyleClass().add("first");
            }
            if (i == languages.length - 1) {
                button.getStyleClass().add("last");
            }
            button.setToggleGroup(group);
            button.setSelected(language == Messages.language());
            button.setFocusTraversable(false);
            // ponowne kliknięcie wybranego języka nie zostawia przełącznika bez zaznaczenia
            button.setOnAction(event -> {
                button.setSelected(true);
                if (Messages.language() != language) {
                    Messages.setLanguage(language);
                }
            });
            box.getChildren().add(button);
        }
        box.setAlignment(Pos.CENTER);
        box.getStyleClass().add("language-switch");
        return box;
    }

    private static Node content(Node content, String styleClass) {
        var box = new VBox(content);
        VBox.setVgrow(content, Priority.ALWAYS);
        box.getStyleClass().add(styleClass);
        return box;
    }

    private static Node footer(Node... items) {
        var footer = new HBox(items);
        footer.setAlignment(Pos.CENTER_RIGHT);
        footer.getStyleClass().add("app-footer");
        return footer;
    }
}
