package pl.bearl.photo.infra.cache;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CacheJanitorTest {

    private static final Instant NOW = Instant.parse("2026-12-16T07:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    @TempDir
    Path root;

    @Test
    void foldersUnusedForMoreThanSevenDaysAreRemoved() throws IOException {
        Path old = session("stary", 10, NOW.minus(Duration.ofDays(8)));
        Path recent = session("swiezy", 10, NOW.minus(Duration.ofDays(2)));

        new CacheJanitor(root, CLOCK).clean(null);

        assertThat(old).doesNotExist();
        assertThat(recent).exists();
    }

    @Test
    void currentFolderIsNeverRemovedEvenIfOld() throws IOException {
        Path current = session("biezacy", 10, NOW.minus(Duration.ofDays(30)));

        new CacheJanitor(root, CLOCK).clean(current);

        assertThat(current).exists();
    }

    @Test
    void overSizeLimitOldestFoldersGoFirst() throws IOException {
        Path oldest = session("a", 400, NOW.minus(Duration.ofDays(3)));
        Path middle = session("b", 400, NOW.minus(Duration.ofDays(2)));
        Path newest = session("c", 400, NOW.minus(Duration.ofDays(1)));

        new CacheJanitor(root, CLOCK, CacheJanitor.MAX_AGE, 900).clean(null);

        assertThat(oldest).doesNotExist();
        assertThat(middle).exists();
        assertThat(newest).exists();
    }

    @Test
    void currentFolderCountsTowardsLimitButStays() throws IOException {
        Path other = session("inny", 400, NOW.minus(Duration.ofDays(1)));
        Path current = session("biezacy", 800, NOW.minus(Duration.ofDays(5)));

        new CacheJanitor(root, CLOCK, CacheJanitor.MAX_AGE, 900).clean(current);

        assertThat(other).doesNotExist();
        assertThat(current).exists();
    }

    @Test
    void missingRootIsNotAnError() {
        new CacheJanitor(root.resolve("brak"), CLOCK).clean(null);
    }

    private Path session(String name, int bytes, Instant lastUsed) throws IOException {
        Path folder = Files.createDirectories(root.resolve(name));
        Path file = Files.write(folder.resolve("IMG_0001.JPG_1_1.preview.1.jpg"), new byte[bytes]);
        Files.setLastModifiedTime(file, FileTime.from(lastUsed));
        Files.setLastModifiedTime(folder, FileTime.from(lastUsed));
        return folder;
    }
}
