package pl.bearl.photo.ui;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import pl.bearl.photo.domain.DateRange;

class FormatsTest {

    @ParameterizedTest
    @CsvSource({
        "0, 0 B",
        "999, 999 B",
        "1000, '1,0 KB'",
        "58400000000, '58,4 GB'",
        "512000000000, '512,0 GB'"
    })
    void sizesUseDecimalUnitsAndPolishComma(long bytes, String expected) {
        assertThat(Formats.size(bytes)).isEqualTo(expected);
    }

    @ParameterizedTest
    @CsvSource({
        "1, 1 zdjęcie",
        "2, 2 zdjęcia",
        "4, 4 zdjęcia",
        "5, 5 zdjęć",
        "12, 12 zdjęć",
        "14, 14 zdjęć",
        "22, 22 zdjęcia",
        "1248, 1 248 zdjęć"
    })
    void photoCountsUsePolishPlurals(long count, String expected) {
        assertThat(Formats.photos(count)).isEqualTo(expected);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "1 | 1 plik",
        "3 | 3 pliki",
        "12 | 12 plików"})
    void fileCountsUsePolishPlurals(long count, String expected) {
        assertThat(Formats.files(count)).isEqualTo(expected);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "0 | 0 ms",
        "850 | 850 ms",
        "1000 | 1,0 s",
        "3249 | 3,2 s"})
    void durationsBelowSecondInMillisecondsAboveInSeconds(long millis, String expected) {
        assertThat(Formats.duration(millis)).isEqualTo(expected);
    }

    @Test
    void dateRangeInOneYearShowsYearOnce() {
        var range = new DateRange(LocalDate.of(2026, 12, 2), LocalDate.of(2026, 12, 8));

        assertThat(Formats.dateRange(range)).isEqualTo("02.12 – 08.12.2026");
    }

    @Test
    void singleDayShowsOneDate() {
        assertThat(Formats.dateRange(DateRange.of(LocalDate.of(2026, 12, 15)))).isEqualTo("15.12.2026");
    }

    @Test
    void rangeAcrossYearsShowsBothYears() {
        var range = new DateRange(LocalDate.of(2025, 12, 30), LocalDate.of(2026, 1, 2));

        assertThat(Formats.dateRange(range)).isEqualTo("30.12.2025 – 02.01.2026");
    }

    @Test
    void elapsedTimeUsesSecondsMinutesAndHours() {
        assertThat(Formats.elapsed(Duration.ofMillis(52_400))).isEqualTo("52 s");
        assertThat(Formats.elapsed(Duration.ofSeconds(112))).isEqualTo("1 min 52 s");
        assertThat(Formats.elapsed(Duration.ofSeconds(3900))).isEqualTo("1 h 5 min");
    }

    @Test
    void thumbnailsArePluralized() {
        assertThat(Formats.thumbnails(1)).isEqualTo("1 miniaturka");
        assertThat(Formats.thumbnails(3)).isEqualTo("3 miniaturki");
        assertThat(Formats.thumbnails(17)).isEqualTo("17 miniaturek");
    }

    @Test
    void englishUsesDotCommaGroupingAndEnglishPlurals() {
        Messages.setLanguage(Language.ENGLISH);
        try {
            assertThat(Formats.size(58_400_000_000L)).isEqualTo("58.4 GB");
            assertThat(Formats.number(1248)).isEqualTo("1,248");
            assertThat(Formats.photos(1)).isEqualTo("1 photo");
            assertThat(Formats.photos(3)).isEqualTo("3 photos");
            assertThat(Formats.photos(22)).isEqualTo("22 photos");
            assertThat(Formats.filesOf(1)).isEqualTo("1 file");
            assertThat(Formats.duration(3200)).isEqualTo("3.2 s");
            assertThat(Formats.dateRange(new DateRange(LocalDate.of(2026, 12, 2), LocalDate.of(2026, 12, 8))))
                    .isEqualTo("2 Dec – 8 Dec 2026");
        } finally {
            Messages.setLanguage(Language.POLISH);
        }
    }
}
