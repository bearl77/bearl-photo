package pl.bearl.photo.app.port;

import java.io.IOException;
import java.nio.file.Path;

/**
 * Odczyt obrazów podglądu zapisanych w pliku zdjęcia, bez dekodowania całego
 * zdjęcia tam, gdzie to możliwe. Osobne implementacje dla JPG i CR3 (strategia).
 *
 * <p>Oba wyniki to gotowe dane JPEG z orientacją zdjęcia. Piksele nie są
 * obracane: okno obraca obraz przy wyświetlaniu (można to wyłączyć
 * przełącznikiem), a miniaturka do archiwum jest obracana przy zapisie.
 */
public interface PreviewReader {

    /** Rozmiar małej miniaturki do siatki (dłuższy bok w pikselach). */
    int THUMBNAIL_SIZE = 160;

    /** Dłuższy bok podglądu i miniaturki do archiwum, jak gotowy podgląd w CR3 (1620×1080). */
    int PREVIEW_SIZE = 1620;

    /** Mała miniaturka do siatki zdjęć, ok. 160×120. */
    PreviewImage thumbnail(Path file) throws IOException;

    /** Podgląd o dłuższym boku najwyżej {@link #PREVIEW_SIZE} px. */
    PreviewImage preview(Path file) throws IOException;
}
