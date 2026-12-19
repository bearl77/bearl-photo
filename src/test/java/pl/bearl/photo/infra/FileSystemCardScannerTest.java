package pl.bearl.photo.infra;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import pl.bearl.photo.domain.Card;
import pl.bearl.photo.domain.CardFolder;
import pl.bearl.photo.domain.DateRange;
import pl.bearl.photo.domain.PhotoFile;

/** Testy na „sztucznej karcie” zbudowanej w katalogu tymczasowym. */
class FileSystemCardScannerTest {

    @TempDir
    Path media;

    private FileSystemCardScanner scanner;

    @BeforeEach
    void setUp() {
        scanner = new FileSystemCardScanner(new MountRoots(List.of(media), List.of()), ZoneOffset.UTC);
    }

    @Test
    void findsOnlyMediaWithDcimFolder() throws IOException {
        createFiles("EOS_DIGITAL/DCIM/100CANON/IMG_0001.JPG");
        Files.createDirectories(media.resolve("BACKUP_DISK/Dokumenty"));

        assertThat(scanner.findCards()).extracting(Card::label).containsExactly("EOS_DIGITAL");
    }

    @Test
    void missingMountParentGivesNoCards() {
        var noMedia = new FileSystemCardScanner(new MountRoots(List.of(media.resolve("brak")), List.of()), ZoneOffset.UTC);

        assertThat(noMedia.findCards()).isEmpty();
    }

    @Test
    void listsCameraFoldersWithPhotoCountsAndSkipsHelperFolders() throws IOException {
        createFiles(
                "EOS_DIGITAL/DCIM/100CANON/IMG_0001.CR3",
                "EOS_DIGITAL/DCIM/100CANON/IMG_0001.JPG",
                "EOS_DIGITAL/DCIM/100CANON/IMG_0002.JPG",
                "EOS_DIGITAL/DCIM/100CANON/MVI_0003.MP4",
                "EOS_DIGITAL/DCIM/101CANON/IMG_0004.JPG",
                "EOS_DIGITAL/DCIM/CANONMSC/M0001.CTG");

        var folders = scanner.listFolders(onlyCard());

        assertThat(folders).extracting(CardFolder::name, CardFolder::photoCount)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple("100CANON", 2),
                        org.assertj.core.groups.Tuple.tuple("101CANON", 1));
    }

    @Test
    void listsOnlyPhotoFilesFromFolder() throws IOException {
        createFiles(
                "EOS_DIGITAL/DCIM/100CANON/IMG_0001.CR3",
                "EOS_DIGITAL/DCIM/100CANON/IMG_0001.JPG",
                "EOS_DIGITAL/DCIM/100CANON/MVI_0002.MOV",
                "EOS_DIGITAL/DCIM/100CANON/MVI_0002.THM");

        var folder = scanner.listFolders(onlyCard()).getFirst();

        assertThat(scanner.listPhotoFiles(folder))
                .extracting(file -> file.path().getFileName().toString())
                .containsExactlyInAnyOrder("IMG_0001.CR3", "IMG_0001.JPG");
    }

    @Test
    void photoFileHasRealSize() throws IOException {
        createFiles("EOS_DIGITAL/DCIM/100CANON/IMG_0001.JPG");
        Files.write(media.resolve("EOS_DIGITAL/DCIM/100CANON/IMG_0001.JPG"), new byte[123]);

        var folder = scanner.listFolders(onlyCard()).getFirst();

        assertThat(scanner.listPhotoFiles(folder)).extracting(PhotoFile::size).containsExactly(123L);
    }

    @Test
    void folderHasTotalSizeOfPhotosAndRangeOfTheirDates() throws IOException {
        writeFile("EOS_DIGITAL/DCIM/100CANON/IMG_0001.CR3", 300, "2026-12-02T10:00:00Z");
        writeFile("EOS_DIGITAL/DCIM/100CANON/IMG_0001.JPG", 50, "2026-12-02T10:00:00Z");
        writeFile("EOS_DIGITAL/DCIM/100CANON/IMG_0002.JPG", 40, "2026-12-08T18:30:00Z");
        writeFile("EOS_DIGITAL/DCIM/100CANON/MVI_0003.MP4", 9000, "2026-12-20T09:00:00Z");

        var folder = scanner.listFolders(onlyCard()).getFirst();

        assertThat(folder.totalSize()).isEqualTo(390);
        assertThat(folder.dates()).contains(
                new DateRange(LocalDate.of(2026, 12, 2), LocalDate.of(2026, 12, 8)));
    }

    @Test
    void cardKnowsItsCapacity() throws IOException {
        createFiles("EOS_DIGITAL/DCIM/100CANON/IMG_0001.JPG");

        assertThat(onlyCard().totalSpace()).isPositive();
    }

    private void writeFile(String relative, int size, String modified) throws IOException {
        Path file = media.resolve(relative);
        Files.createDirectories(file.getParent());
        Files.write(file, new byte[size]);
        Files.setLastModifiedTime(file, FileTime.from(Instant.parse(modified)));
    }

    private Card onlyCard() {
        return scanner.findCards().getFirst();
    }

    private void createFiles(String... relativePaths) throws IOException {
        for (String relative : relativePaths) {
            Path file = media.resolve(relative);
            Files.createDirectories(file.getParent());
            Files.createFile(file);
        }
    }
}
