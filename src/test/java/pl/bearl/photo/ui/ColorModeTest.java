package pl.bearl.photo.ui;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ColorModeTest {

    @Test
    void savedModeWins() {
        assertThat(ColorMode.choose("dark", false)).isEqualTo(ColorMode.DARK);
        assertThat(ColorMode.choose("light", true)).isEqualTo(ColorMode.LIGHT);
    }

    @Test
    void firstStartFollowsSystemColorScheme() {
        assertThat(ColorMode.choose("", true)).isEqualTo(ColorMode.DARK);
        assertThat(ColorMode.choose("", false)).isEqualTo(ColorMode.LIGHT);
        assertThat(ColorMode.choose("xx", false)).isEqualTo(ColorMode.LIGHT);
    }
}
