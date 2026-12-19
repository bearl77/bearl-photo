package pl.bearl.photo.ui.photoselection;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.collections.FXCollections;
import javafx.collections.ListChangeListener;
import javafx.collections.SetChangeListener;
import javafx.collections.ObservableList;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Control;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.skin.VirtualFlow;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import pl.bearl.photo.ui.Messages;
import pl.bearl.photo.ui.components.AppShell;
import pl.bearl.photo.ui.components.Controls;
import pl.bearl.photo.ui.components.Icons;

/**
 * Widok ekranu E3 według makiety: pasek narzędzi, siatka miniaturek, panel
 * wybranego zdjęcia po prawej ({@link SelectedPhotoPanel}) i stopka. Obsługuje
 * klawisze: strzałki, X, R, Shift+X, Shift+R, Ctrl+Z, Ctrl+Y, Spacja (otwiera i zamyka pełny podgląd) i Esc (zamyka go). Cała logika jest w
 * {@link PhotoSelectionViewModel}.
 *
 * <p>Siatka to lista wierszy (każdy wiersz to kilka kafelków), bo lista w
 * JavaFX tworzy kontrolki tylko dla widocznych wierszy. Dzięki temu folder z
 * tysiącem zdjęć nie spowalnia okna.
 */
public final class PhotoSelectionView {

    /** Szerokość kafelka: miniaturka, wewnętrzny margines 4 px i ramka 2 px z obu stron. */
    private static final double TILE_WIDTH = PhotoTileView.THUMB_WIDTH + 12;
    private static final double TILE_GAP = 10;

    private static final KeyCombination UNDO = new KeyCodeCombination(KeyCode.Z, KeyCombination.SHORTCUT_DOWN);
    private static final KeyCombination REDO = new KeyCodeCombination(KeyCode.Y, KeyCombination.SHORTCUT_DOWN);

    private final PhotoSelectionViewModel model;
    /**
     * Kafelki już utworzone, po jednym na zdjęcie. Kafelek powstaje przy
     * pierwszym pokazaniu i potem tylko się zmienia (miniaturka, zaznaczenie),
     * zamiast budować całą siatkę od nowa.
     */
    private final Map<PhotoTile, PhotoTileView> tileViews = new HashMap<>();
    private final ObservableList<List<PhotoTile>> rows = FXCollections.observableArrayList();
    private int columns = 1;

    public PhotoSelectionView(PhotoSelectionViewModel model) {
        this.model = model;
    }

    public Parent build() {
        var grid = grid();
        var display = new PreviewDisplay(model);
        var dialog = new PreviewDialog(model, display);
        var columnsBox = new HBox(20, gridSection(grid),
                new SelectedPhotoPanel(model, display, dialog::open).build());
        VBox.setVgrow(columnsBox, Priority.ALWAYS);

        var back = new Button(Messages.get("photoSelection.back"));
        back.setOnAction(event -> model.back());
        var hint = Controls.label(Messages.get("photoSelection.footerHint"), "footer-summary");
        hint.setMaxWidth(Double.MAX_VALUE);
        hint.setAlignment(Pos.CENTER_RIGHT);
        HBox.setHgrow(hint, Priority.ALWAYS);
        var next = Controls.primaryButton(Messages.get("photoSelection.next"));
        next.disableProperty().bind(Bindings.isEmpty(model.tiles()));
        next.setOnAction(event -> model.next());
        next.setFocusTraversable(false);

        var screen = AppShell.workScreen(Messages.get("photoSelection.step"), model.folder().path().toString(),
                toolbar(), columnsBox, back, progress(), hint, next);
        var root = new StackPane(screen, dialog.build());
        // Filtr działa przed kontrolkami, więc klawisze działają niezależnie od tego, co ma fokus.
        root.addEventFilter(KeyEvent.KEY_PRESSED, event -> onKey(event, dialog));
        return root;
    }

    private static boolean shiftOnly(KeyEvent event) {
        return event.isShiftDown() && !event.isShortcutDown() && !event.isAltDown();
    }

    private void onKey(KeyEvent event, PreviewDialog dialog) {
        boolean plain = !event.isShortcutDown() && !event.isShiftDown() && !event.isAltDown();
        if (event.getCode() == KeyCode.ESCAPE && dialog.isOpen()) {
            dialog.close();
        } else if (plain && event.getCode() == KeyCode.SPACE) {
            // Spacja otwiera pełny podgląd wybranego zdjęcia, a gdy jest otwarty, zamyka go.
            if (dialog.isOpen()) {
                dialog.close();
            } else if (model.selectedProperty().get() != null) {
                dialog.open();
            }
        } else if (plain && event.getCode() == KeyCode.Z && dialog.isOpen()) {
            dialog.toggleZoom(0.5, 0.5);
        } else if (UNDO.match(event)) {
            model.undo();
        } else if (REDO.match(event)) {
            model.redo();
        } else if (shiftOnly(event) && event.getCode() == KeyCode.X) {
            model.toggleDeleteVisible();
        } else if (shiftOnly(event) && event.getCode() == KeyCode.R) {
            model.toggleKeepRawVisible();
        } else if (plain && event.getCode() == KeyCode.X) {
            model.deleteKey();
        } else if (plain && event.getCode() == KeyCode.R) {
            model.keepRawKey();
        } else if (plain && event.getCode() == KeyCode.I) {
            model.ignoreKey();
        } else if (shiftOnly(event) && event.getCode() == KeyCode.LEFT) {
            model.extend(-1);
        } else if (shiftOnly(event) && event.getCode() == KeyCode.RIGHT) {
            model.extend(1);
        } else if (shiftOnly(event) && event.getCode() == KeyCode.UP) {
            model.extend(-columns);
        } else if (shiftOnly(event) && event.getCode() == KeyCode.DOWN) {
            model.extend(columns);
        } else if (plain && event.getCode() == KeyCode.LEFT) {
            model.move(-1);
        } else if (plain && event.getCode() == KeyCode.RIGHT) {
            model.move(1);
        } else if (plain && event.getCode() == KeyCode.UP) {
            model.move(-columns);
        } else if (plain && event.getCode() == KeyCode.DOWN) {
            model.move(columns);
        } else {
            return;
        }
        event.consume();
    }

    /** „Ukryj usuwane”: nad siatką, bo w pasku narzędzi brakuje miejsca przy oknie 1300 px. */
    private Control hideDeletedSwitch() {
        var hideDeleted = Controls.toggleSwitch(Messages.get("photoSelection.filter.hideDeleted"));
        hideDeleted.selectedProperty().bindBidirectional(model.hideDeletedProperty());
        hideDeleted.setFocusTraversable(false); // klawiatura zostaje przy siatce
        hideDeleted.setMinWidth(Region.USE_PREF_SIZE);
        return hideDeleted;
    }

    private Control orientationSwitch() {
        var orientation = Controls.toggleSwitch(Messages.get("photoSelection.respectOrientation"));
        orientation.selectedProperty().bindBidirectional(model.respectOrientationProperty());
        orientation.selectedProperty().addListener((obs, oldValue, newValue) ->
                tileViews.values().forEach(PhotoTileView::showThumbnail));
        orientation.setFocusTraversable(false); // klawiatura zostaje przy siatce
        orientation.setMinWidth(Region.USE_PREF_SIZE);
        return orientation;
    }

    /** Postęp wczytywania miniaturek, w stopce obok „Wstecz”. */
    private Node progress() {
        var progress = Controls.label("", "muted", "small");
        progress.textProperty().bind(model.progressProperty());
        var spinner = new ProgressIndicator();
        spinner.getStyleClass().add("small-spinner");
        spinner.visibleProperty().bind(model.loadingProperty());
        spinner.managedProperty().bind(spinner.visibleProperty());
        var box = new HBox(8, spinner, progress);
        box.setAlignment(Pos.CENTER_LEFT);
        box.setMinWidth(Region.USE_PREF_SIZE);
        return box;
    }

    private Node toolbar() {
        var undo = Controls.iconButton(Icons.undo(18), Messages.get("photoSelection.undo"));
        undo.disableProperty().bind(model.canUndoProperty().not());
        undo.setOnAction(event -> model.undo());
        var redo = Controls.iconButton(Icons.redo(18), Messages.get("photoSelection.redo"));
        redo.disableProperty().bind(model.canRedoProperty().not());
        redo.setOnAction(event -> model.redo());
        var deleteAll = new Button(Messages.get("photoSelection.deleteVisible"));
        deleteAll.getStyleClass().addAll("danger", "toolbar-button");
        deleteAll.setOnAction(event -> model.toggleDeleteVisible());
        var keepRawAll = new Button(Messages.get("photoSelection.keepRawVisible"));
        keepRawAll.getStyleClass().addAll("soft-accent", "toolbar-button");
        keepRawAll.setOnAction(event -> model.toggleKeepRawVisible());
        for (var node : new Control[] {deleteAll, keepRawAll, undo, redo}) {
            node.setFocusTraversable(false); // klawiatura zostaje przy siatce
        }
        var bar = new HBox(12, filterGroup(), separator(), deleteAll, keepRawAll, Controls.spacer(), undo, redo);
        bar.setAlignment(Pos.CENTER_LEFT);
        return bar;
    }

    /** „Filtr:” i dwa połączone przyciski; zawsze jeden jest wybrany. */
    private Node filterGroup() {
        var group = new ToggleGroup();
        var all = segment(Messages.get("photoSelection.filter.all"), PhotoFilter.ALL, group, "first");
        var jpgOnly = segment(Messages.get("photoSelection.filter.jpgOnly"), PhotoFilter.JPG_ONLY, group, "last");
        group.selectToggle(model.filterProperty().get() == PhotoFilter.ALL ? all : jpgOnly);
        group.selectedToggleProperty().addListener((obs, oldToggle, newToggle) -> {
            if (newToggle == null) {
                group.selectToggle(oldToggle); // ponowne kliknięcie nie odznacza filtra
            } else {
                model.filterProperty().set((PhotoFilter) newToggle.getUserData());
            }
        });
        var box = new HBox(10, Controls.label(Messages.get("photoSelection.filter"), "toolbar-label"),
                new HBox(all, jpgOnly));
        box.setAlignment(Pos.CENTER_LEFT);
        return box;
    }

    private static ToggleButton segment(String text, PhotoFilter filter, ToggleGroup group, String position) {
        var button = new ToggleButton(text);
        button.getStyleClass().addAll("segment", position);
        button.setUserData(filter);
        button.setToggleGroup(group);
        button.setFocusTraversable(false);
        return button;
    }

    private static Node separator() {
        var line = new Region();
        line.getStyleClass().add("toolbar-separator");
        return line;
    }

    private Node gridSection(ListView<List<PhotoTile>> grid) {
        var summary = Controls.label("", "muted", "small");
        summary.textProperty().bind(Bindings.concat(
                model.summaryProperty(), model.visibleSummaryProperty(), " · ", model.marksSummaryProperty(),
                model.unmatchedProperty()));
        summary.setMinWidth(0);
        summary.setWrapText(true); // przy wąskim oknie liczniki przechodzą do drugiego wiersza
        var status = new HBox(20, summary, Controls.spacer(), hideDeletedSwitch(), orientationSwitch());
        status.setAlignment(Pos.CENTER_LEFT);

        var section = new VBox(10, status, grid);
        VBox.setVgrow(grid, Priority.ALWAYS);
        HBox.setHgrow(section, Priority.ALWAYS);
        section.setMinWidth(TILE_WIDTH + 40);
        return section;
    }

    private ListView<List<PhotoTile>> grid() {
        var grid = new ListView<>(rows);
        grid.getStyleClass().add("photo-grid");
        var placeholder = Controls.label("", "muted");
        placeholder.textProperty().bind(Bindings.when(Bindings.isEmpty(model.tiles()))
                .then(Messages.get("photoSelection.empty"))
                .otherwise(Messages.get("photoSelection.emptyFilter")));
        grid.setPlaceholder(placeholder);
        grid.setCellFactory(view -> new RowCell());
        grid.widthProperty().addListener((obs, oldWidth, newWidth) -> {
            // 20 px zapasu na pionowy pasek przewijania
            int fit = (int) ((newWidth.doubleValue() - 20 + TILE_GAP) / (TILE_WIDTH + TILE_GAP));
            if (Math.max(1, fit) != columns) {
                columns = Math.max(1, fit);
                rebuildRows();
            }
        });
        model.tiles().addListener((ListChangeListener<PhotoTile>) change -> tileViews.clear());
        model.visibleTiles().addListener((ListChangeListener<PhotoTile>) change -> rebuildRows());
        model.loadedCountProperty().addListener((obs, oldCount, newCount) ->
                tileViews.values().forEach(PhotoTileView::showThumbnailIfNew));
        model.selection().addListener((SetChangeListener<PhotoTile>) change -> {
            if (change.wasRemoved()) {
                setSelected(change.getElementRemoved(), false);
            }
            if (change.wasAdded()) {
                setSelected(change.getElementAdded(), true);
            }
        });
        model.selectedProperty().addListener((obs, oldTile, newTile) -> {
            scrollTo(grid, newTile);
        });
        // widok budowany od nowa (np. po zmianie języka): przewinięcie do wybranego zdjęcia po ułożeniu siatki
        Platform.runLater(() -> scrollTo(grid, model.selectedProperty().get()));
        return grid;
    }

    /** Przewija siatkę najmniej, jak trzeba, żeby wiersz wybranego zdjęcia był cały widoczny. */
    private void scrollTo(ListView<List<PhotoTile>> grid, PhotoTile tile) {
        int index = model.visibleTiles().indexOf(tile);
        if (index >= 0 && grid.lookup(".virtual-flow") instanceof VirtualFlow<?> flow) {
            flow.scrollTo(index / columns);
        }
    }

    private void setSelected(PhotoTile tile, boolean selected) {
        var view = tile == null ? null : tileViews.get(tile);
        if (view != null) {
            view.setSelected(selected);
        }
    }

    private void rebuildRows() {
        var tiles = model.visibleTiles();
        var result = new ArrayList<List<PhotoTile>>();
        for (int from = 0; from < tiles.size(); from += columns) {
            result.add(List.copyOf(tiles.subList(from, Math.min(from + columns, tiles.size()))));
        }
        rows.setAll(result);
    }

    /** Wiersz siatki: kafelki zdjęć jeden obok drugiego. */
    private final class RowCell extends ListCell<List<PhotoTile>> {

        RowCell() {
            setPrefWidth(0);
        }

        @Override
        protected void updateItem(List<PhotoTile> row, boolean empty) {
            super.updateItem(row, empty);
            setText(null);
            if (empty || row == null) {
                setGraphic(null);
                return;
            }
            if (getGraphic() instanceof HBox shown && showsAll(shown, row)) {
                return; // ten sam wiersz: nie przepinamy kafelków, żeby nie gubić zdarzeń myszy
            }
            var box = new HBox(TILE_GAP);
            box.setUserData(row);
            for (PhotoTile tile : row) {
                box.getChildren().add(tileViews.computeIfAbsent(tile, t -> new PhotoTileView(t, model)).node());
            }
            setGraphic(box);
        }

        /**
         * Czy wiersz nadal zawiera kafelki tego wiersza. Kafelek może mieć tylko jednego rodzica,
         * więc po zmianie filtra inny wiersz mógł go „zabrać” z tego pudełka.
         */
        private boolean showsAll(HBox shown, List<PhotoTile> row) {
            if (!row.equals(shown.getUserData()) || shown.getChildren().size() != row.size()) {
                return false;
            }
            for (PhotoTile tile : row) {
                var view = tileViews.get(tile);
                if (view == null || view.node().getParent() != shown) {
                    return false;
                }
            }
            return true;
        }
    }
}
