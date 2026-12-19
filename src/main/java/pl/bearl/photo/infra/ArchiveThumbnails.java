package pl.bearl.photo.infra;

import java.io.IOException;
import pl.bearl.photo.app.port.PreviewImage;
import pl.bearl.photo.domain.Orientation;

/**
 * Miniaturka do archiwum: podgląd z pikselami obróconymi zgodnie z orientacją,
 * żeby wyglądała dobrze w każdej przeglądarce plików, także takiej, która nie
 * czyta EXIF. Przełącznik orientacji w oknie aplikacji jej nie dotyczy.
 */
public final class ArchiveThumbnails {

    private ArchiveThumbnails() {
    }

    /** Dane JPEG gotowe do zapisu w podfolderze {@code miniaturki}. */
    public static byte[] fromPreview(PreviewImage preview) throws IOException {
        if (preview.orientation() == Orientation.NORMAL) {
            return preview.jpeg(); // bez ponownego kodowania, bez utraty jakości
        }
        return JpegScaler.encode(ImageOrientation.apply(JpegScaler.decode(preview.jpeg()), preview.orientation()));
    }
}
