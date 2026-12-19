package pl.bearl.photo.ui.components;

/**
 * Wykrywa czarne pasy wokół obrazu. Aparat zapisuje miniaturkę 160×120
 * (proporcje 4:3), a zdjęcie ma proporcje 3:2, więc u góry i u dołu
 * miniaturki są czarne pasy. Bez nich kafelek wygląda jak w makiecie.
 *
 * <p>Pas to pełny wiersz (lub kolumna) prawie czarnych pikseli. Pasy
 * obcinamy tylko wtedy, gdy są po obu stronach i mają podobną grubość,
 * żeby nie przyciąć ciemnego nieba na zdjęciu nocnym.
 */
public final class Letterbox {

    /** Najjaśniejsza składowa koloru, którą jeszcze uznajemy za czerń (JPEG nie daje równego zera). */
    private static final int DARK = 24;
    /** O tyle pikseli mogą się różnić grubości pasów po obu stronach. */
    private static final int TOLERANCE = 2;

    private Letterbox() {
    }

    /** Dostęp do koloru piksela w formacie ARGB. */
    @FunctionalInterface
    public interface Pixels {
        int argb(int x, int y);
    }

    /** Prostokąt w pikselach obrazu. */
    public record Area(int x, int y, int width, int height) {
    }

    /** Część obrazu bez czarnych pasów; cały obraz, gdy pasów nie ma. */
    public static Area content(Pixels pixels, int width, int height) {
        int top = 0;
        while (top < height / 2 && darkRow(pixels, width, top)) {
            top++;
        }
        int bottom = 0;
        while (bottom < height / 2 && darkRow(pixels, width, height - 1 - bottom)) {
            bottom++;
        }
        if (top > 0 && bottom > 0 && Math.abs(top - bottom) <= TOLERANCE && top < height / 2) {
            return new Area(0, top, width, height - top - bottom);
        }
        int left = 0;
        while (left < width / 2 && darkColumn(pixels, height, left)) {
            left++;
        }
        int right = 0;
        while (right < width / 2 && darkColumn(pixels, height, width - 1 - right)) {
            right++;
        }
        if (left > 0 && right > 0 && Math.abs(left - right) <= TOLERANCE && left < width / 2) {
            return new Area(left, 0, width - left - right, height);
        }
        return new Area(0, 0, width, height);
    }

    private static boolean darkRow(Pixels pixels, int width, int y) {
        for (int x = 0; x < width; x++) {
            if (!dark(pixels.argb(x, y))) {
                return false;
            }
        }
        return true;
    }

    private static boolean darkColumn(Pixels pixels, int height, int x) {
        for (int y = 0; y < height; y++) {
            if (!dark(pixels.argb(x, y))) {
                return false;
            }
        }
        return true;
    }

    private static boolean dark(int argb) {
        int red = (argb >> 16) & 0xFF;
        int green = (argb >> 8) & 0xFF;
        int blue = argb & 0xFF;
        return Math.max(red, Math.max(green, blue)) <= DARK;
    }
}
