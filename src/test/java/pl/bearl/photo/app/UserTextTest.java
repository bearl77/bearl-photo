package pl.bearl.photo.app;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class UserTextTest {

    @Test
    void keyKeepsArgumentsAsText() {
        UserText text = UserText.of("problem.card.folderUnreadable", Path.of("/media/EOS/DCIM"));

        assertThat(text.localized()).isTrue();
        assertThat(text.args()).containsExactly("/media/EOS/DCIM");
        assertThat(text.isEmpty()).isFalse();
    }

    @Test
    void plainTextAndNone() {
        assertThat(UserText.plain("target is busy").localized()).isFalse();
        assertThat(UserText.plain("target is busy").plain()).isEqualTo("target is busy");
        assertThat(UserText.NONE.isEmpty()).isTrue();
    }

    @Test
    void errorGivesItsKeyEvenWhenWrapped() {
        var localized = new LocalizedIOException(UserText.of("problem.eject.noMedium", "/media/EOS"));

        assertThat(UserText.from(localized)).isEqualTo(UserText.of("problem.eject.noMedium", "/media/EOS"));
        assertThat(UserText.from(new UncheckedIOException(localized)))
                .isEqualTo(UserText.of("problem.eject.noMedium", "/media/EOS"));
        assertThat(localized.getMessage()).isEqualTo("problem.eject.noMedium[/media/EOS]");
    }

    @Test
    void otherErrorGivesItsMessage() {
        assertThat(UserText.from(new IOException("No space left on device")))
                .isEqualTo(UserText.plain("No space left on device"));
    }
}
