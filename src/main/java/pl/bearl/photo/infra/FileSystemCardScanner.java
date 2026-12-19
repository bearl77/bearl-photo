package pl.bearl.photo.infra;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.System.Logger.Level;
import java.nio.file.FileStore;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import pl.bearl.photo.app.UserText;
import pl.bearl.photo.app.LocalizedIOException;
import pl.bearl.photo.app.port.CardScanner;
import pl.bearl.photo.domain.Card;
import pl.bearl.photo.domain.CardFolder;
import pl.bearl.photo.domain.DateRange;
import pl.bearl.photo.domain.PairingResult;
import pl.bearl.photo.domain.Photo;
import pl.bearl.photo.domain.PhotoFile;
import pl.bearl.photo.domain.PhotoPairing;

/**
 * Wyszukuje karty i foldery ze zdjęciami bezpośrednio w systemie plików.
 *
 * <p>Pokazuje tylko foldery o nazwach zgodnych ze standardem aparatów (DCF):
 * trzy cyfry i pięć znaków, np. {@code 100CANON}. Foldery pomocnicze aparatu,
 * np. {@code CANONMSC}, są pomijane.
 */
public final class FileSystemCardScanner implements CardScanner {

    private static final System.Logger LOG = System.getLogger(FileSystemCardScanner.class.getName());
    private static final Pattern DCF_FOLDER = Pattern.compile("\\d{3}[A-Za-z0-9_]{5}");

    private final MountRoots mountRoots;
    private final ZoneId zone;

    public FileSystemCardScanner(MountRoots mountRoots, ZoneId zone) {
        this.mountRoots = mountRoots;
        this.zone = zone;
    }

    @Override
    public List<Card> findCards() {
        List<Path> candidates = new ArrayList<>(mountRoots.drives());
        for (Path parent : mountRoots.parents()) {
            candidates.addAll(subdirectories(parent));
        }
        return candidates.stream()
                .filter(root -> Files.isDirectory(root.resolve("DCIM")))
                .map(FileSystemCardScanner::toCard)
                .sorted(Comparator.comparing(Card::label))
                .toList();
    }

    @Override
    public List<CardFolder> listFolders(Card card) {
        return subdirectories(card.dcim()).stream()
                .filter(dir -> DCF_FOLDER.matcher(dir.getFileName().toString()).matches())
                .map(this::toCardFolder)
                .sorted(Comparator.comparing(CardFolder::name))
                .toList();
    }

    @Override
    public List<PhotoFile> listPhotoFiles(CardFolder folder) {
        return photoFilesIn(folder.path());
    }

    private CardFolder toCardFolder(Path dir) {
        PairingResult pairing = PhotoPairing.pair(photoFilesIn(dir));
        Optional<DateRange> dates = Optional.empty();
        for (Photo photo : pairing.photos()) {
            LocalDate day = LocalDate.ofInstant(photo.jpg().lastModified(), zone);
            dates = Optional.of(dates.map(range -> range.including(day)).orElse(DateRange.of(day)));
        }
        return new CardFolder(dir, pairing.photos().size(), pairing.totalSize(), dates);
    }

    private static Card toCard(Path root) {
        try {
            FileStore store = Files.getFileStore(root);
            long total = store.getTotalSpace();
            return new Card(root, labelOf(root), total, total - store.getUnallocatedSpace());
        } catch (IOException e) {
            LOG.log(Level.WARNING, "Nie można odczytać pojemności " + root, e);
            return new Card(root, labelOf(root), 0, 0);
        }
    }

    private static List<PhotoFile> photoFilesIn(Path dir) {
        try (Stream<Path> entries = Files.list(dir)) {
            return entries.filter(Files::isRegularFile)
                    .map(FileSystemCardScanner::toPhotoFile)
                    .flatMap(Optional::stream)
                    .toList();
        } catch (IOException e) {
            throw new UncheckedIOException(new LocalizedIOException(UserText.of("problem.card.folderUnreadable", dir), e));
        }
    }

    private static Optional<PhotoFile> toPhotoFile(Path file) {
        try {
            var attributes = Files.readAttributes(file, BasicFileAttributes.class);
            return PhotoFile.of(file, attributes.size(), attributes.lastModifiedTime().toInstant());
        } catch (IOException e) {
            throw new UncheckedIOException(new LocalizedIOException(UserText.of("problem.card.fileUnreadable", file), e));
        }
    }

    /** Podkatalogi; katalog nieistniejący lub nieczytelny daje pustą listę (np. brak /run/media). */
    private static List<Path> subdirectories(Path dir) {
        if (!Files.isDirectory(dir)) {
            return List.of();
        }
        try (Stream<Path> entries = Files.list(dir)) {
            return entries.filter(Files::isDirectory).toList();
        } catch (IOException e) {
            LOG.log(Level.WARNING, "Pomijam nieczytelny katalog " + dir, e);
            return List.of();
        }
    }

    private static String labelOf(Path root) {
        Path name = root.getFileName();
        return name != null ? name.toString() : root.toString();
    }
}
