package pl.bearl.photo.infra;

import java.awt.Graphics2D;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import pl.bearl.photo.domain.Orientation;

/**
 * Obraca piksele obrazu zgodnie z orientacją z EXIF. Używane tam, gdzie obraz
 * trafia poza aplikację (miniaturki do archiwum), bo inne programy nie zawsze
 * czytają orientację.
 */
final class ImageOrientation {

    private ImageOrientation() {
    }

    static BufferedImage apply(BufferedImage image, Orientation orientation) {
        if (orientation == Orientation.NORMAL) {
            return image;
        }
        int width = image.getWidth();
        int height = image.getHeight();

        // AffineTransform składa przekształcenia od końca: najpierw odbicie, potem obrót.
        AffineTransform transform = rotation(orientation.quarterTurns(), width, height);
        if (orientation.mirrored()) {
            transform.concatenate(new AffineTransform(-1, 0, 0, 1, width, 0));
        }

        int targetWidth = orientation.swapsSides() ? height : width;
        int targetHeight = orientation.swapsSides() ? width : height;
        var target = new BufferedImage(targetWidth, targetHeight, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = target.createGraphics();
        try {
            g.drawImage(image, transform, null);
        } finally {
            g.dispose();
        }
        return target;
    }

    /** Obrót o {@code turns} × 90° w prawo, przesunięty tak, by obraz został w polu widzenia. */
    private static AffineTransform rotation(int turns, int width, int height) {
        return switch (turns) {
            case 1 -> new AffineTransform(0, 1, -1, 0, height, 0);
            case 2 -> new AffineTransform(-1, 0, 0, -1, width, height);
            case 3 -> new AffineTransform(0, -1, 1, 0, 0, width);
            default -> new AffineTransform();
        };
    }
}
