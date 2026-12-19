package pl.bearl.photo.ui.photoselection;

import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import pl.bearl.photo.ui.Messages;
import pl.bearl.photo.ui.components.Controls;
import pl.bearl.photo.ui.components.Icons;
import pl.bearl.photo.ui.components.OrientedImage;
import pl.bearl.photo.ui.components.ZoomedImage;

/**
 * Okno pełnego podglądu nad ekranem E3 (przyciemnione tło, jak w makiecie).
 * Zamyka się przyciskiem, klawiszem Esc albo kliknięciem w tło. Klawisze
 * strzałek, X, R i I działają dalej, więc można przeglądać zdjęcia w dużym
 * podglądzie.
 *
 * <p>Kliknięcie w obraz, klawisz Z albo przycisk „100%” pokazuje podgląd w skali 100%
 * w tym samym polu (wskazane miejsce na środku); obraz przesuwa się myszą i kółkiem.
 * Zmiana zdjęcia wraca do dopasowania.
 */
final class PreviewDialog {

    private static final double MAX_IMAGE_WIDTH = 900;
    private static final double MAX_IMAGE_HEIGHT = 600;
    /** Miejsce wokół obrazu: nagłówek, przyciski, marginesy okna i tła. */
    private static final double FRAME_WIDTH = 140;
    private static final double FRAME_HEIGHT = 200;

    private final PhotoSelectionViewModel model;
    private final PreviewDisplay display;
    private final StackPane overlay = new StackPane();
    private final StackPane imageBox = new StackPane();
    private final Button zoomButton = new Button();
    private OrientedImage image;
    private ZoomedImage zoomed;
    private boolean zoom;

    PreviewDialog(PhotoSelectionViewModel model, PreviewDisplay display) {
        this.model = model;
        this.display = display;
    }

    Node build() {
        var name = Controls.label("", "selected-name");
        var details = Controls.label("", "muted", "small");
        model.selectedProperty().addListener((obs, oldTile, tile) -> {
            name.setText(tile == null ? "" : tile.photo().name());
            details.setText(tile == null ? "" : tile.filesDescription());
        });
        var close = Controls.iconButton(Icons.cross(18), Messages.get("photoSelection.closePreview"));
        close.setOnAction(event -> close());
        close.setFocusTraversable(false);
        zoomButton.setFocusTraversable(false);
        zoomButton.setOnAction(event -> toggleZoom(0.5, 0.5));
        var header = new HBox(16, new VBox(2, name, details), Controls.spacer(), zoomButton, close);
        header.setAlignment(Pos.CENTER_LEFT);

        var caption = Controls.label("", "preview-caption");
        caption.textProperty().bind(display.captionProperty());
        StackPane.setAlignment(caption, Pos.BOTTOM_RIGHT);
        imageBox.getStyleClass().add("preview-box");

        var marks = new MarkControls(model);
        HBox.setHgrow(marks.outcome(), Priority.ALWAYS);
        Button delete = marks.deleteButton();
        Button keepRaw = marks.keepRawButton();
        Button ignore = marks.ignoreButton();
        delete.setMaxWidth(Region.USE_PREF_SIZE);
        keepRaw.setMaxWidth(Region.USE_PREF_SIZE);
        ignore.setMaxWidth(Region.USE_PREF_SIZE);
        var footer = new HBox(10, marks.outcome(), delete, keepRaw, ignore);
        footer.setAlignment(Pos.CENTER_LEFT);

        var dialog = new VBox(14, header, new StackPane(imageBox, caption), footer);
        dialog.getStyleClass().add("dialog");
        dialog.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        dialog.setOnMouseClicked(event -> event.consume()); // kliknięcie w okno nie zamyka go

        overlay.getChildren().add(dialog);
        overlay.getStyleClass().add("dialog-overlay");
        overlay.setOnMouseClicked(event -> close());
        overlay.setVisible(false);

        // Kliknięcie (bez przeciągania) przełącza skalę; przeciąganie w 100% przesuwa obraz.
        imageBox.setOnMouseClicked(event -> {
            if (event.isStillSincePress() && display.imageProperty().get() != null) {
                var bounds = imageBox.getLayoutBounds();
                if (zoom) {
                    toggleZoom(0.5, 0.5);
                } else {
                    toggleZoom(event.getX() / bounds.getWidth(), event.getY() / bounds.getHeight());
                }
            }
        });
        display.imageProperty().addListener((obs, oldImage, newImage) -> {
            zoom = false; // inne zdjęcie: znowu dopasowane do okna
            refresh();
        });
        model.respectOrientationProperty().addListener((obs, oldValue, newValue) -> refresh());
        updateZoomButton();
        return overlay;
    }

    boolean isOpen() {
        return overlay.isVisible();
    }

    /** Otwiera okno; obraz dopasowuje do bieżącej wielkości okna aplikacji. */
    void open() {
        var scene = overlay.getScene();
        double width = Math.min(MAX_IMAGE_WIDTH, scene.getWidth() - FRAME_WIDTH);
        double height = Math.min(MAX_IMAGE_HEIGHT, scene.getHeight() - FRAME_HEIGHT);
        // Pole obrazu ma proporcje zdjęcia 3:2.
        width = Math.min(width, height * 3 / 2);
        image = new OrientedImage(width, width * 2 / 3);
        zoomed = new ZoomedImage(width, width * 2 / 3);
        zoom = false;
        refresh();
        overlay.setVisible(true);
    }

    void close() {
        overlay.setVisible(false);
        zoom = false;
        if (zoomed != null) {
            zoomed.clear();
        }
    }

    /**
     * Z albo kliknięcie: przełącza dopasowanie i 100%. Przy powiększaniu punkt podany
     * jako ułamek szerokości i wysokości pola trafia na środek.
     */
    void toggleZoom(double fractionX, double fractionY) {
        if (image == null || display.imageProperty().get() == null) {
            return;
        }
        zoom = !zoom;
        refresh();
        if (zoom) {
            zoomed.centerOn(Math.clamp(fractionX, 0, 1), Math.clamp(fractionY, 0, 1));
        }
    }

    private void refresh() {
        if (image == null) {
            return;
        }
        if (zoom) {
            double scale = overlay.getScene() == null ? 1 : overlay.getScene().getWindow().getOutputScaleX();
            display.showZoomedIn(zoomed, scale);
            imageBox.getChildren().setAll(zoomed);
        } else {
            display.showIn(image);
            zoomed.clear();
            imageBox.getChildren().setAll(image);
        }
        imageBox.setCursor(zoom ? Cursor.OPEN_HAND : Cursor.HAND);
        updateZoomButton();
    }

    private void updateZoomButton() {
        zoomButton.setText(Messages.get(zoom ? "photoSelection.zoomFit" : "photoSelection.zoom100"));
    }
}
