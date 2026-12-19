package pl.bearl.photo.infra.cache;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import pl.bearl.photo.app.port.PreviewImage;
import pl.bearl.photo.app.port.PreviewReader;
import pl.bearl.photo.domain.Orientation;

class CachedPreviewReaderTest {

    @TempDir
    Path card;

    @TempDir
    Path cacheRoot;

    private final CountingReader source = new CountingReader();
    private CachedPreviewReader reader;
    private Path photo;

    @BeforeEach
    void setUp() throws IOException {
        var clock = Clock.fixed(Instant.parse("2026-12-16T07:00:00Z"), ZoneOffset.UTC);
        reader = new CachedPreviewReader(source, CacheSession.create(cacheRoot, clock));
        photo = Files.write(card.resolve("IMG_0001.CR3"), new byte[100]);
    }

    @Test
    void cardIsReadOnlyOnceForTheSameFile() throws IOException {
        reader.preview(photo);
        reader.preview(photo);
        reader.preview(photo);

        assertThat(source.previews).isEqualTo(1);
    }

    @Test
    void cachedImageHasSameBytesAndOrientation() throws IOException {
        PreviewImage first = reader.preview(photo);
        PreviewImage second = reader.preview(photo);

        assertThat(second.jpeg()).isEqualTo(first.jpeg());
        assertThat(second.orientation()).isEqualTo(Orientation.ROTATE_270_CW);
    }

    @Test
    void thumbnailAndPreviewAreCachedSeparately() throws IOException {
        reader.thumbnail(photo);
        reader.preview(photo);
        reader.thumbnail(photo);

        assertThat(source.thumbnails).isEqualTo(1);
        assertThat(source.previews).isEqualTo(1);
    }

    @Test
    void changedFileIsReadAgain() throws IOException {
        reader.preview(photo);
        Files.setLastModifiedTime(photo, FileTime.from(Instant.parse("2026-12-20T10:00:00Z")));

        reader.preview(photo);

        assertThat(source.previews).isEqualTo(2);
    }

    /** Udaje czytnik karty i liczy, ile razy go użyto. */
    private static final class CountingReader implements PreviewReader {
        int thumbnails;
        int previews;

        @Override
        public PreviewImage thumbnail(Path file) {
            thumbnails++;
            return new PreviewImage(new byte[] {(byte) 0xFF, (byte) 0xD8, 1}, Orientation.ROTATE_270_CW);
        }

        @Override
        public PreviewImage preview(Path file) {
            previews++;
            return new PreviewImage(new byte[] {(byte) 0xFF, (byte) 0xD8, 2}, Orientation.ROTATE_270_CW);
        }
    }
}
