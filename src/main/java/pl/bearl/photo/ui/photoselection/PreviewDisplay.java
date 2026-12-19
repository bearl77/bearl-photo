package pl.bearl.photo.ui.photoselection;

import java.io.ByteArrayInputStream;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.scene.image.Image;
import pl.bearl.photo.app.port.PreviewImage;
import pl.bearl.photo.domain.Orientation;
import pl.bearl.photo.ui.Messages;
import pl.bearl.photo.ui.components.OrientedImage;
import pl.bearl.photo.ui.components.ZoomedImage;

/**
 * Podgląd wybranego zdjęcia gotowy do wyświetlenia: dekoduje dane JPEG raz
 * i oddaje obraz panelowi i oknu pełnego podglądu. Mierzy też czas od wyboru
 * zdjęcia do pokazania podglądu i podaje go w podpisie.
 */
final class PreviewDisplay {

    private final PhotoSelectionViewModel model;
    private final ReadOnlyObjectWrapper<Image> image = new ReadOnlyObjectWrapper<>();
    private final ReadOnlyStringWrapper caption = new ReadOnlyStringWrapper("");

    PreviewDisplay(PhotoSelectionViewModel model) {
        this.model = model;
        model.previewProperty().addListener((obs, oldPreview, newPreview) -> show(newPreview));
        model.previewFailedProperty().addListener((obs, wasFailed, failed) -> {
            if (failed) {
                caption.set(Messages.get("photoSelection.previewFailed"));
            }
        });
        show(model.previewProperty().get());
    }

    /** Obraz podglądu; pusty, gdy podgląd się jeszcze wczytuje. */
    ReadOnlyObjectProperty<Image> imageProperty() {
        return image.getReadOnlyProperty();
    }

    /** Np. „podgląd z CR3 · 1620×1080 · 35 ms” albo „Wczytuję podgląd…”. */
    ReadOnlyStringProperty captionProperty() {
        return caption.getReadOnlyProperty();
    }

    /** Pokazuje podgląd w polu, z orientacją według przełącznika. */
    void showIn(OrientedImage target) {
        PreviewImage preview = model.previewProperty().get();
        if (image.get() == null || preview == null) {
            target.clear();
            return;
        }
        Orientation orientation = model.respectOrientationProperty().get()
                ? preview.orientation() : Orientation.NORMAL;
        target.show(image.get(), orientation);
    }

    /** Pokazuje podgląd w skali 100% (zob. {@link ZoomedImage}), z orientacją według przełącznika. */
    void showZoomedIn(ZoomedImage target, double outputScale) {
        PreviewImage preview = model.previewProperty().get();
        if (image.get() == null || preview == null) {
            target.clear();
            return;
        }
        Orientation orientation = model.respectOrientationProperty().get()
                ? preview.orientation() : Orientation.NORMAL;
        target.show(image.get(), orientation, outputScale);
    }

    private void show(PreviewImage preview) {
        PhotoTile tile = model.selectedProperty().get();
        if (preview == null || tile == null) {
            image.set(null);
            caption.set(tile == null ? "" : Messages.get("photoSelection.previewLoading"));
            return;
        }
        var decoded = new Image(new ByteArrayInputStream(preview.jpeg()));
        long millis = (System.nanoTime() - model.selectedAtNanos()) / 1_000_000;
        image.set(decoded);
        caption.set(Messages.get("photoSelection.previewCaption", tile.previewSourceLabel(),
                String.valueOf((int) decoded.getWidth()), String.valueOf((int) decoded.getHeight()),
                String.valueOf(millis)));
    }
}
