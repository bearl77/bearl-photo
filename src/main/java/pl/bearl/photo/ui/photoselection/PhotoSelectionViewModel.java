package pl.bearl.photo.ui.photoselection;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Collectors;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.IntegerProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyIntegerProperty;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.ObservableSet;
import javafx.collections.SetChangeListener;
import javafx.collections.transformation.FilteredList;
import pl.bearl.photo.app.UserText;
import pl.bearl.photo.app.command.Command;
import pl.bearl.photo.app.command.CommandHistory;
import pl.bearl.photo.app.marking.SetMarks;
import pl.bearl.photo.app.port.BackgroundTasks;
import pl.bearl.photo.app.port.CardScanner;
import pl.bearl.photo.app.port.PreviewImage;
import pl.bearl.photo.app.port.PreviewReader;
import pl.bearl.photo.app.port.Settings;
import pl.bearl.photo.domain.CardFolder;
import pl.bearl.photo.domain.Mark;
import pl.bearl.photo.domain.Marks;
import pl.bearl.photo.domain.PairingResult;
import pl.bearl.photo.domain.Photo;
import pl.bearl.photo.domain.PhotoPairing;
import pl.bearl.photo.ui.Formats;
import pl.bearl.photo.ui.LocalizedText;
import pl.bearl.photo.ui.Messages;

/**
 * Stan i akcje ekranu E3 (selekcja zdjęć): lista zdjęć folderu, miniaturki
 * wczytywane w tle porcjami, wybór zdjęcia, przełącznik orientacji oraz
 * oznaczanie (X, R) z historią do cofania i ponawiania (Ctrl+Z, Ctrl+Y)
 * oraz podgląd wybranego zdjęcia z wyprzedzaniem sąsiednich.
 *
 * <p>Miniaturki czytamy po kolei, porcja po porcji, a nie wszystkie naraz:
 * karta najszybciej oddaje dane czytane jednym strumieniem, a po każdej
 * porcji siatka od razu pokazuje to, co już jest.
 */
public final class PhotoSelectionViewModel {

    /** Liczba miniaturek czytanych w jednym zadaniu w tle. */
    static final int CHUNK_SIZE = 12;
    /** Ile podglądów trzymamy w pamięci (ok. 250 KB każdy). */
    static final int PREVIEW_MEMORY = 24;
    /** Sąsiedzi wybranego zdjęcia, których podgląd wczytujemy z wyprzedzeniem. */
    private static final int[] PREFETCH_OFFSETS = {1, 2, -1};

    private static final System.Logger LOG = System.getLogger(PhotoSelectionViewModel.class.getName());

    private final CardFolder folder;
    private final CardScanner scanner;
    private final PreviewReader previews;
    private final BackgroundTasks tasks;
    private final Runnable onBack;
    private final Runnable onNext;

    private final ObservableList<PhotoTile> tiles = FXCollections.observableArrayList();
    /** Widok tylko do odczytu trzymany w polu: słuchacze dodani do niego żyją tak długo jak model. */
    private final ObservableList<PhotoTile> tilesView = FXCollections.unmodifiableObservableList(tiles);
    private final FilteredList<PhotoTile> visibleTiles = new FilteredList<>(tiles);
    /** Widok tylko do odczytu trzymany w polu: słuchacze dodani do niego żyją tak długo jak model. */
    private final ObservableList<PhotoTile> visibleTilesView = FXCollections.unmodifiableObservableList(visibleTiles);
    private final ObjectProperty<PhotoFilter> filter = new SimpleObjectProperty<>(PhotoFilter.ALL);
    /** „Ukryj usuwane”: niezależnie od filtra chowa zdjęcia oznaczone do usunięcia. */
    private final BooleanProperty hideDeleted = new SimpleBooleanProperty();
    /** Bieżące zdjęcie: podgląd, panel i strzałki. Zawsze należy do zaznaczenia. */
    private final ObjectProperty<PhotoTile> selected = new SimpleObjectProperty<>();
    /** Zaznaczone zdjęcia (Shift+klik, Ctrl+klik, Shift+strzałki); X, R i I działają na nie wszystkie. */
    private final ObservableSet<PhotoTile> selection = FXCollections.observableSet(new LinkedHashSet<>());
    /** Widok tylko do odczytu trzymany w polu: słuchacze dodani do niego żyją tak długo jak model. */
    private final ObservableSet<PhotoTile> selectionView = FXCollections.unmodifiableObservableSet(selection);
    private final ObjectProperty<SelectionState> selectionState = new SimpleObjectProperty<>(SelectionState.NONE);
    /** Początek zakresu dla Shift+klik i Shift+strzałek. */
    private PhotoTile anchor;
    /** Ustawiane, gdy zmiana bieżącego zdjęcia rozszerza zaznaczenie zamiast je zastępować. */
    private boolean keepSelection;
    private final BooleanProperty respectOrientation = new SimpleBooleanProperty();
    private final LocalizedText summary = new LocalizedText();
    private final LocalizedText progress = new LocalizedText();
    private final BooleanProperty loading = new SimpleBooleanProperty();
    private final IntegerProperty loadedCount = new SimpleIntegerProperty();
    private final LocalizedText marksSummary = new LocalizedText();
    private final LocalizedText unmatched = new LocalizedText();
    private final LocalizedText visibleSummary = new LocalizedText();
    private final BooleanProperty canUndo = new SimpleBooleanProperty();
    private final BooleanProperty canRedo = new SimpleBooleanProperty();

    private final ObjectProperty<PreviewImage> preview = new SimpleObjectProperty<>();
    private final BooleanProperty previewFailed = new SimpleBooleanProperty();
    /** Ostatnio używane podglądy (kolejność dostępu: najstarszy wypada pierwszy). */
    private final Map<PhotoTile, PreviewImage> previewCache = new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<PhotoTile, PreviewImage> eldest) {
            return size() > PREVIEW_MEMORY;
        }
    };
    /** Podglądy w trakcie odczytu i kto na nie czeka; ten sam plik nie jest czytany dwa razy naraz. */
    private final Map<PhotoTile, List<Consumer<Optional<PreviewImage>>>> previewsInFlight = new HashMap<>();
    /** Rośnie przy każdej zmianie wyboru; stare wyprzedzanie sprawdza go i się zatrzymuje. */
    private int previewGeneration;
    private long selectedAtNanos = System.nanoTime();

    private final Marks marks = new Marks();
    private final CommandHistory history = new CommandHistory();
    private Map<Photo, PhotoTile> tilesByPhoto = Map.of();
    /** Oznaczenia początkowe (np. z wczytanego planu), nakładane po odczycie listy zdjęć. */
    private Function<List<Photo>, Map<Photo, Mark>> initialMarks = photos -> Map.of();

    private boolean closed;
    private int failedCount;
    private long loadStart;

    public PhotoSelectionViewModel(CardFolder folder, CardScanner scanner, PreviewReader previews,
            BackgroundTasks tasks, Settings settings, Runnable onBack, Runnable onNext) {
        this.folder = Objects.requireNonNull(folder);
        this.scanner = Objects.requireNonNull(scanner);
        this.previews = Objects.requireNonNull(previews);
        this.tasks = Objects.requireNonNull(tasks);
        this.onBack = Objects.requireNonNull(onBack);
        this.onNext = Objects.requireNonNull(onNext);

        respectOrientation.set(settings.respectOrientation());
        respectOrientation.addListener((obs, oldValue, newValue) -> settings.setRespectOrientation(newValue));
        marks.addListener(this::showMarks);
        updateMarksSummary();
        selected.addListener((obs, oldTile, newTile) -> {
            if (!keepSelection) {
                anchor = newTile;
                if (newTile == null) {
                    selection.clear();
                } else {
                    selection.retainAll(Set.of(newTile));
                    selection.add(newTile);
                }
            }
            showPreview(newTile);
        });
        selection.addListener((SetChangeListener<PhotoTile>) change -> updateSelectionState());
        filter.addListener((obs, oldFilter, newFilter) -> applyFilter());
        hideDeleted.addListener((obs, oldValue, newValue) -> applyFilter());
    }

    /**
     * Oznaczenia, które pojawią się po odczycie listy zdjęć, np. odtworzone z zapisanego planu.
     * Nie trafiają do historii zmian, więc „Cofnij” ich nie zdejmuje. Wywołać przed {@link #load()}.
     */
    public void startWith(Function<List<Photo>, Map<Photo, Mark>> marksForPhotos) {
        initialMarks = Objects.requireNonNull(marksForPhotos);
    }

    /** Czyta listę zdjęć folderu, a potem w tle ich miniaturki. */
    public void load() {
        loading.set(true);
        progress.setLocalized(() -> Messages.get("photoSelection.readingFolder"));
        tasks.run(() -> PhotoPairing.pair(scanner.listPhotoFiles(folder)), this::showPhotos, this::showError);
    }

    /** Wraca do wyboru karty i przerywa wczytywanie miniaturek. */
    public void back() {
        close();
        onBack.run();
    }

    /** „Dalej: przygotuj plan”: przechodzi do planu, gdy lista zdjęć jest wczytana. */
    public void next() {
        if (!tiles.isEmpty()) {
            onNext.run();
        }
    }

    /** Zdjęcia folderu w kolejności siatki (bez względu na filtr). */
    public List<Photo> photos() {
        return tiles.stream().map(PhotoTile::photo).toList();
    }

    /** Oznaczenia zdjęć; plan czyta je przy budowie. */
    public Marks marks() {
        return marks;
    }

    /** Wczytana miniaturka zdjęcia (dla listy pozycji planu). */
    public Optional<PreviewImage> thumbnailOf(Photo photo) {
        PhotoTile tile = tilesByPhoto.get(photo);
        return tile == null ? Optional.empty() : tile.thumbnail();
    }

    /**
     * Podgląd dowolnego zdjęcia folderu, z tej samej pamięci co podgląd w E3
     * (np. dla powiększenia w planie). Wynik przychodzi w wątku okna.
     */
    public void previewOf(Photo photo, Consumer<Optional<PreviewImage>> callback) {
        PhotoTile tile = tilesByPhoto.get(photo);
        if (tile == null) {
            callback.accept(Optional.empty());
        } else {
            withPreview(tile, callback);
        }
    }

    /** Zatrzymuje wczytywanie: kolejne porcje nie będą już czytane. */
    public void close() {
        closed = true;
    }

    /** Kliknięcie: zaznacza jedno zdjęcie i od niego liczy się zakres. */
    public void select(PhotoTile tile) {
        if (selected.get() == tile && selection.size() > 1) {
            selection.retainAll(Set.of(tile));
            anchor = tile;
        }
        selected.set(tile);
    }

    /** Shift+klik: zaznacza widoczne zdjęcia od początku zakresu do klikniętego. */
    public void selectRange(PhotoTile tile) {
        if (anchor == null || !visibleTiles.contains(anchor)) {
            select(tile);
            return;
        }
        int from = visibleTiles.indexOf(anchor);
        int to = visibleTiles.indexOf(tile);
        if (to < 0) {
            return;
        }
        var range = new LinkedHashSet<>(visibleTiles.subList(Math.min(from, to), Math.max(from, to) + 1));
        selection.retainAll(range);
        selection.addAll(range);
        setCurrentKeepingSelection(tile);
    }

    /** Ctrl+klik: dodaje zdjęcie do zaznaczonych albo je odznacza (ostatniego nie). */
    public void toggleInSelection(PhotoTile tile) {
        if (selection.contains(tile)) {
            if (selection.size() == 1) {
                return;
            }
            selection.remove(tile);
            if (selected.get() == tile) {
                setCurrentKeepingSelection(visibleTiles.stream().filter(selection::contains).reduce((a, b) -> b)
                        .orElse(null));
            }
        } else {
            selection.add(tile);
            setCurrentKeepingSelection(tile);
        }
        anchor = tile;
    }

    /** Shift+strzałki: przesuwa bieżące zdjęcie i zaznacza zakres od początku zakresu do niego. */
    public void extend(int delta) {
        PhotoTile current = selected.get();
        if (visibleTiles.isEmpty() || current == null) {
            return;
        }
        int index = Math.max(0, visibleTiles.indexOf(current));
        selectRange(visibleTiles.get(Math.clamp(index + (long) delta, 0, visibleTiles.size() - 1)));
    }

    private void setCurrentKeepingSelection(PhotoTile tile) {
        keepSelection = true;
        try {
            selected.set(tile);
        } finally {
            keepSelection = false;
        }
        updateSelectionState();
    }

    /** Zaznaczone zdjęcia w kolejności siatki. */
    private List<Photo> selectedPhotos() {
        return visibleTiles.stream().filter(selection::contains).map(PhotoTile::photo).toList();
    }

    /** X w panelu: oznacza zaznaczone zdjęcia do usunięcia albo cofa oznaczenie. */
    public void toggleDelete() {
        SetMarks.toggleDeleteSelected(marks, selectedPhotos()).ifPresent(this::execute);
    }

    /** R w panelu: zachowuje RAW zaznaczonych zdjęć albo cofa to; zdjęcia bez RAW pomija. */
    public void toggleKeepRaw() {
        SetMarks.toggleKeepRawSelected(marks, selectedPhotos()).ifPresent(this::execute);
    }

    /** I w panelu: ignoruje zaznaczone zdjęcia w planie albo cofa to. */
    public void toggleIgnore() {
        SetMarks.toggleIgnoreSelected(marks, selectedPhotos()).ifPresent(this::execute);
    }

    /** Shift+X lub przycisk: usuwa wszystkie widoczne zdjęcia albo cofa to, gdy wszystkie już są oznaczone. */
    public void toggleDeleteVisible() {
        SetMarks.toggleDeleteAll(marks, visiblePhotos()).ifPresent(this::execute);
    }

    /**
     * Shift+R lub przycisk: zachowuje RAW wszystkich widocznych zdjęć z RAW albo cofa to.
     * Zdjęcia oznaczone do usunięcia zostają nietknięte.
     */
    public void toggleKeepRawVisible() {
        SetMarks.toggleKeepRawAll(marks, visiblePhotos()).ifPresent(this::execute);
    }

    private List<Photo> visiblePhotos() {
        return visibleTiles.stream().map(PhotoTile::photo).toList();
    }

    /**
     * Nakłada filtr i „Ukryj usuwane”. Gdy wybrane zdjęcie znika z siatki, wybór przechodzi
     * na zdjęcie, które zajęło jego miejsce (czyli następne), a na końcu siatki na ostatnie.
     */
    private void applyFilter() {
        PhotoTile current = selected.get();
        int index = visibleTiles.indexOf(current);
        PhotoFilter active = filter.get();
        boolean hide = hideDeleted.get();
        visibleTiles.setPredicate(tile -> active.shows(tile.photo()) && !(hide && hiddenMark(tile.photo())));
        selection.retainAll(new HashSet<>(visibleTiles));
        if (!visibleTiles.contains(current)) {
            selected.set(visibleTiles.isEmpty() ? null
                    : visibleTiles.get(Math.clamp(index, 0, visibleTiles.size() - 1)));
        }
        updateVisibleSummary();
    }

    private boolean hiddenMark(Photo photo) {
        Mark mark = marks.of(photo);
        return mark == Mark.DELETE || mark == Mark.IGNORE;
    }

    private void updateVisibleSummary() {
        visibleSummary.setLocalized(() -> filter.get() == PhotoFilter.ALL && !hideDeleted.get() ? ""
                : Messages.get("photoSelection.visible",
                        Formats.number(visibleTiles.size()), Formats.number(tiles.size())));
    }

    /** Klawisz X: jak {@link #toggleDelete()}, potem przejście do następnego zdjęcia. */
    public void deleteKey() {
        markAndMove(this::toggleDelete);
    }

    /**
     * Klawisz R: jak {@link #toggleKeepRaw()}, potem przejście dalej (dla jednego zdjęcia
     * i tylko gdy ma RAW).
     */
    public void keepRawKey() {
        PhotoTile tile = selected.get();
        if (selection.size() > 1) {
            toggleKeepRaw();
        } else if (tile != null && tile.photo().hasRaw()) {
            markAndMove(this::toggleKeepRaw);
        }
    }

    /** Klawisz I: jak {@link #toggleIgnore()}, potem przejście dalej (dla jednego zdjęcia). */
    public void ignoreKey() {
        markAndMove(this::toggleIgnore);
    }

    /**
     * Oznacza; przy jednym zaznaczonym zdjęciu przechodzi potem do następnego. Przy wielu
     * zaznaczenie zostaje, żeby było widać, na czym zadziałało.
     */
    private void markAndMove(Runnable action) {
        boolean single = selection.size() <= 1;
        PhotoTile before = selected.get();
        action.run();
        if (single && selected.get() == before) {
            move(1); // przy „Ukryj usuwane i ignorowane” zdjęcie zniknęło i wybór już jest na następnym
        }
    }

    /** Ctrl+Z: cofa ostatnią akcję oznaczania. */
    public void undo() {
        history.undo();
        updateHistoryState();
    }

    /** Ctrl+Y: ponawia ostatnio cofniętą akcję. */
    public void redo() {
        history.redo();
        updateHistoryState();
    }

    /**
     * Przesuwa wybór o {@code delta} widocznych zdjęć (strzałki); zatrzymuje
     * się na pierwszym i ostatnim.
     */
    public void move(int delta) {
        if (visibleTiles.isEmpty()) {
            return;
        }
        int index = Math.max(0, visibleTiles.indexOf(selected.get()));
        select(visibleTiles.get(Math.clamp(index + (long) delta, 0, visibleTiles.size() - 1)));
    }

    /**
     * Pokazuje podgląd wybranego zdjęcia: z pamięci od razu, w przeciwnym razie
     * po odczycie w tle. Potem wczytuje z wyprzedzeniem podglądy sąsiadów,
     * żeby przejście strzałką było natychmiastowe.
     */
    private void showPreview(PhotoTile tile) {
        int generation = ++previewGeneration;
        selectedAtNanos = System.nanoTime();
        previewFailed.set(false);
        preview.set(previewCache.get(tile));
        if (tile == null) {
            return;
        }
        withPreview(tile, image -> {
            if (selected.get() == tile) {
                preview.set(image.orElse(null));
                previewFailed.set(image.isEmpty());
            }
            prefetch(tile, 0, generation);
        });
    }

    private void prefetch(PhotoTile around, int step, int generation) {
        if (closed || generation != previewGeneration || step >= PREFETCH_OFFSETS.length) {
            return;
        }
        int index = visibleTiles.indexOf(around) + PREFETCH_OFFSETS[step];
        if (index < 0 || index >= visibleTiles.size()) {
            prefetch(around, step + 1, generation);
            return;
        }
        withPreview(visibleTiles.get(index), image -> prefetch(around, step + 1, generation));
    }

    /** Daje podgląd z pamięci albo czyta go w tle; pusty wynik oznacza błąd odczytu. */
    private void withPreview(PhotoTile tile, Consumer<Optional<PreviewImage>> callback) {
        PreviewImage cached = previewCache.get(tile);
        if (cached != null) {
            callback.accept(Optional.of(cached));
            return;
        }
        var waiting = previewsInFlight.get(tile);
        if (waiting != null) {
            waiting.add(callback);
            return;
        }
        previewsInFlight.put(tile, new ArrayList<>(List.of(callback)));
        tasks.run(() -> previews.preview(tile.previewSource()), image -> {
            previewCache.put(tile, image);
            previewsInFlight.remove(tile).forEach(waiter -> waiter.accept(Optional.of(image)));
        }, error -> {
            LOG.log(System.Logger.Level.WARNING, "Nie udało się odczytać podglądu " + tile.previewSource(), error);
            previewsInFlight.remove(tile).forEach(waiter -> waiter.accept(Optional.empty()));
        });
    }

    private void execute(Command command) {
        history.execute(command);
        updateHistoryState();
    }

    private void updateHistoryState() {
        canUndo.set(history.canUndo());
        canRedo.set(history.canRedo());
    }

    private void showMarks(Set<Photo> changed) {
        for (Photo photo : changed) {
            PhotoTile tile = tilesByPhoto.get(photo);
            if (tile != null) {
                tile.setMark(marks.of(photo));
            }
        }
        if (hideDeleted.get()) {
            applyFilter();
        }
        updateMarksSummary();
        updateSelectionState();
    }

    private void updateMarksSummary() {
        long deleted = marks.count(Mark.DELETE);
        long keptRaw = marks.count(Mark.KEEP_RAW);
        long ignored = marks.count(Mark.IGNORE);
        marksSummary.setLocalized(() -> {
            String text = Messages.get("photoSelection.marks", Formats.number(deleted), Formats.number(keptRaw));
            return ignored == 0 ? text : text + Messages.get("photoSelection.marks.ignored", Formats.number(ignored));
        });
    }

    /** Liczba zaznaczonych, ich wspólne oznaczenie (albo {@code null}, gdy różne) i czy któreś ma RAW. */
    private void updateSelectionState() {
        if (selection.isEmpty()) {
            selectionState.set(SelectionState.NONE);
            return;
        }
        var distinct = selection.stream().map(tile -> marks.of(tile.photo())).distinct().toList();
        selectionState.set(new SelectionState(selection.size(), distinct.size() == 1 ? distinct.getFirst() : null,
                selection.stream().anyMatch(tile -> tile.photo().hasRaw())));
    }

    /**
     * Stan zaznaczenia dla panelu: liczba zdjęć, wspólne oznaczenie ({@code null}, gdy
     * zaznaczone mają różne) i czy któreś zdjęcie ma RAW.
     */
    public record SelectionState(int count, Mark mark, boolean anyRaw) {
        static final SelectionState NONE = new SelectionState(0, Mark.NONE, false);
    }

    private void showPhotos(PairingResult result) {
        tiles.setAll(result.photos().stream().map(PhotoTile::new).toList());
        tilesByPhoto = tiles.stream().collect(Collectors.toMap(PhotoTile::photo, Function.identity()));
        Map<Photo, Mark> initial = initialMarks.apply(photos());
        if (!initial.isEmpty()) {
            marks.set(initial);
        }
        summary.setLocalized(() -> summaryText(result));
        unmatched.setLocalized(() -> result.unmatched().isEmpty() ? ""
                : Messages.get("photoSelection.unmatched", Formats.files(result.unmatched().size())));
        updateVisibleSummary();
        if (!visibleTiles.isEmpty()) {
            selected.set(visibleTiles.getFirst());
        }
        loadStart = System.nanoTime();
        loadChunk(0);
    }

    private void loadChunk(int from) {
        if (closed) {
            return;
        }
        if (from >= tiles.size()) {
            finishLoading();
            return;
        }
        List<PhotoTile> chunk = List.copyOf(tiles.subList(from, Math.min(from + CHUNK_SIZE, tiles.size())));
        progress.setLocalized(() -> Messages.get("photoSelection.loadingThumbnails",
                Formats.number(from), Formats.number(tiles.size())));
        tasks.run(() -> readThumbnails(chunk), images -> {
            for (int i = 0; i < chunk.size(); i++) {
                images.get(i).ifPresentOrElse(chunk.get(i)::showThumbnail, chunk.get(i)::markFailed);
            }
            failedCount += (int) images.stream().filter(Optional::isEmpty).count();
            loadedCount.set(from + chunk.size());
            loadChunk(from + chunk.size());
        }, this::showError);
    }

    /** Czyta miniaturki porcji w tle. Błąd jednego pliku nie zatrzymuje pozostałych. */
    private List<Optional<PreviewImage>> readThumbnails(List<PhotoTile> chunk) {
        var images = new ArrayList<Optional<PreviewImage>>(chunk.size());
        for (PhotoTile tile : chunk) {
            try {
                images.add(Optional.of(previews.thumbnail(tile.previewSource())));
            } catch (IOException | RuntimeException e) {
                LOG.log(System.Logger.Level.WARNING, "Nie udało się odczytać miniaturki " + tile.previewSource(), e);
                images.add(Optional.empty());
            }
        }
        return images;
    }

    private void finishLoading() {
        loading.set(false);
        long millis = (System.nanoTime() - loadStart) / 1_000_000;
        int failed = failedCount;
        progress.setLocalized(() -> {
            String text = Messages.get("photoSelection.thumbnailsLoaded",
                    Formats.number(tiles.size()), Formats.duration(millis));
            return failed == 0 ? text : text + Messages.get("photoSelection.thumbnailsFailed", Formats.number(failed));
        });
    }

    private static String summaryText(PairingResult result) {
        return Formats.photos(result.photos().size()) + " · " + Formats.size(result.totalSize());
    }

    private void showError(Throwable error) {
        loading.set(false);
        progress.setLocalized(() -> Messages.get("photoSelection.error", Messages.text(UserText.from(error))));
    }

    /** Folder, z którego pochodzą zdjęcia. */
    public CardFolder folder() {
        return folder;
    }

    public ObservableList<PhotoTile> tiles() {
        return tilesView;
    }

    /** Zdjęcia widoczne według filtra, w kolejności siatki. */
    public ObservableList<PhotoTile> visibleTiles() {
        return visibleTilesView;
    }

    public ObservableSet<PhotoTile> selection() {
        return selectionView;
    }

    public ReadOnlyObjectProperty<SelectionState> selectionStateProperty() {
        return selectionState;
    }

    public BooleanProperty hideDeletedProperty() {
        return hideDeleted;
    }

    public ObjectProperty<PhotoFilter> filterProperty() {
        return filter;
    }

    /** Np. „ · widoczne: 5 z 32”, gdy filtr coś ukrywa; w przeciwnym razie pusty napis. */
    public ReadOnlyStringProperty visibleSummaryProperty() {
        return visibleSummary;
    }

    public ObjectProperty<PhotoTile> selectedProperty() {
        return selected;
    }

    /** Przełącznik „Uwzględniaj orientację”; zmiana od razu trafia do ustawień. */
    public BooleanProperty respectOrientationProperty() {
        return respectOrientation;
    }

    /** Liczba zdjęć i łączny rozmiar, np. „371 zdjęć · 14,2 GB”. */
    public ReadOnlyStringProperty summaryProperty() {
        return summary;
    }

    /** Postęp wczytywania albo jego wynik z czasem. */
    public ReadOnlyStringProperty progressProperty() {
        return progress;
    }

    /** Podgląd wybranego zdjęcia; pusty, dopóki się wczytuje. */
    public ReadOnlyObjectProperty<PreviewImage> previewProperty() {
        return preview;
    }

    /** Chwila wyboru bieżącego zdjęcia ({@link System#nanoTime()}), do pomiaru czasu pokazania podglądu. */
    public long selectedAtNanos() {
        return selectedAtNanos;
    }

    /** Czy odczyt podglądu wybranego zdjęcia się nie udał. */
    public ReadOnlyBooleanProperty previewFailedProperty() {
        return previewFailed;
    }

    /** Pliki bez pary, np. „ · 1 plik bez pary”; pusty napis, gdy ich nie ma. */
    public ReadOnlyStringProperty unmatchedProperty() {
        return unmatched;
    }

    /** Liczniki oznaczeń, np. „do usunięcia: 3 · RAW do zachowania: 2”. */
    public ReadOnlyStringProperty marksSummaryProperty() {
        return marksSummary;
    }

    public ReadOnlyBooleanProperty canUndoProperty() {
        return canUndo;
    }

    public ReadOnlyBooleanProperty canRedoProperty() {
        return canRedo;
    }

    public ReadOnlyBooleanProperty loadingProperty() {
        return loading;
    }

    /** Ile miniaturek jest już wczytanych (zmienia się po każdej porcji). */
    public ReadOnlyIntegerProperty loadedCountProperty() {
        return loadedCount;
    }
}
