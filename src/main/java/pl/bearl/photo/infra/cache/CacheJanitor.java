package pl.bearl.photo.infra.cache;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.System.Logger.Level;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/**
 * Sprzątanie pamięci podręcznej, wykonywane przy każdym uruchomieniu, niezależnie
 * od sprzątania systemowego:
 * <ol>
 *   <li>usuwa foldery procesów nieużywane dłużej niż 7 dni (np. po awarii albo porzuconym planie),</li>
 *   <li>gdy całość przekracza 5 GB, usuwa najdawniej używane foldery aż do zejścia poniżej limitu.</li>
 * </ol>
 * Folder bieżącego procesu nigdy nie jest usuwany.
 */
public final class CacheJanitor {

    public static final Duration MAX_AGE = Duration.ofDays(7);
    public static final long MAX_TOTAL_BYTES = 5L * 1000 * 1000 * 1000;

    private static final System.Logger LOG = System.getLogger(CacheJanitor.class.getName());

    private final Path root;
    private final Clock clock;
    private final Duration maxAge;
    private final long maxTotalBytes;

    public CacheJanitor(Path root, Clock clock) {
        this(root, clock, MAX_AGE, MAX_TOTAL_BYTES);
    }

    CacheJanitor(Path root, Clock clock, Duration maxAge, long maxTotalBytes) {
        this.root = root;
        this.clock = clock;
        this.maxAge = maxAge;
        this.maxTotalBytes = maxTotalBytes;
    }

    /** Sprząta wszystko poza folderem {@code current}. */
    public void clean(Path current) {
        List<SessionFolder> folders = new ArrayList<>(sessionFolders(current));
        Instant oldestAllowed = clock.instant().minus(maxAge);

        folders.removeIf(folder -> {
            if (folder.lastUsed().isBefore(oldestAllowed)) {
                remove(folder, "starszy niż " + maxAge.toDays() + " dni");
                return true;
            }
            return false;
        });

        long total = folders.stream().mapToLong(SessionFolder::size).sum() + sizeOf(current);
        folders.sort(Comparator.comparing(SessionFolder::lastUsed));
        for (SessionFolder folder : folders) {
            if (total <= maxTotalBytes) {
                break;
            }
            remove(folder, "przekroczony limit rozmiaru");
            total -= folder.size();
        }
    }

    private record SessionFolder(Path path, Instant lastUsed, long size) {
    }

    private List<SessionFolder> sessionFolders(Path current) {
        if (!Files.isDirectory(root)) {
            return List.of();
        }
        try (Stream<Path> entries = Files.list(root)) {
            return entries.filter(Files::isDirectory)
                    .filter(path -> !path.equals(current))
                    .map(path -> new SessionFolder(path, lastUsed(path), sizeOf(path)))
                    .toList();
        } catch (IOException e) {
            throw new UncheckedIOException("Nie można odczytać " + root, e);
        }
    }

    /** Ostatnie użycie folderu: najpóźniejsza zmiana folderu lub któregoś z jego plików. */
    private static Instant lastUsed(Path folder) {
        try (Stream<Path> paths = Files.walk(folder)) {
            return paths.map(CacheJanitor::modified).max(Comparator.naturalOrder()).orElse(Instant.EPOCH);
        } catch (IOException e) {
            return Instant.EPOCH;
        }
    }

    private static Instant modified(Path path) {
        try {
            return Files.getLastModifiedTime(path).toInstant();
        } catch (IOException e) {
            return Instant.EPOCH;
        }
    }

    private static long sizeOf(Path folder) {
        if (folder == null || !Files.isDirectory(folder)) {
            return 0;
        }
        try (Stream<Path> paths = Files.walk(folder)) {
            return paths.filter(Files::isRegularFile).mapToLong(CacheJanitor::fileSize).sum();
        } catch (IOException e) {
            return 0;
        }
    }

    private static long fileSize(Path file) {
        try {
            return Files.readAttributes(file, BasicFileAttributes.class).size();
        } catch (IOException e) {
            return 0;
        }
    }

    private static void remove(SessionFolder folder, String reason) {
        LOG.log(Level.INFO, "Usuwam pamięć podręczną {0} ({1})", folder.path(), reason);
        CacheSession.deleteRecursively(folder.path());
    }
}
