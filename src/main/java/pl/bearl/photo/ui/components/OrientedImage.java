package pl.bearl.photo.ui.components;

import javafx.geometry.Rectangle2D;
import javafx.scene.Group;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.StackPane;
import pl.bearl.photo.domain.Orientation;

/**
 * Obraz wpisany w pole o stałym rozmiarze i obrócony przy wyświetlaniu według
 * orientacji zdjęcia. Piksele nie są zmieniane: obraca się tylko widok.
 *
 * <p>JavaFX najpierw odbija obraz ({@code scaleX = -1}), potem go obraca, tak
 * jak wymaga tego znacznik Orientation z EXIF.
 */
public final class OrientedImage extends StackPane {

    private final ImageView view = new ImageView();
    private final double boxWidth;
    private final double boxHeight;

    public OrientedImage(double width, double height) {
        this.boxWidth = width;
        this.boxHeight = height;
        setMinSize(width, height);
        setPrefSize(width, height);
        setMaxSize(width, height);
        view.setPreserveRatio(true);
        view.setSmooth(true);
        // Group liczy rozmiar już po obrocie, więc StackPane środkuje obrócony obraz.
        getChildren().add(new Group(view));
    }

    /**
     * Pokazuje obraz bez czarnych pasów wokół (zob. {@link Letterbox});
     * {@code orientation} NORMAL zostawia go bez obrotu.
     */
    public void show(Image image, Orientation orientation) {
        view.setImage(image);
        var reader = image.getPixelReader();
        if (reader != null) {
            var area = Letterbox.content(reader::getArgb, (int) image.getWidth(), (int) image.getHeight());
            view.setViewport(new Rectangle2D(area.x(), area.y(), area.width(), area.height()));
        }
        boolean swap = orientation.swapsSides();
        // Po obrocie o 90° szerokość obrazu staje się wysokością w polu.
        view.setFitWidth(swap ? boxHeight : boxWidth);
        view.setFitHeight(swap ? boxWidth : boxHeight);
        view.setRotate(90.0 * orientation.quarterTurns());
        view.setScaleX(orientation.mirrored() ? -1 : 1);
    }

    public void clear() {
        view.setImage(null);
    }
}
