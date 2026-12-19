package pl.bearl.photo.ui;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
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
}
