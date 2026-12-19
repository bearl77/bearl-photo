package pl.bearl.photo.ui.photoselection;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import pl.bearl.photo.domain.Mark;
import pl.bearl.photo.ui.Messages;
import pl.bearl.photo.ui.components.Controls;
import pl.bearl.photo.ui.components.OrientedImage;

/**
 * Panel wybranego zdjęcia po prawej stronie E3: podgląd (kliknięcie otwiera
 * okno pełnego podglądu), nazwa, pliki, skutek oznaczenia i przyciski.
 */
final class SelectedPhotoPanel {

    private static final double WIDTH = 400;
    /** Pole podglądu: szerokość panelu bez marginesów, proporcje 3:2. */
    private static final double PREVIEW_WIDTH = 360;
    private static final double PREVIEW_HEIGHT = 216; // niżej niż 3:2, żeby panel z trzema przyciskami zmieścił się w oknie 900 px

    private final PhotoSelectionViewModel model;
    private final PreviewDisplay display;
    private final Runnable onOpenPreview;

    SelectedPhotoPanel(PhotoSelectionViewModel model, PreviewDisplay display, Runnable onOpenPreview) {
        this.model = model;
        this.display = display;
        this.onOpenPreview = onOpenPreview;
    }

    Node build() {
        var name = Controls.label("", "selected-name");
        var files = Controls.label("", "muted", "small");
        files.setWrapText(true);
        model.selectedProperty().addListener((obs, oldTile, tile) -> describe(tile, name, files));
        // widok budowany od nowa (np. po zmianie języka) od razu pokazuje wybrane zdjęcie
        describe(model.selectedProperty().get(), name, files);

        var marks = new MarkControls(model);
        var buttons = new GridPane();
        buttons.setHgap(10);
        buttons.setVgap(10);
        buttons.addRow(0, marks.deleteButton(), marks.keepRawButton());
        buttons.add(marks.ignoreButton(), 0, 1, 2, 1);
        for (int i = 0; i < 2; i++) {
            var half = new ColumnConstraints();
            half.setPercentWidth(50);
            buttons.getColumnConstraints().add(half);
        }

        var keys = Controls.label(Messages.get("photoSelection.keys"), "muted", "caption");
        keys.setWrapText(true);
        keys.setMinHeight(Region.USE_PREF_SIZE);

        var panel = Controls.panel(Messages.get("photoSelection.previewPanel"),
                previewBox(), new VBox(4, name, files), marks.outcome(), buttons, Controls.spacer(), keys);
        panel.setMinWidth(WIDTH);
        panel.setMaxWidth(WIDTH);
        return panel;
    }

    private Node previewBox() {
        var image = new OrientedImage(PREVIEW_WIDTH, PREVIEW_HEIGHT);
        display.imageProperty().addListener((obs, oldImage, newImage) -> display.showIn(image));
        model.respectOrientationProperty().addListener((obs, oldValue, newValue) -> display.showIn(image));
        display.showIn(image);

        var caption = Controls.label("", "preview-caption");
        caption.textProperty().bind(display.captionProperty());
        StackPane.setAlignment(caption, Pos.BOTTOM_RIGHT);
        var hint = Controls.label(Messages.get("photoSelection.clickToEnlarge"), "preview-chip");
        StackPane.setAlignment(hint, Pos.TOP_LEFT);
        hint.visibleProperty().bind(display.imageProperty().isNotNull());

        var box = new StackPane(image, caption, hint);
        box.getStyleClass().add("preview-box");
        box.setOnMouseClicked(event -> {
            if (display.imageProperty().get() != null) {
                onOpenPreview.run();
            }
        });
        // Zdjęcie do usunięcia albo ignorowane jest przygaszone, jak w makiecie.
        model.selectedProperty().addListener((obs, oldTile, tile) -> dimIfDeleted(image, tile));
        model.marksSummaryProperty().addListener((obs, oldText, newText) ->
                dimIfDeleted(image, model.selectedProperty().get()));
        dimIfDeleted(image, model.selectedProperty().get());
        return box;
    }

    private static void describe(PhotoTile tile, Label name, Label files) {
        name.setText(tile == null ? "" : tile.photo().name());
        files.setText(tile == null ? "" : tile.filesDescription());
    }

    private static void dimIfDeleted(Node image, PhotoTile tile) {
        image.setOpacity(tile != null && (tile.mark() == Mark.DELETE || tile.mark() == Mark.IGNORE) ? 0.45 : 1);
    }
}
