package pl.bearl.photo.infra;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

class SystemFolderOpenerTest {

    private static final Path FOLDER = Path.of("/archiwum/2026/12");

    @Test
    void usesXdgOpenOnLinux() {
        assertThat(SystemFolderOpener.forSystem("Linux").command(FOLDER))
                .isEqualTo(List.of("xdg-open", "/archiwum/2026/12"));
    }

    @Test
    void usesOpenOnMac() {
        assertThat(SystemFolderOpener.forSystem("Mac OS X").command(FOLDER))
                .isEqualTo(List.of("open", "/archiwum/2026/12"));
    }
}
