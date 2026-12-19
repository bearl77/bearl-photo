package pl.bearl.photo.ui;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.Duration;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import pl.bearl.photo.domain.DateRange;

/**
 * Zapis liczb, rozmiarów i dat w interfejsie w bieżącym języku: po polsku „58,4 GB”,
 * „1 248 zdjęć”, „02.12 – 08.12.2026”; po angielsku „58.4 GB”, „1,248 photos”, „2 Dec – 8 Dec 2026”.
 */
public final class Formats {

    private static final String[] UNITS = {"B", "KB", "MB", "GB", "TB"};
    private static final double UNIT = 1000; // jak producenci kart i menedżer plików Ubuntu
    private static final DateTimeFormatter PL_DAY_MONTH = DateTimeFormatter.ofPattern("dd.MM");
    private static final DateTimeFormatter PL_FULL_DATE = DateTimeFormatter.ofPattern("dd.MM.yyyy");
    private static final DateTimeFormatter EN_DAY_MONTH = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH);
    private static final DateTimeFormatter EN_FULL_DATE = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH);

    private Formats() {
    }

    /** Rozmiar z jednym miejscem po przecinku, np. {@code 58,4 GB}; bajty bez części ułamkowej. */
    public static String size(long bytes) {
        double value = bytes;
        int unit = 0;
        while (value >= UNIT && unit < UNITS.length - 1) {
            value /= UNIT;
            unit++;
        }
        String pattern = unit == 0 ? "0" : "0.0";
        return new DecimalFormat(pattern, DecimalFormatSymbols.getInstance(Messages.locale())).format(value) + " " + UNITS[unit];
    }

    /** Liczba z odstępem co trzy cyfry, np. {@code 1 248}. */
    public static String number(long value) {
        return String.format(Messages.locale(), "%,d", value).replace(' ', ' ').replace(' ', ' ');
    }

    /** Liczba zdjęć z poprawną odmianą: 1 zdjęcie, 3 zdjęcia, 5 zdjęć, 22 zdjęcia. */
    public static String photos(long count) {
        return number(count) + " " + Messages.get(pluralKey("photos", count));
    }

    /** Liczba folderów z poprawną odmianą: 1 folder, 2 foldery, 5 folderów. */
    public static String folders(long count) {
        return number(count) + " " + Messages.get(pluralKey("folders", count));
    }

    /** Liczba plików z poprawną odmianą: 1 plik, 2 pliki, 5 plików. */
    public static String files(long count) {
        return number(count) + " " + Messages.get(pluralKey("files", count));
    }

    /** Liczba miniaturek z poprawną odmianą: 1 miniaturka, 2 miniaturki, 5 miniaturek. */
    public static String thumbnails(long count) {
        return number(count) + " " + Messages.get(pluralKey("thumbnails", count));
    }

    /** Czas wykonania: „52 s”, „1 min 52 s”, „1 h 5 min”. */
    public static String elapsed(Duration duration) {
        long seconds = Math.max(0, Math.round(duration.toMillis() / 1000.0));
        if (seconds < 60) {
            return seconds + " s";
        }
        if (seconds < 3600) {
            return seconds / 60 + " min " + seconds % 60 + " s";
        }
        return seconds / 3600 + " h " + seconds % 3600 / 60 + " min";
    }

    /**
     * Liczba plików po „z” (dopełniacz): „1 z 1 pliku”, „2 z 2 plików”, „22 z 34 plików”.
     */
    public static String filesOf(long count) {
        return number(count) + " " + Messages.get(count == 1 ? "filesOf.one" : "filesOf.many");
    }

    /** Czas trwania: poniżej sekundy w milisekundach („850 ms”), dalej w sekundach („3,2 s”). */
    public static String duration(long millis) {
        if (millis < 1000) {
            return millis + " ms";
        }
        return new DecimalFormat("0.0", DecimalFormatSymbols.getInstance(Messages.locale())).format(millis / 1000.0) + " s";
    }

    /** Zakres dat; rok podany raz, gdy oba dni są z tego samego roku. */
    public static String dateRange(DateRange range) {
        boolean polish = Messages.language() == Language.POLISH;
        DateTimeFormatter full = polish ? PL_FULL_DATE : EN_FULL_DATE;
        if (range.first().equals(range.last())) {
            return full.format(range.first());
        }
        DateTimeFormatter start = range.first().getYear() != range.last().getYear() ? full
                : polish ? PL_DAY_MONTH : EN_DAY_MONTH;
        return start.format(range.first()) + " – " + full.format(range.last());
    }

    /**
     * Klucz formy liczby mnogiej w bieżącym języku. Polski: one, few (2–4, 22–24…) albo many;
     * angielski: one albo many (forma few jest w pliku tekstów tylko dla zgodności kluczy).
     */
    static String pluralKey(String base, long count) {
        if (Messages.language() != Language.POLISH) {
            return base + (count == 1 ? ".one" : ".many");
        }
        long lastTwo = count % 100;
        long last = count % 10;
        if (count == 1) {
            return base + ".one";
        }
        if (last >= 2 && last <= 4 && (lastTwo < 12 || lastTwo > 14)) {
            return base + ".few";
        }
        return base + ".many";
    }
}
