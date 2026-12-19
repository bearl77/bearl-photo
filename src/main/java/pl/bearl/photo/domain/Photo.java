package pl.bearl.photo.domain;

import java.util.Objects;
import java.util.Optional;

/**
 * Jedno zdjęcie: zawsze ma plik JPG, a opcjonalnie także RAW z tego samego
 * folderu i o tej samej nazwie.
 *
 * @param jpg plik JPG zdjęcia
 * @param raw plik RAW, jeśli aparat go zapisał
 */
public record Photo(PhotoFile jpg, Optional<PhotoFile> raw) {

    public Photo {
        Objects.requireNonNull(jpg, "jpg");
        Objects.requireNonNull(raw, "raw");
        if (jpg.format() != FileFormat.JPG) {
            throw new IllegalArgumentException("Oczekiwano pliku JPG: " + jpg.path());
        }
        raw.ifPresent(r -> requireMatchingRaw(jpg, r));
    }

    /** Zdjęcie, które na karcie ma tylko plik JPG. */
    public static Photo jpgOnly(PhotoFile jpg) {
        return new Photo(jpg, Optional.empty());
    }

    /** Zdjęcie zapisane w obu formatach. */
    public static Photo withRaw(PhotoFile jpg, PhotoFile raw) {
        return new Photo(jpg, Optional.of(raw));
    }

    /** Nazwa zdjęcia bez rozszerzenia, np. {@code IMG_0001}. */
    public String name() {
        return jpg.baseName();
    }

    public boolean hasRaw() {
        return raw.isPresent();
    }

    /** Łączny rozmiar plików zdjęcia na karcie (JPG + ewentualny RAW). */
    public long totalSize() {
        return jpg.size() + raw.map(PhotoFile::size).orElse(0L);
    }

    private static void requireMatchingRaw(PhotoFile jpg, PhotoFile raw) {
        if (raw.format() != FileFormat.RAW) {
            throw new IllegalArgumentException("Oczekiwano pliku RAW: " + raw.path());
        }
        if (!raw.folder().equals(jpg.folder()) || !raw.baseName().equalsIgnoreCase(jpg.baseName())) {
            throw new IllegalArgumentException(
                    "RAW i JPG muszą mieć tę samą nazwę i folder: " + raw.path() + ", " + jpg.path());
        }
    }
}
