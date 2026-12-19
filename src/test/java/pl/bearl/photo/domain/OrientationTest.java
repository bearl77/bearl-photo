package pl.bearl.photo.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class OrientationTest {

    @ParameterizedTest
    @CsvSource({
        "1, NORMAL, false, 0",
        "2, MIRROR_HORIZONTAL, true, 0",
        "3, ROTATE_180, false, 2",
        "4, MIRROR_VERTICAL, true, 2",
        "5, TRANSPOSE, true, 3",
        "6, ROTATE_90_CW, false, 1",
        "7, TRANSVERSE, true, 1",
        "8, ROTATE_270_CW, false, 3"
    })
    void everyExifValueHasMirrorAndTurns(int exif, Orientation expected, boolean mirrored, int turns) {
        Orientation orientation = Orientation.fromExif(exif);

        assertThat(orientation).isEqualTo(expected);
        assertThat(orientation.mirrored()).isEqualTo(mirrored);
        assertThat(orientation.quarterTurns()).isEqualTo(turns);
    }

    @Test
    void unknownValueMeansNormal() {
        assertThat(Orientation.fromExif(0)).isEqualTo(Orientation.NORMAL);
        assertThat(Orientation.fromExif(9)).isEqualTo(Orientation.NORMAL);
    }

    @Test
    void portraitOrientationsSwapSides() {
        assertThat(Orientation.ROTATE_90_CW.swapsSides()).isTrue();
        assertThat(Orientation.ROTATE_180.swapsSides()).isFalse();
    }
}
