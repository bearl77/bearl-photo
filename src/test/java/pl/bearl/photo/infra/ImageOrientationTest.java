package pl.bearl.photo.infra;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.image.BufferedImage;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import pl.bearl.photo.domain.Orientation;

/**
 * Obraz 3×2 z jednym oznaczonym pikselem w lewym górnym rogu (0,0). Dla każdej
 * orientacji sprawdzamy, gdzie ten piksel trafia po obróceniu, według definicji EXIF.
 */
class ImageOrientationTest {

    private static final int MARK = 0xFFFFFF;

    @ParameterizedTest
    @CsvSource({
        "NORMAL, 3, 2, 0, 0",
        "MIRROR_HORIZONTAL, 3, 2, 2, 0",
        "ROTATE_180, 3, 2, 2, 1",
        "MIRROR_VERTICAL, 3, 2, 0, 1",
        "TRANSPOSE, 2, 3, 0, 0",
        "ROTATE_90_CW, 2, 3, 1, 0",
        "TRANSVERSE, 2, 3, 1, 2",
        "ROTATE_270_CW, 2, 3, 0, 2"
    })
    void topLeftPixelLandsWhereExifSays(Orientation orientation, int width, int height, int x, int y) {
        var image = new BufferedImage(3, 2, BufferedImage.TYPE_INT_RGB);
        image.setRGB(0, 0, MARK);

        BufferedImage result = ImageOrientation.apply(image, orientation);

        assertThat(result.getWidth()).isEqualTo(width);
        assertThat(result.getHeight()).isEqualTo(height);
        assertThat(result.getRGB(x, y) & 0xFFFFFF).isEqualTo(MARK);
    }
}
