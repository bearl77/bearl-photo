package pl.bearl.photo.infra;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.Test;
import pl.bearl.photo.app.port.PreviewImage;
import pl.bearl.photo.app.port.PreviewReader;
import pl.bearl.photo.domain.FileFormat;
import pl.bearl.photo.domain.Orientation;

class FormatPreviewReaderTest {

    private final FormatPreviewReader reader = new FormatPreviewReader(Map.of(
            FileFormat.JPG, new Fixed(1),
            FileFormat.RAW, new Fixed(2)));

    @Test
    void jpgGoesToJpgReader() throws Exception {
        assertThat(reader.thumbnail(Path.of("IMG_0001.JPG")).jpeg()).containsExactly(1);
        assertThat(reader.preview(Path.of("img_0001.jpeg")).jpeg()).containsExactly(1);
    }

    @Test
    void cr3GoesToRawReader() throws Exception {
        assertThat(reader.thumbnail(Path.of("IMG_0001.CR3")).jpeg()).containsExactly(2);
        assertThat(reader.preview(Path.of("img_0001.cr3")).jpeg()).containsExactly(2);
    }

    @Test
    void unsupportedFormatIsReportedAsError() {
        assertThatThrownBy(() -> reader.thumbnail(Path.of("MVI_0001.MP4")))
                .isInstanceOf(IOException.class)
                .hasMessageContaining("MVI_0001.MP4");
    }

    @Test
    void formatWithoutReaderIsReportedAsError() {
        var jpgOnly = new FormatPreviewReader(Map.of(FileFormat.JPG, new Fixed(1)));

        assertThatThrownBy(() -> jpgOnly.preview(Path.of("IMG_0001.CR3"))).isInstanceOf(IOException.class);
    }

    /** Czytnik, który zawsze zwraca jeden bajt, żeby było widać, który został wybrany. */
    private record Fixed(int marker) implements PreviewReader {

        @Override
        public PreviewImage thumbnail(Path file) {
            return new PreviewImage(new byte[] {(byte) marker}, Orientation.NORMAL);
        }

        @Override
        public PreviewImage preview(Path file) {
            return thumbnail(file);
        }
    }
}
