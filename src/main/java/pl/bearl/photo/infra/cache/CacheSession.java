package pl.bearl.photo.infra.cache;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Clock;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;
import pl.bearl.photo.app.port.PreviewImage;
import pl.bearl.photo.domain.Orientation;

/**
 * Folder pamięci podręcznej jednego procesu zgrywania, np.
 * {@code /var/tmp/bearlphoto/20261216-073800-1a2b3c4d/}.
 *
 * <p>Każdy obraz to osobny plik JPEG. Nazwa pliku zawiera wszystko, czego
 * potrzeba, żeby go znaleźć i odczytać bez dodatkowego indeksu:
 * {@code IMG_0001.CR3_52428800_1733130000000.preview.6.jpg} =
 * nazwa zdjęcia, rozmiar, czas zmiany pliku (zmieniony plik nie dostanie
 * starego podglądu), rodzaj obrazu i orientacja z EXIF.
 */
public final class CacheSession {

    private static final DateTimeFormatter ID_TIME = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").withZone(ZoneOffset.UTC);

    private final Path folder;

    private CacheSession(Path folder) {
        this.folder = folder;
    }

    /** Zakłada nowy folder procesu w {@code root}. */
    public static CacheSession create(Path root, Clock clock) throws IOException {
        String id = ID_TIME.format(clock.instant()) + "-" + UUID.randomUUID().toString().substring(0, 8);
        return new CacheSession(Files.createDirectories(root.resolve(id)));
    }

    /** Otwiera istniejący folder procesu, np. przy wznowieniu zapisanego planu; tworzy go, jeśli system go usunął. */
    public static CacheSession open(Path folder) throws IOException {
        return new CacheSession(Files.createDirectories(folder));
    }

    public Path folder() {
        return folder;
    }

    /** Rodzaj obrazu w pamięci podręcznej. */
    public enum Kind {
        THUMBNAIL("thumb"),
        PREVIEW("preview");

        private final String suffix;

        Kind(String suffix) {
            this.suffix = suffix;
        }
    }

    /** Obraz zapisany wcześniej dla tego klucza, jeśli jest. */
    public Optional<PreviewImage> find(CacheKey key, Kind kind) throws IOException {
        String prefix = key.fileNamePrefix() + "." + kind.suffix + ".";
        try (DirectoryStream<Path> matches = Files.newDirectoryStream(folder, glob(prefix) + "*.jpg")) {
            for (Path match : matches) {
                String name = match.getFileName().toString();
                String orientation = name.substring(prefix.length(), name.length() - ".jpg".length());
                return Optional.of(new PreviewImage(Files.readAllBytes(match), Orientation.fromExif(Integer.parseInt(orientation))));
            }
        }
        return Optional.empty();
    }

    /** Zapisuje obraz; najpierw do pliku tymczasowego, żeby przerwany zapis nie zostawił uszkodzonego JPEG. */
    public void store(CacheKey key, Kind kind, PreviewImage image) throws IOException {
        String name = key.fileNamePrefix() + "." + kind.suffix + "." + image.orientation().exifValue() + ".jpg";
        Path temp = Files.createTempFile(folder, "zapis-", ".part");
        Files.write(temp, image.jpeg());
        Files.move(temp, folder.resolve(name), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }

    /** Usuwa folder procesu wraz z zawartością, np. po zakończeniu planu. */
    public void delete() {
        deleteRecursively(folder);
    }

    static void deleteRecursively(Path folder) {
        if (!Files.exists(folder)) {
            return;
        }
        try (Stream<Path> paths = Files.walk(folder)) {
            for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(path);
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Nie można usunąć " + folder, e);
        }
    }

    /** Zamienia znaki specjalne wzorca glob na zwykłe znaki. */
    private static String glob(String text) {
        return text.replaceAll("([*?\\[\\]{}\\\\])", "\\\\$1");
    }
}
