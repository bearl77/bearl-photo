package pl.bearl.photo.infra;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class UdisksCardEjectTest {

    private static final List<String> MOUNTS = List.of(
            "/dev/nvme0n1p2 / ext4 rw,relatime 0 0",
            "tmpfs /run tmpfs rw 0 0",
            "/dev/sdb1 /media/bearl/EOS_DIGITAL exfat rw,nosuid 0 0",
            "/dev/sdc1 /media/bearl/EOS\\040DIGITAL\\0402 vfat rw 0 0",
            "gvfsd-fuse /run/user/1000/gvfs fuse.gvfsd-fuse rw 0 0");

    @TempDir
    Path root;

    @Test
    void findsDeviceOfFolderOnCard() {
        var mount = UdisksCardEject.mountOf(Path.of("/media/bearl/EOS_DIGITAL/DCIM/100EOSR5"), MOUNTS);

        assertThat(mount).map(UdisksCardEject.Mount::device).contains("/dev/sdb1");
    }

    @Test
    void decodesSpacesInMountPoints() {
        var mount = UdisksCardEject.mountOf(Path.of("/media/bearl/EOS DIGITAL 2/DCIM"), MOUNTS);

        assertThat(mount).map(UdisksCardEject.Mount::device).contains("/dev/sdc1");
    }

    @Test
    void neverPicksRootFileSystem() {
        assertThat(UdisksCardEject.mountOf(Path.of("/home/bearl/zdjecia"), MOUNTS)).isEmpty();
    }

    @Test
    void unmountsWithUdisksctl() throws IOException {
        Path mounts = Files.write(root.resolve("mounts"), MOUNTS);
        var commands = new ArrayList<List<String>>();

        new UdisksCardEject(mounts, commands::add).eject(Path.of("/media/bearl/EOS_DIGITAL/DCIM/100EOSR5"));

        assertThat(commands).containsExactly(
                List.of("udisksctl", "unmount", "--no-user-interaction", "-b", "/dev/sdb1"));
    }

    @Test
    void reportsUnknownMedium() throws IOException {
        Path mounts = Files.write(root.resolve("mounts"), MOUNTS);

        assertThatThrownBy(() -> new UdisksCardEject(mounts, command -> { }).eject(Path.of("/home/bearl")))
                .isInstanceOf(IOException.class)
                .hasMessageContaining("problem.eject.noMedium");
    }
}
