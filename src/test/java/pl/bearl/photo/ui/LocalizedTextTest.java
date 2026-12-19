package pl.bearl.photo.ui;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class LocalizedTextTest {

    @AfterEach
    void backToPolish() {
        Messages.setLanguage(Language.POLISH);
    }

    @Test
    void localizedTextIsComposedAgainInNewLanguage() {
        var text = new LocalizedText();
        text.setLocalized(() -> Formats.photos(3));
        assertThat(text.get()).isEqualTo("3 zdjęcia");

        Messages.setLanguage(Language.ENGLISH);

        assertThat(text.get()).isEqualTo("3 photos");
    }

    @Test
    void plainTextStaysAsIs() {
        var text = new LocalizedText();
        text.set("/media/bearl/EOS_DIGITAL");

        Messages.setLanguage(Language.ENGLISH);

        assertThat(text.get()).isEqualTo("/media/bearl/EOS_DIGITAL");
    }
}
