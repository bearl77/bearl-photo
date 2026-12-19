package pl.bearl.photo.app.port;

import java.util.Objects;
import pl.bearl.photo.domain.Orientation;

/**
 * Obraz podglądu odczytany z pliku zdjęcia.
 *
 * @param jpeg        dane JPEG, z pikselami ułożonymi tak jak w pliku z aparatu (bez obrotu)
 * @param orientation orientacja z EXIF zdjęcia: jak obrócić obraz przy wyświetlaniu
 */
public record PreviewImage(byte[] jpeg, Orientation orientation) {

    public PreviewImage {
        Objects.requireNonNull(jpeg, "jpeg");
        Objects.requireNonNull(orientation, "orientation");
    }
}
