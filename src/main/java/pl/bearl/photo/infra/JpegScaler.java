package pl.bearl.photo.infra;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Path;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReadParam;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.MemoryCacheImageOutputStream;
import pl.bearl.photo.app.UserText;
import pl.bearl.photo.app.LocalizedIOException;

/**
 * Pomniejsza plik JPG i zapisuje wynik jako JPEG.
 *
 * <p>Zdjęcie z aparatu ma kilkadziesiąt megapikseli, więc dekodujemy je od razu
 * z pominięciem części pikseli (co n-ty piksel, do ok. dwukrotności celu),
 * a resztę pomniejszamy porządnie, w kilku krokach o połowę.
 */
final class JpegScaler {

    /** Jakość zapisu JPEG ustalona w analizie (ok. 85%). */
    static final float QUALITY = 0.85f;

    private JpegScaler() {
    }

    /** Zwraca JPEG o dłuższym boku najwyżej {@code maxSide}; mniejszych obrazów nie powiększa. */
    static byte[] scale(Path jpg, int maxSide) throws IOException {
        return encode(fit(decode(jpg, maxSide), maxSide));
    }

    /** Dekoduje dane JPEG, np. gotowy podgląd, żeby je obrócić albo pomniejszyć. */
    static BufferedImage decode(byte[] jpeg) throws IOException {
        BufferedImage image = ImageIO.read(new ByteArrayInputStream(jpeg));
        if (image == null) {
            throw new LocalizedIOException(UserText.of("problem.preview.badJpeg"));
        }
        return image;
    }

    /** Pomniejsza obraz tak, by dłuższy bok miał najwyżej {@code maxSide} pikseli. */
    static BufferedImage fit(BufferedImage image, int maxSide) {
        int longSide = Math.max(image.getWidth(), image.getHeight());
        if (longSide <= maxSide) {
            return image;
        }
        double ratio = (double) maxSide / longSide;
        int targetWidth = Math.max(1, (int) Math.round(image.getWidth() * ratio));
        int targetHeight = Math.max(1, (int) Math.round(image.getHeight() * ratio));

        BufferedImage current = image;
        while (current.getWidth() / 2 >= targetWidth && current.getHeight() / 2 >= targetHeight) {
            current = resize(current, current.getWidth() / 2, current.getHeight() / 2);
        }
        return resize(current, targetWidth, targetHeight);
    }

    static byte[] encode(BufferedImage image) throws IOException {
        ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
        var bytes = new ByteArrayOutputStream();
        try (var out = new MemoryCacheImageOutputStream(bytes)) {
            writer.setOutput(out);
            ImageWriteParam param = writer.getDefaultWriteParam();
            param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            param.setCompressionQuality(QUALITY);
            writer.write(null, new IIOImage(image, null, null), param);
        } finally {
            writer.dispose();
        }
        return bytes.toByteArray();
    }

    private static BufferedImage decode(Path jpg, int maxSide) throws IOException {
        try (ImageInputStream in = ImageIO.createImageInputStream(jpg.toFile())) {
            if (in == null) {
                throw new LocalizedIOException(UserText.of("problem.preview.cannotOpen", jpg));
            }
            ImageReader reader = ImageIO.getImageReaders(in).next();
            try {
                reader.setInput(in, true, true);
                int longSide = Math.max(reader.getWidth(0), reader.getHeight(0));
                int step = Math.max(1, longSide / (2 * maxSide));
                ImageReadParam param = reader.getDefaultReadParam();
                param.setSourceSubsampling(step, step, 0, 0);
                return reader.read(0, param);
            } finally {
                reader.dispose();
            }
        }
    }

    private static BufferedImage resize(BufferedImage source, int width, int height) {
        var target = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = target.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.drawImage(source, 0, 0, width, height, null);
        } finally {
            g.dispose();
        }
        return target;
    }
}
