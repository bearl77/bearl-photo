package pl.bearl.photo.infra.cache;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class CacheLocationTest {

    @Test
    void windowsUsesTempFolder() {
        Path temp = Path.of("C:/Users/bearl/AppData/Local/Temp");

        assertThat(CacheLocation.forSystem("Windows 11", temp)).isEqualTo(temp.resolve("bearlphoto"));
    }

    @Test
    void macOsUsesTmpdir() {
        Path temp = Path.of("/var/folders/xy/T");

        assertThat(CacheLocation.forSystem("Mac OS X", temp)).isEqualTo(temp.resolve("bearlphoto"));
    }
}
