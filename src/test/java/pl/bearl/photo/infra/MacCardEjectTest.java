package pl.bearl.photo.infra;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class MacCardEjectTest {

    @Test
    void ejectsVolumeHoldingCardFolder() throws IOException {
        var commands = new ArrayList<List<String>>();

        new MacCardEject(commands::add).eject(Path.of("/Volumes/EOS_DIGITAL/DCIM/100EOSR5"));

        assertThat(commands).containsExactly(List.of("diskutil", "eject", "/Volumes/EOS_DIGITAL"));
    }

    @Test
    void volumeNameMayContainSpaces() throws IOException {
        assertThat(MacCardEject.volumeOf(Path.of("/Volumes/EOS R5/DCIM"))).isEqualTo(Path.of("/Volumes/EOS R5"));
    }

    @Test
    void pathOutsideVolumesIsRejected() {
        assertThatThrownBy(() -> new MacCardEject(command -> { }).eject(Path.of("/Users/bearl/Pictures")))
                .isInstanceOf(IOException.class)
                .hasMessageContaining("problem.eject.noMedium");
        assertThatThrownBy(() -> MacCardEject.volumeOf(Path.of("/Volumes")))
                .isInstanceOf(IOException.class);
    }
}
