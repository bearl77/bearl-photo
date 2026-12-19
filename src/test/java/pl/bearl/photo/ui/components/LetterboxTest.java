package pl.bearl.photo.ui.components;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import pl.bearl.photo.ui.components.Letterbox.Area;

class LetterboxTest {

    private static final int BLACK = 0xFF050505;
    private static final int GREY = 0xFF808080;

    @Test
    void cropsBarsAboveAndBelow() {
        // 160×120 z obrazem 160×106 pośrodku, jak miniaturka z aparatu
        Area area = Letterbox.content((x, y) -> y < 7 || y >= 113 ? BLACK : GREY, 160, 120);

        assertThat(area).isEqualTo(new Area(0, 7, 160, 106));
    }

    @Test
    void cropsBarsOnBothSides() {
        Area area = Letterbox.content((x, y) -> x < 20 || x >= 140 ? BLACK : GREY, 160, 120);

        assertThat(area).isEqualTo(new Area(20, 0, 120, 120));
    }

    @Test
    void darkSkyOnlyAtTopIsNotCropped() {
        Area area = Letterbox.content((x, y) -> y < 30 ? BLACK : GREY, 160, 120);

        assertThat(area).isEqualTo(new Area(0, 0, 160, 120));
    }

    @Test
    void imageWithoutBarsStaysWhole() {
        assertThat(Letterbox.content((x, y) -> GREY, 160, 107)).isEqualTo(new Area(0, 0, 160, 107));
    }

    @Test
    void completelyBlackImageStaysWhole() {
        assertThat(Letterbox.content((x, y) -> BLACK, 160, 120)).isEqualTo(new Area(0, 0, 160, 120));
    }
}
