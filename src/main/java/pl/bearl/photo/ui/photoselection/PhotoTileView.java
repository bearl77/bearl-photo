package pl.bearl.photo.ui.photoselection;

import java.io.ByteArrayInputStream;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.image.Image;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import pl.bearl.photo.domain.Mark;
import pl.bearl.photo.domain.Orientation;
import pl.bearl.photo.ui.Messages;
import pl.bearl.photo.ui.components.Controls;
import pl.bearl.photo.ui.components.OrientedImage;

/**
 * Kafelek jednego zdjęcia w siatce: miniaturka z oznaczeniem formatu, nazwa
 * i oznaczenie (czerwona nakładka z krzyżykiem albo plakietka „Zachowaj RAW”).
 * Powstaje raz na zdjęcie i potem tylko się zmienia.
 */
final class PhotoTileView {

    static final double THUMB_WIDTH = 160;
    /** Pole miniaturki ma proporcje zdjęcia (3:2), jak w makiecie. */
    static final double THUMB_HEIGHT = 107;

    private final PhotoTile tile;
    private final PhotoSelectionViewModel model;
    private final VBox node;
    private final OrientedImage image = new OrientedImage(THUMB_WIDTH, THUMB_HEIGHT);
    private final Label status = Controls.label("", "muted", "caption");
    private final Label ignoreBadge = Controls.label(Messages.get("photoSelection.ignoreBadge"), "ignore-badge");
    private final Label deleteBadge = Controls.label(Messages.get("photoSelection.deleteBadge"), "delete-badge");
    private final Label rawBadge = Controls.label(Messages.get("photoSelection.rawBadge"), "raw-badge");
    private Image decoded;

    PhotoTileView(PhotoTile tile, PhotoSelectionViewModel model) {
        this.tile = tile;
        this.model = model;
        var formatBadge = Controls.label(tile.formatLabel(), "format-badge");
        StackPane.setAlignment(formatBadge, Pos.TOP_LEFT);
        StackPane.setAlignment(rawBadge, Pos.BOTTOM_RIGHT);
        StackPane.setAlignment(deleteBadge, Pos.BOTTOM_RIGHT);
        StackPane.setAlignment(ignoreBadge, Pos.BOTTOM_RIGHT);
        var picture = new StackPane(status, image, formatBadge, rawBadge, deleteBadge, ignoreBadge);
        picture.getStyleClass().add("photo-thumb");
        node = new VBox(4, picture, Controls.label(tile.photo().name(), "photo-name"));
        node.getStyleClass().add("photo-tile");
        // Wybór już przy naciśnięciu: pierwsze kliknięcie w siatkę przenosi fokus na listę,
        // a lista przebudowuje wtedy wiersz, więc zdarzenie „kliknięcia” by nie dotarło.
        node.setOnMousePressed(event -> {
            if (!event.isPrimaryButtonDown()) {
                return;
            }
            if (event.isShiftDown()) {
                model.selectRange(tile);
            } else if (event.isShortcutDown()) {
                model.toggleInSelection(tile);
            } else {
                model.select(tile);
            }
        });
        tile.markProperty().addListener((obs, oldMark, newMark) -> showMark(newMark));
        showMark(tile.mark());
        setSelected(model.selection().contains(tile));
        showThumbnail();
    }

    Node node() {
        return node;
    }

    void setSelected(boolean selected) {
        node.getStyleClass().remove("selected");
        if (selected) {
            node.getStyleClass().add("selected");
        }
    }

    /** Pokazuje miniaturkę, która właśnie się wczytała (pozostałe kafelki zostają bez zmian). */
    void showThumbnailIfNew() {
        if (decoded == null && (tile.thumbnail().isPresent() || tile.failed())) {
            showThumbnail();
        }
    }

    /** Pokazuje miniaturkę z bieżącym ustawieniem orientacji. */
    void showThumbnail() {
        tile.thumbnail().ifPresentOrElse(thumbnail -> {
            if (decoded == null) {
                decoded = new Image(new ByteArrayInputStream(thumbnail.jpeg()));
            }
            Orientation orientation = model.respectOrientationProperty().get()
                    ? thumbnail.orientation() : Orientation.NORMAL;
            image.show(decoded, orientation);
            status.setText("");
        }, () -> status.setText(Messages.get(tile.failed()
                ? "photoSelection.thumbnailMissing" : "photoSelection.thumbnailLoading")));
    }

    private void showMark(Mark mark) {
        // Czerwona ramka kafla zamiast warstwy na zdjęciu: zdjęcie zostaje widoczne.
        node.getStyleClass().removeAll("delete", "ignored");
        if (mark == Mark.DELETE) {
            node.getStyleClass().add("delete");
        } else if (mark == Mark.IGNORE) {
            node.getStyleClass().add("ignored"); // przygaszona miniaturka i szara przerywana ramka
        }
        image.setOpacity(mark == Mark.IGNORE ? 0.45 : 1);
        deleteBadge.setVisible(mark == Mark.DELETE);
        ignoreBadge.setVisible(mark == Mark.IGNORE);
        rawBadge.setVisible(mark == Mark.KEEP_RAW);
    }
}
