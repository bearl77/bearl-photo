package pl.bearl.photo.ui.components;

import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.shape.SVGPath;

/**
 * Ikony konturowe przeniesione z makiety. Każda ścieżka jest rysowana na siatce
 * 24×24 i skalowana do żądanego rozmiaru. Kolor i grubość linii ustawia CSS
 * (klasy {@code icon}, {@code accent}, {@code faint}).
 */
public final class Icons {

    private static final double GRID = 24;

    private static final String CAMERA = "M3 8h3l2-3h8l2 3h3v11H3z M8 13a4 4 0 1 0 8 0a4 4 0 1 0 -8 0";
    private static final String REFRESH = "M20 12a8 8 0 1 1-2.3-5.7M20 4v5h-5";
    private static final String MEMORY_CARD = "M6 3h9l4 4v14H6z M9 3v4M12 3v4M15 3v4";
    private static final String FOLDER = "M3 7h6l2 2h10v10H3z";
    private static final String UNDO = "M9 14L4 9l5-5 M4 9h11a5 5 0 0 1 0 10h-3";
    private static final String REDO = "M15 14l5-5-5-5 M20 9H9a5 5 0 0 0 0 10h3";
    private static final String CROSS = "M6 6l12 12M18 6L6 18";
    private static final String CHECK_CIRCLE = "M2 12a10 10 0 1 0 20 0a10 10 0 1 0 -20 0 M7 12.5l3.2 3.2L17 9";
    private static final String SUN = "M8 12a4 4 0 1 0 8 0a4 4 0 1 0 -8 0 M12 2v2M12 20v2M4.9 4.9l1.4 1.4M17.7 17.7l1.4 1.4"
            + "M2 12h2M20 12h2M4.9 19.1l1.4-1.4M17.7 6.3l1.4-1.4";
    private static final String MOON = "M20 14.5A8 8 0 1 1 9.5 4a6.5 6.5 0 0 0 10.5 10.5z";
    private static final String ALERT_CIRCLE = "M2 12a10 10 0 1 0 20 0a10 10 0 1 0 -20 0 M12 7v6 M12 16.5v0.5";

    private Icons() {
    }

    public static Node camera(double size, String... styleClasses) {
        return icon(CAMERA, size, styleClasses);
    }

    public static Node refresh(double size, String... styleClasses) {
        return icon(REFRESH, size, styleClasses);
    }

    public static Node memoryCard(double size, String... styleClasses) {
        return icon(MEMORY_CARD, size, styleClasses);
    }

    public static Node folder(double size, String... styleClasses) {
        return icon(FOLDER, size, styleClasses);
    }

    public static Node undo(double size, String... styleClasses) {
        return icon(UNDO, size, styleClasses);
    }

    public static Node redo(double size, String... styleClasses) {
        return icon(REDO, size, styleClasses);
    }

    public static Node cross(double size, String... styleClasses) {
        return icon(CROSS, size, styleClasses);
    }

    public static Node checkCircle(double size, String... styleClasses) {
        return icon(CHECK_CIRCLE, size, styleClasses);
    }

    public static Node alertCircle(double size, String... styleClasses) {
        return icon(ALERT_CIRCLE, size, styleClasses);
    }

    public static Node sun(double size, String... styleClasses) {
        return icon(SUN, size, styleClasses);
    }

    public static Node moon(double size, String... styleClasses) {
        return icon(MOON, size, styleClasses);
    }

    private static Node icon(String path, double size, String... styleClasses) {
        var svg = new SVGPath();
        svg.setContent(path);
        svg.getStyleClass().add("icon");
        svg.getStyleClass().addAll(styleClasses);
        svg.setScaleX(size / GRID);
        svg.setScaleY(size / GRID);
        // Group liczy rozmiar po skalowaniu, więc ikona zajmuje w układzie size×size.
        return new Group(svg);
    }
}
