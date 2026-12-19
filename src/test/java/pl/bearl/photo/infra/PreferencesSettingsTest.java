package pl.bearl.photo.infra;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import java.util.prefs.Preferences;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import pl.bearl.photo.app.archive.TargetKind;

class PreferencesSettingsTest {

    private final Preferences node = Preferences.userRoot().node("pl/bearl/photo-test/" + UUID.randomUUID());

    @AfterEach
    void removeNode() throws Exception {
        node.removeNode();
    }

    @Test
    void orientationIsRespectedByDefault() {
        assertThat(new PreferencesSettings(node).respectOrientation()).isTrue();
    }

    @Test
    void languageIsEmptyUntilChosenAndThenRemembered() {
        assertThat(new PreferencesSettings(node).language()).isEmpty();

        new PreferencesSettings(node).setLanguage("en");

        assertThat(new PreferencesSettings(node).language()).isEqualTo("en");
    }

    @Test
    void savedValueIsSeenByNextInstance() {
        new PreferencesSettings(node).setRespectOrientation(false);

        assertThat(new PreferencesSettings(node).respectOrientation()).isFalse();
    }

    @Test
    void remembersTargetKindAndPathForEachKind() {
        var settings = new PreferencesSettings(node);
        assertThat(settings.targetKind()).isEqualTo(TargetKind.LOCAL);
        assertThat(settings.targetPath(TargetKind.LOCAL)).isEmpty();

        settings.setTargetKind(TargetKind.NETWORK);
        settings.setTargetPath(TargetKind.NETWORK, "smb://nas/zdjecia");
        settings.setTargetPath(TargetKind.LOCAL, "/srv/zdjecia");

        var next = new PreferencesSettings(node);
        assertThat(next.targetKind()).isEqualTo(TargetKind.NETWORK);
        assertThat(next.targetPath(TargetKind.NETWORK)).isEqualTo("smb://nas/zdjecia");
        assertThat(next.targetPath(TargetKind.LOCAL)).isEqualTo("/srv/zdjecia");
    }

    @Test
    void colorModeIsEmptyUntilChosenAndThenRemembered() {
        assertThat(new PreferencesSettings(node).colorMode()).isEmpty();

        new PreferencesSettings(node).setColorMode("dark");

        assertThat(new PreferencesSettings(node).colorMode()).isEqualTo("dark");
    }
}
