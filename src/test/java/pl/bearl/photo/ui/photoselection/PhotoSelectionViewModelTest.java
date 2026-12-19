package pl.bearl.photo.ui.photoselection;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.IntStream;
import javafx.collections.ListChangeListener;
import org.junit.jupiter.api.Test;
import pl.bearl.photo.app.port.CardScanner;
import pl.bearl.photo.app.port.PreviewImage;
import pl.bearl.photo.app.port.PreviewReader;
import pl.bearl.photo.domain.Card;
import pl.bearl.photo.domain.CardFolder;
import pl.bearl.photo.domain.Mark;
import pl.bearl.photo.domain.Orientation;
import pl.bearl.photo.domain.PhotoFile;
import pl.bearl.photo.ui.ImmediateTasks;
import pl.bearl.photo.ui.MemorySettings;

class PhotoSelectionViewModelTest {

    private static final Path FOLDER = Path.of("/media/bearl/EOS_R5/DCIM/100EOSR5");
    private static final CardFolder CARD_FOLDER = new CardFolder(FOLDER, 3, 0, Optional.empty());

    private final List<Path> thumbnailsRead = new ArrayList<>();
    private final List<Path> previewsRead = new ArrayList<>();
    private final MemorySettings settings = new MemorySettings();
    private boolean wentBack;
    private boolean wentNext;

    @Test
    void photosArePairedSortedAndSummarized() {
        var model = model(List.of(
                file("IMG_0002.JPG", 8_000_000),
                file("IMG_0001.CR3", 40_000_000),
                file("IMG_0001.JPG", 9_000_000)));

        model.load();

        assertThat(model.tiles()).extracting(tile -> tile.photo().name()).containsExactly("IMG_0001", "IMG_0002");
        assertThat(model.tiles()).extracting(PhotoTile::formatLabel).containsExactly("RAW+JPG", "JPG");
        assertThat(model.summaryProperty().get()).isEqualTo("2 zdjęcia · 57,0 MB");
        assertThat(model.selectedProperty().get()).isSameAs(model.tiles().getFirst());
    }

    @Test
    void initialMarksAreShownWithoutUndoHistory() {
        var model = model(List.of(file("IMG_0001.CR3", 1), file("IMG_0001.JPG", 1), file("IMG_0002.JPG", 1)));
        model.startWith(photos -> Map.of(photos.get(0), Mark.KEEP_RAW, photos.get(1), Mark.DELETE));

        model.load();

        assertThat(model.tiles()).extracting(PhotoTile::mark).containsExactly(Mark.KEEP_RAW, Mark.DELETE);
        assertThat(model.marksSummaryProperty().get()).contains("1");
        assertThat(model.canUndoProperty().get()).isFalse();
    }

    @Test
    void listenersOnReadOnlyListsSurviveGarbageCollection() {
        var model = model(List.of(file("IMG_0001.JPG", 1), file("IMG_0002.JPG", 1)));
        int[] changes = {0};
        model.visibleTiles().addListener((ListChangeListener<PhotoTile>) change -> changes[0]++);
        System.gc();

        model.load();

        assertThat(model.visibleTiles()).isSameAs(model.visibleTiles());
        assertThat(model.tiles()).isSameAs(model.tiles());
        assertThat(changes[0]).isPositive();
    }

    @Test
    void thumbnailIsReadFromRawWhenPresentOtherwiseFromJpg() {
        var model = model(List.of(file("IMG_0001.CR3", 1), file("IMG_0001.JPG", 1), file("IMG_0002.JPG", 1)));

        model.load();

        assertThat(thumbnailsRead).containsExactly(FOLDER.resolve("IMG_0001.CR3"), FOLDER.resolve("IMG_0002.JPG"));
        assertThat(model.tiles()).allSatisfy(tile -> assertThat(tile.thumbnail()).isPresent());
    }

    @Test
    void allThumbnailsAreLoadedInChunksAndTimeIsShown() {
        int count = PhotoSelectionViewModel.CHUNK_SIZE * 2 + 5;
        var files = IntStream.rangeClosed(1, count).mapToObj(i -> file("IMG_%04d.JPG".formatted(i), 1)).toList();
        var model = model(files);

        model.load();

        assertThat(thumbnailsRead).hasSize(count);
        assertThat(model.loadedCountProperty().get()).isEqualTo(count);
        assertThat(model.loadingProperty().get()).isFalse();
        assertThat(model.progressProperty().get()).startsWith("Miniaturki wczytane: 29 w ");
    }

    @Test
    void brokenFileDoesNotStopOtherThumbnails() {
        var model = model(List.of(file("BAD_0001.JPG", 1), file("IMG_0002.JPG", 1)));

        model.load();

        assertThat(model.tiles().get(0).failed()).isTrue();
        assertThat(model.tiles().get(1).thumbnail()).isPresent();
        assertThat(model.progressProperty().get()).endsWith(" · bez miniaturki: 1");
    }

    @Test
    void rawWithoutJpgIsReportedAsUnmatched() {
        var model = model(List.of(file("IMG_0001.JPG", 1_000_000), file("IMG_0009.CR3", 1)));

        model.load();

        assertThat(model.tiles()).hasSize(1);
        assertThat(model.unmatchedProperty().get()).isEqualTo(" · 1 plik bez pary");
    }

    @Test
    void orientationSwitchStartsFromSettingsAndSavesChanges() {
        settings.respectOrientation = false;
        var model = model(List.of());

        assertThat(model.respectOrientationProperty().get()).isFalse();
        model.respectOrientationProperty().set(true);

        assertThat(settings.respectOrientation).isTrue();
    }

    @Test
    void backStopsLoadingAndReturns() {
        var model = model(List.of(file("IMG_0001.JPG", 1)));

        model.back();
        model.load();

        assertThat(wentBack).isTrue();
        assertThat(thumbnailsRead).isEmpty();
    }

    @Test
    void deleteKeyMarksPhotoAndMovesToNext() {
        var model = model(List.of(file("IMG_0001.JPG", 1), file("IMG_0002.JPG", 1)));
        model.load();

        model.deleteKey();

        assertThat(model.tiles().get(0).mark()).isEqualTo(Mark.DELETE);
        assertThat(model.selectedProperty().get()).isSameAs(model.tiles().get(1));
        assertThat(model.marksSummaryProperty().get()).isEqualTo("do usunięcia: 1 · RAW do zachowania: 0");
        assertThat(model.canUndoProperty().get()).isTrue();
    }

    @Test
    void keepRawKeyWorksOnlyForPhotosWithRaw() {
        var model = model(List.of(file("IMG_0001.JPG", 1), file("IMG_0002.CR3", 1), file("IMG_0002.JPG", 1)));
        model.load();

        model.keepRawKey(); // IMG_0001 nie ma RAW: bez zmian i bez przejścia dalej
        assertThat(model.selectedProperty().get()).isSameAs(model.tiles().get(0));
        assertThat(model.canUndoProperty().get()).isFalse();

        model.move(1);
        model.keepRawKey();
        assertThat(model.tiles().get(1).mark()).isEqualTo(Mark.KEEP_RAW);
    }

    @Test
    void undoAndRedoRestoreMarksOnTiles() {
        var model = model(List.of(file("IMG_0001.JPG", 1), file("IMG_0002.JPG", 1)));
        model.load();
        model.deleteKey();
        model.deleteKey();

        model.undo();
        assertThat(model.tiles()).extracting(PhotoTile::mark).containsExactly(Mark.DELETE, Mark.NONE);
        model.undo();
        assertThat(model.tiles()).extracting(PhotoTile::mark).containsExactly(Mark.NONE, Mark.NONE);
        assertThat(model.canUndoProperty().get()).isFalse();

        model.redo();
        assertThat(model.tiles()).extracting(PhotoTile::mark).containsExactly(Mark.DELETE, Mark.NONE);
        assertThat(model.canRedoProperty().get()).isTrue();
    }

    @Test
    void panelButtonTogglesWithoutMovingOn() {
        var model = model(List.of(file("IMG_0001.JPG", 1), file("IMG_0002.JPG", 1)));
        model.load();

        model.toggleDelete();
        model.toggleDelete();

        assertThat(model.tiles().get(0).mark()).isEqualTo(Mark.NONE);
        assertThat(model.selectedProperty().get()).isSameAs(model.tiles().get(0));
    }

    @Test
    void moveStopsAtFirstAndLastPhoto() {
        var model = model(List.of(file("IMG_0001.JPG", 1), file("IMG_0002.JPG", 1), file("IMG_0003.JPG", 1)));
        model.load();

        model.move(-1);
        assertThat(model.selectedProperty().get()).isSameAs(model.tiles().get(0));
        model.move(10);
        assertThat(model.selectedProperty().get()).isSameAs(model.tiles().get(2));
    }

    @Test
    void outcomeDescribesWhatHappensToFiles() {
        var model = model(List.of(file("IMG_0001.CR3", 1), file("IMG_0001.JPG", 1)));
        model.load();
        PhotoTile tile = model.tiles().getFirst();

        assertThat(tile.outcome()).isEqualTo("Archiwizacja jako JPG. RAW zostanie usunięty z karty.");
        model.toggleKeepRaw();
        assertThat(tile.outcome()).isEqualTo("Archiwizacja jako RAW (CR3). JPG zostanie usunięty z karty.");
        model.toggleDelete();
        assertThat(tile.outcome()).isEqualTo("Zostanie usunięte z karty (JPG i RAW).");
    }

    @Test
    void previewOfSelectedPhotoIsReadFromRawAndNeighboursArePrefetched() {
        var model = model(fourPhotos());

        model.load();

        assertThat(new String(model.previewProperty().get().jpeg())).isEqualTo("IMG_0001.CR3");
        assertThat(previewsRead).extracting(path -> path.getFileName().toString())
                .containsExactly("IMG_0001.CR3", "IMG_0002.JPG", "IMG_0003.JPG");
    }

    @Test
    void movingToPrefetchedPhotoDoesNotReadItAgain() {
        var model = model(fourPhotos());
        model.load();
        previewsRead.clear();

        model.move(1);

        assertThat(new String(model.previewProperty().get().jpeg())).isEqualTo("IMG_0002.JPG");
        // IMG_0002 i IMG_0003 są w pamięci, doczytuje się tylko IMG_0004 (dwa dalej)
        assertThat(previewsRead).extracting(path -> path.getFileName().toString()).containsExactly("IMG_0004.JPG");
    }

    @Test
    void failedPreviewIsReported() {
        var model = model(List.of(file("BAD_0001.JPG", 1), file("IMG_0002.JPG", 1)));

        model.load();

        assertThat(model.previewProperty().get()).isNull();
        assertThat(model.previewFailedProperty().get()).isTrue();
        model.move(1);
        assertThat(model.previewFailedProperty().get()).isFalse();
    }

    @Test
    void jpgOnlyFilterHidesPhotosWithRawButCountersCoverWholeFolder() {
        var model = model(fourPhotos());
        model.load();
        model.toggleDelete(); // IMG_0001 (z RAW) zostaje oznaczone, choć filtr je ukryje

        model.filterProperty().set(PhotoFilter.JPG_ONLY);

        assertThat(model.visibleTiles()).extracting(tile -> tile.photo().name())
                .containsExactly("IMG_0002", "IMG_0003", "IMG_0004");
        assertThat(model.selectedProperty().get().photo().name()).isEqualTo("IMG_0002");
        assertThat(model.visibleSummaryProperty().get()).isEqualTo(" · widoczne: 3 z 4");
        assertThat(model.marksSummaryProperty().get()).startsWith("do usunięcia: 1");
    }

    @Test
    void hideDeletedShowsOnlyPhotosThatWillBeArchived() {
        var model = model(fourPhotos());
        model.load();
        model.deleteKey(); // IMG_0001 do usunięcia, wybór na IMG_0002

        model.hideDeletedProperty().set(true);

        assertThat(names(model.visibleTiles())).containsExactly("IMG_0002", "IMG_0003", "IMG_0004");
        assertThat(model.visibleSummaryProperty().get()).isEqualTo(" · widoczne: 3 z 4");

        model.deleteKey(); // IMG_0002 znika, wybór na następnym, bez przeskoku o dwa
        assertThat(names(model.visibleTiles())).containsExactly("IMG_0003", "IMG_0004");
        assertThat(model.selectedProperty().get().photo().name()).isEqualTo("IMG_0003");

        model.move(1);
        model.deleteKey(); // ostatnie zdjęcie znika, wybór na poprzednim
        assertThat(model.selectedProperty().get().photo().name()).isEqualTo("IMG_0003");

        model.undo();
        assertThat(names(model.visibleTiles())).containsExactly("IMG_0003", "IMG_0004");

        model.hideDeletedProperty().set(false);
        assertThat(model.visibleTiles()).hasSize(4);
        assertThat(model.visibleSummaryProperty().get()).isEmpty();
        assertThat(model.marksSummaryProperty().get()).startsWith("do usunięcia: 2");
    }

    @Test
    void keepRawForVisibleSkipsPhotosMarkedForDeletion() {
        var model = model(List.of(file("IMG_0001.CR3", 1), file("IMG_0001.JPG", 1),
                file("IMG_0002.CR3", 1), file("IMG_0002.JPG", 1)));
        model.load();
        model.deleteKey();

        model.toggleKeepRawVisible();

        assertThat(model.tiles()).extracting(PhotoTile::mark).containsExactly(Mark.DELETE, Mark.KEEP_RAW);
    }

    @Test
    void shiftClickSelectsRangeAndCtrlClickAddsOrRemoves() {
        var model = model(fourPhotos());
        model.load();
        var tiles = model.tiles();

        model.select(tiles.get(1));
        model.selectRange(tiles.get(3));
        assertThat(names(List.copyOf(model.selection()))).containsExactlyInAnyOrder("IMG_0002", "IMG_0003", "IMG_0004");
        assertThat(model.selectedProperty().get()).isSameAs(tiles.get(3));
        assertThat(model.selectionStateProperty().get().count()).isEqualTo(3);

        model.selectRange(tiles.get(0)); // zakres liczy się od tego samego początku
        assertThat(names(List.copyOf(model.selection()))).containsExactlyInAnyOrder("IMG_0001", "IMG_0002");

        model.toggleInSelection(tiles.get(3));
        assertThat(model.selection()).hasSize(3).contains(tiles.get(3));
        model.toggleInSelection(tiles.get(0));
        assertThat(model.selection()).containsExactlyInAnyOrder(tiles.get(1), tiles.get(3));

        model.move(1); // strzałka wraca do jednego zdjęcia
        assertThat(model.selection()).hasSize(1);
    }

    @Test
    void marksApplyToWholeSelectionWithoutMovingOn() {
        var model = model(fourPhotos());
        model.load();
        var tiles = model.tiles();
        model.select(tiles.get(0));
        model.extend(1);
        model.extend(1);

        model.deleteKey();
        assertThat(tiles).extracting(PhotoTile::mark)
                .containsExactly(Mark.DELETE, Mark.DELETE, Mark.DELETE, Mark.NONE);
        assertThat(model.selection()).hasSize(3);
        assertThat(model.selectionStateProperty().get().mark()).isEqualTo(Mark.DELETE);

        model.ignoreKey();
        assertThat(tiles).extracting(PhotoTile::mark)
                .containsExactly(Mark.IGNORE, Mark.IGNORE, Mark.IGNORE, Mark.NONE);
        assertThat(model.marksSummaryProperty().get()).isEqualTo("do usunięcia: 0 · RAW do zachowania: 0 · ignorowane: 3");

        model.undo();
        assertThat(tiles.get(0).mark()).isEqualTo(Mark.DELETE);

        model.hideDeletedProperty().set(true);
        assertThat(names(model.visibleTiles())).containsExactly("IMG_0004");
        assertThat(model.selection()).containsExactly(tiles.get(3));
    }

    @Test
    void singleIgnoreMovesToNextPhoto() {
        var model = model(fourPhotos());
        model.load();

        model.ignoreKey();

        assertThat(model.tiles().get(0).mark()).isEqualTo(Mark.IGNORE);
        assertThat(model.selectedProperty().get()).isSameAs(model.tiles().get(1));
    }

    private static List<String> names(List<PhotoTile> tiles) {
        return tiles.stream().map(tile -> tile.photo().name()).toList();
    }

    @Test
    void bulkDeleteWorksOnVisiblePhotosAndUndoesAsOneAction() {
        var model = model(fourPhotos());
        model.load();
        model.filterProperty().set(PhotoFilter.JPG_ONLY);

        model.toggleDeleteVisible();
        assertThat(model.tiles()).extracting(PhotoTile::mark)
                .containsExactly(Mark.NONE, Mark.DELETE, Mark.DELETE, Mark.DELETE);

        model.undo();
        assertThat(model.tiles()).extracting(PhotoTile::mark).containsOnly(Mark.NONE);
        assertThat(model.canUndoProperty().get()).isFalse();
    }

    @Test
    void arrowsMoveOnlyThroughVisiblePhotos() {
        var model = model(fourPhotos());
        model.load();
        model.filterProperty().set(PhotoFilter.JPG_ONLY);

        model.move(-5);

        assertThat(model.selectedProperty().get().photo().name()).isEqualTo("IMG_0002");
    }

    @Test
    void nextGoesToPlanOnlyWithPhotos() {
        var empty = model(List.of());
        empty.load();
        empty.next();
        assertThat(wentNext).isFalse();

        var model = model(fourPhotos());
        model.load();
        model.next();
        assertThat(wentNext).isTrue();
        assertThat(model.photos()).hasSize(4);
        assertThat(model.thumbnailOf(model.photos().getFirst())).isPresent();
    }

    private static List<PhotoFile> fourPhotos() {
        return List.of(file("IMG_0001.CR3", 1), file("IMG_0001.JPG", 1), file("IMG_0002.JPG", 1),
                file("IMG_0003.JPG", 1), file("IMG_0004.JPG", 1));
    }

    private PhotoSelectionViewModel model(List<PhotoFile> files) {
        CardScanner scanner = new CardScanner() {
            @Override
            public List<Card> findCards() {
                return List.of();
            }

            @Override
            public List<CardFolder> listFolders(Card card) {
                return List.of();
            }

            @Override
            public List<PhotoFile> listPhotoFiles(CardFolder folder) {
                return files;
            }
        };
        PreviewReader previews = new PreviewReader() {
            @Override
            public PreviewImage thumbnail(Path file) throws IOException {
                thumbnailsRead.add(file);
                if (file.getFileName().toString().startsWith("BAD")) {
                    throw new IOException("uszkodzony plik");
                }
                return new PreviewImage(new byte[] {1}, Orientation.ROTATE_90_CW);
            }

            @Override
            public PreviewImage preview(Path file) throws IOException {
                previewsRead.add(file);
                if (file.getFileName().toString().startsWith("BAD")) {
                    throw new IOException("uszkodzony plik");
                }
                return new PreviewImage(file.getFileName().toString().getBytes(), Orientation.NORMAL);
            }
        };
        return new PhotoSelectionViewModel(CARD_FOLDER, scanner, previews, new ImmediateTasks(), settings,
                () -> wentBack = true, () -> wentNext = true);
    }

    private static PhotoFile file(String name, long size) {
        return PhotoFile.of(FOLDER.resolve(name), size, Instant.EPOCH).orElseThrow();
    }
}
