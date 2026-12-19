package pl.bearl.photo.infra;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import pl.bearl.photo.domain.Orientation;

class JpgPreviewReaderTest {

    private final JpgPreviewReader reader = new JpgPreviewReader();

    @Test
    void thumbnailIsTakenFromExifWithoutChanges() throws Exception {
        byte[] thumbnail = reader.thumbnail(sample("with-exif-thumbnail.jpg")).jpeg();

        byte[] expected = Files.readAllBytes(sample("expected-exif-thumbnail.jpg"));
        assertThat(thumbnail).hasSameSizeAs(expected);
        assertThat(Arrays.mismatch(thumbnail, expected)).as("pierwszy różny bajt").isEqualTo(-1);
    }

    @Test
    void withoutExifThumbnailWholeImageIsScaledTo160() throws Exception {
        BufferedImage thumbnail = decode(reader.thumbnail(sample("without-thumbnail.jpg")).jpeg());

        assertThat(thumbnail.getWidth()).isEqualTo(160);
        assertThat(thumbnail.getHeight()).isEqualTo(107);
    }

    @Test
    void previewHasLongerSide1620AndKeepsProportions() throws Exception {
        BufferedImage preview = decode(reader.preview(sample("with-exif-thumbnail.jpg")).jpeg());

        assertThat(preview.getWidth()).isEqualTo(1620);
        assertThat(preview.getHeight()).isEqualTo(1080);
    }

    @Test
    void smallImageIsNotEnlarged(@TempDir Path dir) throws Exception {
        Path small = dir.resolve("small.jpg");
        ImageIO.write(new BufferedImage(300, 200, BufferedImage.TYPE_INT_RGB), "jpeg", small.toFile());

        BufferedImage preview = decode(reader.preview(small).jpeg());

        assertThat(preview.getWidth()).isEqualTo(300);
    }

    @Test
    void portraitImageIsLimitedByHeight(@TempDir Path dir) throws Exception {
        Path portrait = dir.resolve("portrait.jpg");
        ImageIO.write(new BufferedImage(2000, 3000, BufferedImage.TYPE_INT_RGB), "jpeg", portrait.toFile());

        BufferedImage preview = decode(reader.preview(portrait).jpeg());

        assertThat(preview.getHeight()).isEqualTo(1620);
        assertThat(preview.getWidth()).isEqualTo(1080);
    }

    @Test
    void orientationIsReadFromExif() throws Exception {
        Path photo = sample("rotated-90cw.jpg");

        assertThat(reader.thumbnail(photo).orientation()).isEqualTo(Orientation.ROTATE_90_CW);
        assertThat(reader.preview(photo).orientation()).isEqualTo(Orientation.ROTATE_90_CW);
    }

    @Test
    void previewPixelsStayAsInFile() throws Exception {
        BufferedImage preview = decode(reader.preview(sample("rotated-90cw.jpg")).jpeg());

        assertThat(preview.getWidth()).isEqualTo(600);
        assertThat(preview.getHeight()).isEqualTo(400);
    }

    @Test
    void withoutOrientationTagPhotoIsNormal() throws Exception {
        assertThat(reader.preview(sample("without-thumbnail.jpg")).orientation()).isEqualTo(Orientation.NORMAL);
    }

    @Test
    void archiveThumbnailIsRotatedToUpright() throws Exception {
        BufferedImage archived = decode(ArchiveThumbnails.fromPreview(reader.preview(sample("rotated-90cw.jpg"))));

        assertThat(archived.getWidth()).isEqualTo(400);
        assertThat(archived.getHeight()).isEqualTo(600);
        // Biały prostokąt z lewego górnego rogu pliku po obrocie w prawo jest w prawym górnym rogu.
        assertThat(brightness(archived.getRGB(380, 20))).isGreaterThan(230);
        assertThat(brightness(archived.getRGB(20, 20))).isLessThan(200);
    }

    private static int brightness(int rgb) {
        return (((rgb >> 16) & 0xFF) + ((rgb >> 8) & 0xFF) + (rgb & 0xFF)) / 3;
    }

    private static Path sample(String name) throws URISyntaxException {
        return Path.of(JpgPreviewReaderTest.class.getResource("/samples/" + name).toURI());
    }

    private static BufferedImage decode(byte[] jpeg) throws IOException {
        assertThat(jpeg).startsWith((byte) 0xFF, (byte) 0xD8);
        return ImageIO.read(new ByteArrayInputStream(jpeg));
    }
}
