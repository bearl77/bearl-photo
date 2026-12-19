package pl.bearl.photo.ui.plan;

import java.io.ByteArrayInputStream;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.image.Image;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import pl.bearl.photo.domain.Orientation;
import pl.bearl.photo.domain.plan.PlanItem;
import pl.bearl.photo.ui.Messages;
import pl.bearl.photo.ui.components.Controls;
import pl.bearl.photo.ui.components.Icons;
import pl.bearl.photo.ui.components.OrientedImage;

/**
 * Powiększenie zdjęcia pozycji planu nad ekranem E4, jak w makiecie: nazwa
 * pliku, przycisk zamknięcia i podgląd. Zamyka się Spacją, Esc, przyciskiem
 * albo kliknięciem w tło.
 */
final class PlanPreviewDialog {

    private static final double MAX_IMAGE_WIDTH = 900;
    private static final double MAX_IMAGE_HEIGHT = 600;
    private static final double FRAME_WIDTH = 140;
    private static final double FRAME_HEIGHT = 160;

    private final PhotoImages images;
    private final StackPane overlay = new StackPane();
    private final StackPane imageBox = new StackPane();
    private final Label name = Controls.label("", "selected-name");
    private final Label status = Controls.label("", "muted");
    /** Pozycja, której podgląd jest właśnie pokazywany; spóźniony podgląd innej pozycji jest pomijany. */
    private PlanItem shown;

    PlanPreviewDialog(PhotoImages images) {
        this.images = images;
    }

    Node build() {
        var close = Controls.iconButton(Icons.cross(18), Messages.get("photoSelection.closePreview"));
        close.setOnAction(event -> close());
        close.setFocusTraversable(false);
        var header = new HBox(16, name, Controls.spacer(), close);
        header.setAlignment(Pos.CENTER_LEFT);
        imageBox.getStyleClass().add("preview-box");

        var dialog = new VBox(14, header, imageBox);
        dialog.getStyleClass().add("dialog");
        dialog.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        dialog.setOnMouseClicked(event -> event.consume());

        overlay.getChildren().add(dialog);
        overlay.getStyleClass().add("dialog-overlay");
        overlay.setOnMouseClicked(event -> close());
        overlay.setVisible(false);
        return overlay;
    }

    boolean isOpen() {
        return overlay.isVisible();
    }

    /** Otwiera powiększenie zdjęcia, którego dotyczy pozycja. */
    void open(PlanItem item) {
        shown = item;
        name.setText(item.fileName());
        var scene = overlay.getScene();
        double width = Math.min(MAX_IMAGE_WIDTH, scene.getWidth() - FRAME_WIDTH);
        double height = Math.min(MAX_IMAGE_HEIGHT, scene.getHeight() - FRAME_HEIGHT);
        width = Math.min(width, height * 3 / 2);
        var image = new OrientedImage(width, width * 2 / 3);
        status.setText(Messages.get("photoSelection.previewLoading"));
        imageBox.getChildren().setAll(status, image);
        overlay.setVisible(true);

        images.preview(item.photo(), preview -> {
            if (shown != item) {
                return;
            }
            preview.ifPresentOrElse(loaded -> {
                status.setText("");
                image.show(new Image(new ByteArrayInputStream(loaded.jpeg())),
                        images.respectOrientation() ? loaded.orientation() : Orientation.NORMAL);
            }, () -> status.setText(Messages.get("photoSelection.previewFailed")));
        });
    }

    void close() {
        shown = null;
        overlay.setVisible(false);
    }
}
