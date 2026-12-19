package pl.bearl.photo.domain;

import java.time.LocalDate;
import java.util.Objects;

/**
 * Zakres dat, np. dni, z których pochodzą zdjęcia w folderze.
 *
 * @param first pierwszy dzień
 * @param last  ostatni dzień (ten sam lub późniejszy niż {@code first})
 */
public record DateRange(LocalDate first, LocalDate last) {

    public DateRange {
        Objects.requireNonNull(first, "first");
        Objects.requireNonNull(last, "last");
        if (last.isBefore(first)) {
            throw new IllegalArgumentException("Koniec zakresu przed początkiem: " + first + " – " + last);
        }
    }

    /** Zakres jednego dnia. */
    public static DateRange of(LocalDate day) {
        return new DateRange(day, day);
    }

    /** Najmniejszy zakres obejmujący ten zakres i podany dzień. */
    public DateRange including(LocalDate day) {
        return new DateRange(day.isBefore(first) ? day : first, day.isAfter(last) ? day : last);
    }
}
