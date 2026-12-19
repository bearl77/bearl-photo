package pl.bearl.photo.ui;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.Objects;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.scene.Scene;
import javafx.scene.image.Image;
import javafx.scene.text.Font;
import javafx.stage.Stage;

/**
 * Wygląd aplikacji według makiety: czcionka Inter i arkusz {@code bearlphoto.css},
 * a w trybie ciemnym dodatkowo {@code dark.css}, który zmienia tylko kolory.
 *
 * <p>Czcionka jest dołączona do aplikacji (licencja SIL OFL, plik
 * {@code fonts/Inter-LICENSE.txt}), więc wygląd nie zależy od czcionek w systemie.
 */
public final class Theme {

    private static final List<String> FONT_FILES =
            List.of("Inter-Regular.ttf", "Inter-Medium.ttf", "Inter-SemiBold.ttf", "Inter-Bold.ttf");

    /** Rozmiary ikony programu; system wybiera najlepiej pasującą (pasek zadań, przełącznik okien). */
    static final List<Integer> ICON_SIZES = List.of(16, 24, 32, 48, 64, 128, 256);

    static final String BASE_STYLESHEET = "bearlphoto.css";
    static final String DARK_STYLESHEET = "dark.css";

    private static final ObjectProperty<ColorMode> MODE = new SimpleObjectProperty<>(ColorMode.LIGHT);

    private Theme() {
    }

    /** Ustawia ikonę programu dla okna zamiast domyślnej ikony Javy. */
    public static void applyIcon(Stage stage) {
        ICON_SIZES.forEach(size -> stage.getIcons().add(loadIcon(size)));
    }

    static String iconResource(int size) {
        return "icons/bearlphoto-" + size + ".png";
    }

    private static Image loadIcon(int size) {
        try (InputStream in = Theme.class.getResourceAsStream(iconResource(size))) {
            if (in == null) {
                throw new IllegalStateException("Brak ikony " + iconResource(size));
            }
            return new Image(in);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * Ładuje czcionki i dołącza arkusze stylów do sceny. Wywoływać raz, przy starcie.
     * Późniejsza zmiana trybu ({@link #setMode}) od razu podmienia arkusze, bez
     * przebudowy ekranu, więc nie ginie ani stan, ani pozycja przewinięcia.
     */
    public static void apply(Scene scene) {
        FONT_FILES.forEach(Theme::loadFont);
        scene.getStylesheets().setAll(stylesheets(mode()));
        MODE.addListener((obs, oldMode, newMode) -> scene.getStylesheets().setAll(stylesheets(newMode)));
    }

    public static ColorMode mode() {
        return MODE.get();
    }

    /** Zmienia tryb kolorów. Wywoływać w wątku okna. */
    public static void setMode(ColorMode mode) {
        MODE.set(mode);
    }

    public static ObjectProperty<ColorMode> modeProperty() {
        return MODE;
    }

    /** Arkusze stylów dla trybu, w kolejności dołączania: ciemny nadpisuje kolory jasnego. */
    static List<String> stylesheets(ColorMode mode) {
        return mode == ColorMode.DARK
                ? List.of(resource(BASE_STYLESHEET), resource(DARK_STYLESHEET))
                : List.of(resource(BASE_STYLESHEET));
    }

    private static String resource(String name) {
        return Objects.requireNonNull(Theme.class.getResource(name), name).toExternalForm();
    }

    private static void loadFont(String fileName) {
        try (InputStream in = Theme.class.getResourceAsStream("fonts/" + fileName)) {
            if (in == null || Font.loadFont(in, 14) == null) {
                throw new IllegalStateException("Nie można wczytać czcionki " + fileName);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
