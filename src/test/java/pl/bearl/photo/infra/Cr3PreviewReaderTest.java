package pl.bearl.photo.infra;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import pl.bearl.photo.app.port.PreviewImage;
import pl.bearl.photo.domain.Orientation;

class Cr3PreviewReaderTest {

    private static byte[] thumbnailJpeg;
    private static byte[] previewJpeg;

    private final Cr3PreviewReader reader = new Cr3PreviewReader();

    @TempDir
    Path dir;

    @BeforeAll
    static void createImages() throws IOException {
        thumbnailJpeg = jpeg(160, 120);
        previewJpeg = jpeg(324, 216);
    }

    @Test
    void thumbnailIsTakenFromThmbWithoutChanges() throws Exception {
        Path file = write(new Cr3Builder().thumbnail(thumbnailJpeg).preview(previewJpeg).orientation(1));

        PreviewImage thumbnail = reader.thumbnail(file);

        assertSameBytes(thumbnail.jpeg(), thumbnailJpeg);
        assertThat(thumbnail.orientation()).isEqualTo(Orientation.NORMAL);
    }

    @Test
    void previewIsTakenFromPrvwWithoutChanges() throws Exception {
        Path file = write(new Cr3Builder().thumbnail(thumbnailJpeg).preview(previewJpeg).orientation(1));

        assertSameBytes(reader.preview(file).jpeg(), previewJpeg);
    }

    @Test
    void orientationIsReadFromCmt1() throws Exception {
        Path file = write(new Cr3Builder().thumbnail(thumbnailJpeg).preview(previewJpeg).orientation(6));

        assertThat(reader.thumbnail(file).orientation()).isEqualTo(Orientation.ROTATE_90_CW);
        assertThat(reader.preview(file).orientation()).isEqualTo(Orientation.ROTATE_90_CW);
    }

    @Test
    void withoutCmt1PhotoIsNotRotated() throws Exception {
        Path file = write(new Cr3Builder().thumbnail(thumbnailJpeg).preview(previewJpeg));

        assertThat(reader.thumbnail(file).orientation()).isEqualTo(Orientation.NORMAL);
    }

    @Test
    void missingPreviewIsReportedAsError() throws Exception {
        Path file = write(new Cr3Builder().thumbnail(thumbnailJpeg));

        assertThatThrownBy(() -> reader.preview(file)).isInstanceOf(IOException.class).hasMessageContaining("problem.preview.cr3Missing[uuid PRVW");
    }

    @Test
    void missingThumbnailIsReportedAsError() throws Exception {
        Path file = write(new Cr3Builder().preview(previewJpeg));

        assertThatThrownBy(() -> reader.thumbnail(file)).isInstanceOf(IOException.class).hasMessageContaining("THMB");
    }

    @Test
    void truncatedFileIsReportedAsError() throws Exception {
        byte[] whole = new Cr3Builder().thumbnail(thumbnailJpeg).preview(previewJpeg).build();
        Path file = dir.resolve("cut.CR3");
        Files.write(file, Arrays.copyOf(whole, whole.length / 2));

        assertThatThrownBy(() -> reader.preview(file)).isInstanceOf(IOException.class);
    }

    @Test
    void jpgFileIsNotTakenForCr3() throws Exception {
        Path file = dir.resolve("photo.CR3");
        Files.write(file, previewJpeg);

        assertThatThrownBy(() -> reader.thumbnail(file)).isInstanceOf(IOException.class);
    }

    private Path write(Cr3Builder builder) throws IOException {
        return Files.write(dir.resolve("IMG_0001.CR3"), builder.build());
    }

    private static void assertSameBytes(byte[] actual, byte[] expected) {
        assertThat(actual).hasSameSizeAs(expected);
        assertThat(Arrays.mismatch(actual, expected)).as("pierwszy różny bajt").isEqualTo(-1);
    }

    private static byte[] jpeg(int width, int height) throws IOException {
        var out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB), "jpeg", out);
        return out.toByteArray();
    }
}
