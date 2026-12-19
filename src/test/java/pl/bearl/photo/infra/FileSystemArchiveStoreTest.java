package pl.bearl.photo.infra;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class FileSystemArchiveStoreTest {

    @TempDir
    Path root;

    @Test
    void recognisesGvfsMountNames() {
        assertThat(FileSystemArchiveStore.isMountOf("smb-share:server=nas,share=zdjecia", "nas", "zdjecia")).isTrue();
        assertThat(FileSystemArchiveStore.isMountOf("smb-share:domain=dom,server=nas,share=Zdjecia,user=bearl",
                "NAS", "zdjecia")).isTrue();
        assertThat(FileSystemArchiveStore.isMountOf("smb-share:server=nas,share=inne", "nas", "zdjecia")).isFalse();
        assertThat(FileSystemArchiveStore.isMountOf("sftp:host=nas", "nas", "zdjecia")).isFalse();
    }

    @Test
    void showsGvfsFoldersAsSmbAddresses() {
        var store = new FileSystemArchiveStore(root.resolve("gvfs"), root);

        assertThat(store.display(root.resolve("gvfs/smb-share:server=nas,share=zdjecia/2026/12")))
                .isEqualTo("smb://nas/zdjecia/2026/12");
        assertThat(store.display(root.resolve("gvfs/smb-share:server=nas,share=zdjecia")))
                .isEqualTo("smb://nas/zdjecia");
        assertThat(store.display(Path.of("/mnt/zdjecia"))).isEqualTo("/mnt/zdjecia");
    }

    @Test
    void expandsHomeFolder() throws Exception {
        var store = new FileSystemArchiveStore(root.resolve("gvfs"), root.resolve("dom"));

        assertThat(store.resolve("~/Obrazy")).isEqualTo(root.resolve("dom/Obrazy"));
        assertThat(store.resolve("/mnt/zdjecia/../zdjecia")).isEqualTo(Path.of("/mnt/zdjecia"));
    }

    @Test
    void checksumIsSha256() throws Exception {
        var store = new FileSystemArchiveStore(root, root);
        Path file = Files.writeString(root.resolve("a.txt"), "abc");

        assertThat(store.checksum(file))
                .isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
    }

    @Test
    void missingFolderReportsWritabilityOfNearestParent() {
        var store = new FileSystemArchiveStore(root, root);

        var state = store.inspect(root.resolve("nowy/folder"));

        assertThat(state.exists()).isFalse();
        assertThat(state.writable()).isTrue();
        assertThat(state.usableSpace()).isPresent();
    }

    @Test
    void copiesWithVerificationAndNeverOverwrites() throws Exception {
        var store = new FileSystemArchiveStore(root, root);
        Path source = Files.writeString(root.resolve("IMG_0001.JPG"), "abc");
        Path folder = Files.createDirectories(root.resolve("archiwum/JPG"));
        long[] copied = {0};

        String checksum = store.copyVerified(source, folder.resolve("IMG_0001.JPG"), bytes -> copied[0] += bytes);

        assertThat(checksum).isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
        assertThat(folder.resolve("IMG_0001.JPG")).hasContent("abc");
        assertThat(copied[0]).isEqualTo(3);
        try (var files = Files.list(folder)) {
            assertThat(files).containsExactly(folder.resolve("IMG_0001.JPG")); // bez pliku .part
        }
        assertThatThrownBy(() -> store.copyVerified(source, folder.resolve("IMG_0001.JPG"), bytes -> { }))
                .isInstanceOf(FileAlreadyExistsException.class);
        assertThatThrownBy(() -> store.writeVerified(new byte[] {1}, folder.resolve("IMG_0001.JPG")))
                .isInstanceOf(FileAlreadyExistsException.class);
        assertThat(folder.resolve("IMG_0001.JPG")).hasContent("abc");
    }

    @Test
    void writesDataWithVerification() throws Exception {
        var store = new FileSystemArchiveStore(root, root);

        store.writeVerified("abc".getBytes(), root.resolve("miniaturka.jpg"));

        assertThat(root.resolve("miniaturka.jpg")).hasContent("abc");
    }
}
