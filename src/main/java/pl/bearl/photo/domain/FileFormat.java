package pl.bearl.photo.domain;

import java.util.Locale;
import java.util.Optional;

/**
 * Format pliku zdjęcia, który aplikacja obsługuje.
 *
 * <p>Pozostałe pliki z karty (filmy MP4 i MOV, pliki pomocnicze THM, stary
 * format CR2) nie mają formatu i są pomijane w całym procesie.
 */
public enum FileFormat {
    /** Plik RAW z aparatu Canon (CR3). */
    RAW,
    /** Plik JPG. */
    JPG;

    /** Rozpoznaje format po rozszerzeniu nazwy pliku, bez względu na wielkość liter. */
    public static Optional<FileFormat> fromFileName(String fileName) {
        int dot = fileName.lastIndexOf('.');
        if (dot < 0) {
            return Optional.empty();
        }
        return switch (fileName.substring(dot + 1).toUpperCase(Locale.ROOT)) {
            case "CR3" -> Optional.of(RAW);
            case "JPG", "JPEG" -> Optional.of(JPG);
            default -> Optional.empty();
        };
    }
}
