package pl.bearl.photo.infra;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class MountRootsTest {

    @Test
    void ubuntuMountsCardsUnderMediaUser() {
        var roots = MountRoots.forSystem("Linux", "bearl");

        assertThat(roots.parents()).containsExactly(Path.of("/media/bearl"), Path.of("/run/media/bearl"));
        assertThat(roots.drives()).isEmpty();
    }

    @Test
    void macOsMountsCardsUnderVolumes() {
        assertThat(MountRoots.forSystem("Mac OS X", "bearl").parents()).containsExactly(Path.of("/Volumes"));
    }
}
