package pl.bearl.photo.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class PhotoPairingTest {

    private static final Instant MODIFIED = Instant.parse("2026-12-02T10:15:30Z");

    private static PhotoFile file(String path, long size) {
        return PhotoFile.of(Path.of(path), size, MODIFIED).orElseThrow();
    }

    @Test
    void rawAndJpgWithSameNameFormOnePhoto() {
        var result = PhotoPairing.pair(List.of(
                file("/DCIM/100CANON/IMG_0001.CR3", 30),
                file("/DCIM/100CANON/IMG_0001.JPG", 5)));

        assertThat(result.photos()).singleElement().satisfies(photo -> {
            assertThat(photo.name()).isEqualTo("IMG_0001");
            assertThat(photo.hasRaw()).isTrue();
        });
        assertThat(result.unmatched()).isEmpty();
    }

    @Test
    void jpgWithoutRawIsJpgOnlyPhoto() {
        var result = PhotoPairing.pair(List.of(file("/DCIM/100CANON/IMG_0002.JPG", 5)));

        assertThat(result.photos()).singleElement()
                .satisfies(photo -> assertThat(photo.hasRaw()).isFalse());
    }

    @Test
    void rawWithoutJpgIsNotAPhotoButIsReported() {
        var raw = file("/DCIM/100CANON/IMG_0003.CR3", 30);

        var result = PhotoPairing.pair(List.of(raw));

        assertThat(result.photos()).isEmpty();
        assertThat(result.unmatched()).containsExactly(raw);
    }

    @Test
    void filesFromDifferentFoldersAreNotPaired() {
        var raw = file("/DCIM/101CANON/IMG_0001.CR3", 30);

        var result = PhotoPairing.pair(List.of(file("/DCIM/100CANON/IMG_0001.JPG", 5), raw));

        assertThat(result.photos()).singleElement()
                .satisfies(photo -> assertThat(photo.hasRaw()).isFalse());
        assertThat(result.unmatched()).containsExactly(raw);
    }

    @Test
    void letterCaseDoesNotBreakPair() {
        var result = PhotoPairing.pair(List.of(
                file("/DCIM/100CANON/IMG_0001.cr3", 30),
                file("/DCIM/100CANON/IMG_0001.JPG", 5)));

        assertThat(result.photos()).singleElement()
                .satisfies(photo -> assertThat(photo.hasRaw()).isTrue());
    }

    @Test
    void secondJpgWithSameNameIsReported() {
        var jpeg = file("/DCIM/100CANON/IMG_0001.JPEG", 5);

        var result = PhotoPairing.pair(List.of(file("/DCIM/100CANON/IMG_0001.JPG", 5), jpeg));

        assertThat(result.photos()).hasSize(1);
        assertThat(result.unmatched()).containsExactly(jpeg);
    }

    @Test
    void photosAreSortedByNameAndSizesAreSummed() {
        var result = PhotoPairing.pair(List.of(
                file("/DCIM/100CANON/IMG_0002.JPG", 5),
                file("/DCIM/100CANON/IMG_0001.CR3", 30),
                file("/DCIM/100CANON/IMG_0001.JPG", 4)));

        assertThat(result.photos()).extracting(Photo::name).containsExactly("IMG_0001", "IMG_0002");
        assertThat(result.totalSize()).isEqualTo(39);
    }

    @Test
    void photoRejectsRawFromAnotherFolder() {
        var jpg = file("/DCIM/100CANON/IMG_0001.JPG", 5);
        var raw = file("/DCIM/101CANON/IMG_0001.CR3", 30);

        assertThatThrownBy(() -> Photo.withRaw(jpg, raw))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
