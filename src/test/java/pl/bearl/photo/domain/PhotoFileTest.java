package pl.bearl.photo.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class PhotoFileTest {

    private static final Instant MODIFIED = Instant.parse("2026-12-02T10:15:30Z");

    @Test
    void cr3IsRaw() {
        assertThat(PhotoFile.of(Path.of("/karta/IMG_0001.CR3"), 10, MODIFIED))
                .hasValueSatisfying(f -> assertThat(f.format()).isEqualTo(FileFormat.RAW));
    }

    @ParameterizedTest
    @ValueSource(strings = {"IMG_0001.JPG", "IMG_0001.jpg", "IMG_0001.JPEG"})
    void jpgAndJpegAreJpg(String name) {
        assertThat(PhotoFile.of(Path.of("/karta", name), 10, MODIFIED))
                .hasValueSatisfying(f -> assertThat(f.format()).isEqualTo(FileFormat.JPG));
    }

    @ParameterizedTest
    @ValueSource(strings = {"MVI_0001.MP4", "MVI_0001.MOV", "MVI_0001.THM", "IMG_0001.CR2", "README"})
    void videosHelperFilesAndCr2AreIgnored(String name) {
        assertThat(PhotoFile.of(Path.of("/karta", name), 10, MODIFIED)).isEmpty();
    }

    @Test
    void baseNameIsNameWithoutExtension() {
        assertThat(PhotoFile.of(Path.of("/karta/IMG_0001.CR3"), 10, MODIFIED).orElseThrow().baseName())
                .isEqualTo("IMG_0001");
    }
}
