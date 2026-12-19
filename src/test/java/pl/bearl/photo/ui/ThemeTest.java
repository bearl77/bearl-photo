package pl.bearl.photo.ui;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.regex.MatchResult;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

class ThemeTest {

    @Test
    void everyIconSizeHasMatchingSquarePng() throws IOException {
        for (int size : Theme.ICON_SIZES) {
            try (InputStream in = Theme.class.getResourceAsStream(Theme.iconResource(size))) {
                assertThat(in).as("ikona %d px", size).isNotNull();
                var image = ImageIO.read(in);
                assertThat(image.getWidth()).as("szerokość ikony %d px", size).isEqualTo(size);
                assertThat(image.getHeight()).as("wysokość ikony %d px", size).isEqualTo(size);
            }
        }
    }

    @Test
    void darkModeAddsDarkStylesheetAfterBase() {
        assertThat(Theme.stylesheets(ColorMode.LIGHT)).singleElement().asString().endsWith(Theme.BASE_STYLESHEET);
        assertThat(Theme.stylesheets(ColorMode.DARK)).hasSize(2);
        assertThat(Theme.stylesheets(ColorMode.DARK).get(0)).endsWith(Theme.BASE_STYLESHEET);
        assertThat(Theme.stylesheets(ColorMode.DARK).get(1)).endsWith(Theme.DARK_STYLESHEET);
    }

    @Test
    void darkStylesheetDefinesEveryColorOfBaseStylesheet() throws IOException {
        Set<String> base = definedColors(Theme.BASE_STYLESHEET);
        assertThat(base).isNotEmpty();
        assertThat(definedColors(Theme.DARK_STYLESHEET)).containsAll(base);
    }

    @Test
    void baseStylesheetHasNoColorLiteralsOutsideRoot() throws IOException {
        String css = read(Theme.BASE_STYLESHEET);
        String afterRoot = css.substring(css.indexOf('}', css.indexOf(".root")) + 1);
        assertThat(Pattern.compile("#[0-9a-fA-F]{3,8}\\b").matcher(afterRoot).results().map(MatchResult::group))
                .as("kolory zapisane wprost poza .root nie zmienią się w trybie ciemnym")
                .isEmpty();
    }

    /** Nazwy kolorów {@code -bp-…} zdefiniowane w regule {@code .root} arkusza. */
    private static Set<String> definedColors(String stylesheet) throws IOException {
        String css = read(stylesheet);
        int start = css.indexOf(".root");
        String root = css.substring(start, css.indexOf('}', start));
        Matcher matcher = Pattern.compile("(-bp-[a-z-]+)\\s*:").matcher(root);
        return matcher.results().map(result -> result.group(1)).collect(Collectors.toSet());
    }

    private static String read(String stylesheet) throws IOException {
        try (InputStream in = Theme.class.getResourceAsStream(stylesheet)) {
            assertThat(in).as(stylesheet).isNotNull();
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
