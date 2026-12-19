package pl.bearl.photo.ui.components;

import javafx.geometry.Rectangle2D;
import javafx.scene.Group;
import javafx.scene.control.ScrollPane;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import pl.bearl.photo.domain.Orientation;

/**
 * Obraz w skali 100% (jeden piksel obrazu na jeden fizyczny piksel ekranu) w polu
 * o stałym rozmiarze, które można przesuwać myszą i kółkiem. Orientacja i obcięcie
 * czarnych pasów działają tak samo jak w {@link OrientedImage}.
 */
public final class ZoomedImage extends ScrollPane {

    private final ImageView view = new ImageView();

    public ZoomedImage(double width, double height) {
        setMinSize(width, height);
        setPrefSize(width, height);
        setMaxSize(width, height);
        setPannable(true);
        setFocusTraversable(false); // strzałki zostają przy siatce, nie przewijają pola
        setHbarPolicy(ScrollBarPolicy.AS_NEEDED);
        setVbarPolicy(ScrollBarPolicy.AS_NEEDED);
        getStyleClass().add("zoomed-image");
        view.setSmooth(false); // 100%: bez rozmywania pikseli
        // Group liczy rozmiar już po obrocie, więc przewijanie obejmuje obrócony obraz.
        setContent(new Group(view));
    }

    /**
     * Pokazuje obraz w naturalnym rozmiarze.
     *
     * @param outputScale skala ekranu (np. 2 przy skalowaniu 200%), żeby 100% oznaczało piksele fizyczne
     */
    public void show(Image image, Orientation orientation, double outputScale) {
        view.setImage(image);
        double width = image.getWidth();
        double height = image.getHeight();
        var reader = image.getPixelReader();
        if (reader != null) {
            var area = Letterbox.content(reader::getArgb, (int) width, (int) height);
            view.setViewport(new Rectangle2D(area.x(), area.y(), area.width(), area.height()));
            width = area.width();
            height = area.height();
        }
        view.setFitWidth(width / outputScale);
        view.setFitHeight(height / outputScale);
        view.setRotate(90.0 * orientation.quarterTurns());
        view.setScaleX(orientation.mirrored() ? -1 : 1);
    }

    /**
     * Ustawia przewinięcie tak, żeby wskazany punkt obrazu (ułamki szerokości i wysokości,
     * 0–1) był na środku pola, o ile pozwalają na to brzegi obrazu.
     */
    public void centerOn(double fractionX, double fractionY) {
        layout();
        var content = getContent().getLayoutBounds();
        var viewport = getViewportBounds();
        setHvalue(position(fractionX, content.getWidth(), viewport.getWidth()));
        setVvalue(position(fractionY, content.getHeight(), viewport.getHeight()));
    }

    private static double position(double fraction, double content, double viewport) {
        if (content <= viewport) {
            return 0;
        }
        return Math.clamp((fraction * content - viewport / 2) / (content - viewport), 0, 1);
    }

    public void clear() {
        view.setImage(null);
    }
}
