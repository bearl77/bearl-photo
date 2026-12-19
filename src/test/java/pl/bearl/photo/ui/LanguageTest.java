package pl.bearl.photo.ui;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Locale;
import org.junit.jupiter.api.Test;

class LanguageTest {

    @Test
    void savedLanguageWins() {
        assertThat(Language.choose("en", Locale.forLanguageTag("pl-PL"))).isEqualTo(Language.ENGLISH);
        assertThat(Language.choose("pl", Locale.US)).isEqualTo(Language.POLISH);
    }

    @Test
    void firstStartFollowsSystemLanguage() {
        assertThat(Language.choose("", Locale.forLanguageTag("pl-PL"))).isEqualTo(Language.POLISH);
        assertThat(Language.choose("", Locale.GERMANY)).isEqualTo(Language.ENGLISH);
        assertThat(Language.choose("xx", Locale.US)).isEqualTo(Language.ENGLISH);
    }
}
