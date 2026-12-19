package pl.bearl.photo.ui.cardselection;

import java.util.function.Function;
import javafx.beans.binding.Bindings;
import javafx.collections.ObservableList;
import javafx.geometry.HPos;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import pl.bearl.photo.domain.Card;
import pl.bearl.photo.domain.CardFolder;
import pl.bearl.photo.ui.Formats;
import pl.bearl.photo.ui.Messages;
import pl.bearl.photo.ui.components.AppShell;
import pl.bearl.photo.ui.components.Controls;
import pl.bearl.photo.ui.components.Icons;

/**
 * Widok ekranu E2 według makiety: lista kart po lewej, foldery wybranej karty
 * po prawej, podsumowanie wyboru i przycisk „Dalej” w stopce. Nad ekranem może
 * się pojawić pytanie o wczytanie planu znalezionego w wybranym folderze.
 * Cała logika jest w {@link CardSelectionViewModel}.
 */
public final class CardSelectionView {

    private static final double CARD_COLUMN_WIDTH = 440;
    private static final double GAP = 24;
    private static final double[] FOLDER_COLUMNS = {110, 110, 170};

    private final CardSelectionViewModel model;
    /** „← Wstecz”: powrót do ekranu startowego (E1). */
    private final Runnable onBack;

    public CardSelectionView(CardSelectionViewModel model, Runnable onBack) {
        this.model = model;
        this.onBack = onBack;
    }

    public Parent build() {
        var columns = new HBox(GAP, cardsPanel(), foldersPanel());
        VBox.setVgrow(columns, Priority.ALWAYS);
        var content = new VBox(20, titleRow(), columns);

        var summary = Controls.label("", "footer-summary");
        summary.textProperty().bind(model.statusProperty());
        summary.setMaxWidth(Double.MAX_VALUE);
        summary.setAlignment(Pos.CENTER_RIGHT);
        HBox.setHgrow(summary, Priority.ALWAYS);

        var next = Controls.primaryButton(Messages.get("cardSelection.next"));
        next.disableProperty().bind(model.canContinueProperty().not());
        next.setOnAction(event -> model.next());

        var back = new Button(Messages.get("cardSelection.back"));
        back.setOnAction(event -> onBack.run());
        back.setFocusTraversable(false);

        var screen = AppShell.screen(Messages.get("cardSelection.step"), content, back, summary, next);
        return new StackPane(screen, planOfferDialog());
    }

    /** Pytanie, czy wczytać plan znaleziony w wybranym folderze karty. */
    private Node planOfferDialog() {
        var text = Controls.label("", "small");
        text.setWrapText(true);
        var decline = new Button(Messages.get("cardSelection.planOffer.decline"));
        decline.setCancelButton(true);
        decline.setOnAction(event -> model.declinePlanOffer());
        var load = Controls.primaryButton(Messages.get("cardSelection.planOffer.load"));
        load.setOnAction(event -> model.loadOfferedPlan());
        var buttons = new HBox(10, Controls.spacer(), decline, load);
        var dialog = new VBox(16,
                Controls.label(Messages.get("cardSelection.planOffer.title"), "semibold", "dialog-title"),
                text, buttons);
        dialog.getStyleClass().add("dialog");
        dialog.setMaxSize(560, Region.USE_PREF_SIZE);
        dialog.setPrefWidth(560);
        var overlay = new StackPane(dialog);
        overlay.getStyleClass().add("dialog-overlay");
        overlay.visibleProperty().bind(model.planOfferProperty().isNotNull());
        model.planOfferProperty().addListener((obs, oldFile, newFile) -> text.setText(model.planOfferText()));
        return overlay;
    }

    private Node titleRow() {
        var texts = new VBox(6,
                Controls.label(Messages.get("cardSelection.title"), "screen-title"),
                Controls.label(Messages.get("cardSelection.subtitle"), "screen-subtitle"));
        var refresh = Controls.button(Messages.get("cardSelection.refresh"), Icons.refresh(16));
        refresh.disableProperty().bind(model.busyProperty());
        refresh.setOnAction(event -> model.refresh());
        var row = new HBox(texts, Controls.spacer(), refresh);
        row.setAlignment(Pos.BOTTOM_LEFT);
        return row;
    }

    private Node cardsPanel() {
        var list = tileList(model.cards(), CardSelectionView::cardTile);
        list.getSelectionModel().selectedItemProperty().addListener(
                (obs, oldCard, newCard) -> model.selectedCardProperty().set(newCard));
        model.selectedCardProperty().addListener(
                (obs, oldCard, newCard) -> list.getSelectionModel().select(newCard));

        var hint = Controls.label(Messages.get("cardSelection.cardHint"), "muted", "small");
        hint.setWrapText(true);
        var panel = Controls.panel(Messages.get("cardSelection.cardsPanel"), list, hint);
        panel.setMinWidth(CARD_COLUMN_WIDTH);
        panel.setMaxWidth(CARD_COLUMN_WIDTH);
        return panel;
    }

    private Node foldersPanel() {
        var list = tileList(model.folders(), CardSelectionView::folderTile);
        list.getSelectionModel().selectedItemProperty().addListener(
                (obs, oldFolder, newFolder) -> model.selectedFolderProperty().set(newFolder));
        list.setOnMouseClicked(event -> {
            if (event.getClickCount() == 2) {
                model.next();
            }
        });

        var placeholderText = Controls.label("");
        placeholderText.textProperty().bind(Bindings.when(model.selectedCardProperty().isNull())
                .then(Messages.get("cardSelection.chooseCardFirst"))
                .otherwise(Messages.get("cardSelection.noFolders")));
        var placeholder = new VBox(Icons.folder(40, "faint"), placeholderText);
        placeholder.getStyleClass().add("list-placeholder");
        list.setPlaceholder(placeholder);

        var header = folderGrid(
                Controls.label(Messages.get("cardSelection.column.folder"), "column-header"),
                Controls.label(Messages.get("cardSelection.column.photos"), "column-header"),
                Controls.label(Messages.get("cardSelection.column.size"), "column-header"),
                Controls.label(Messages.get("cardSelection.column.dates"), "column-header"));
        header.visibleProperty().bind(model.selectedCardProperty().isNotNull());
        header.managedProperty().bind(header.visibleProperty());

        var panel = Controls.panel(Messages.get("cardSelection.foldersPanel"), header, list);
        HBox.setHgrow(panel, Priority.ALWAYS);
        return panel;
    }

    private static Node cardTile(Card card) {
        var meta = card.totalSpace() > 0
                ? Messages.get("cardSelection.cardMeta", card.root(),
                        Formats.size(card.totalSpace()), Formats.size(card.usedSpace()))
                : card.root().toString();
        var metaLabel = Controls.label(meta, "muted", "small");
        metaLabel.setMinWidth(0); // za długa ścieżka kończy się wielokropkiem zamiast poszerzać wiersz
        var texts = new VBox(4, Controls.label(card.label(), "tile-title"), metaLabel);
        texts.setMinWidth(0);
        var tile = new HBox(Icons.memoryCard(34), texts);
        tile.getStyleClass().add("tile");
        return tile;
    }

    private static Node folderTile(CardFolder folder) {
        var name = new HBox(10, Icons.folder(20), Controls.label(folder.name(), "semibold"));
        name.setAlignment(Pos.CENTER_LEFT);
        var dates = folder.dates().map(Formats::dateRange).orElse("–");
        var grid = folderGrid(
                name,
                Controls.label(Formats.photos(folder.photoCount())),
                Controls.label(Formats.size(folder.totalSize())),
                Controls.label(dates, "muted"));
        grid.getStyleClass().add("tile");
        return grid;
    }

    /** Wiersz folderu: nazwa rozciąga się, pozostałe kolumny mają stałą szerokość i są wyrównane do prawej. */
    private static GridPane folderGrid(Node name, Node photos, Node size, Node dates) {
        var grid = new GridPane();
        grid.setHgap(12);
        grid.setAlignment(Pos.CENTER_LEFT);
        var nameColumn = new ColumnConstraints();
        nameColumn.setHgrow(Priority.ALWAYS);
        grid.getColumnConstraints().add(nameColumn);
        for (double width : FOLDER_COLUMNS) {
            var column = new ColumnConstraints(width);
            column.setHalignment(HPos.RIGHT);
            grid.getColumnConstraints().add(column);
        }
        grid.addRow(0, name, photos, size, dates);
        return grid;
    }

    /** Lista, której wiersze wyglądają jak kafelki z makiety (styl {@code tile-list}). */
    private static <T> ListView<T> tileList(ObservableList<T> items, Function<T, Node> tile) {
        var list = new ListView<>(items);
        list.getStyleClass().add("tile-list");
        list.setCellFactory(view -> new ListCell<>() {
            {
                setPrefWidth(0); // wiersz ma szerokość listy, bez poziomego przewijania
            }

            @Override
            protected void updateItem(T item, boolean empty) {
                super.updateItem(item, empty);
                setText(null);
                setGraphic(empty || item == null ? null : tile.apply(item));
            }
        });
        VBox.setVgrow(list, Priority.ALWAYS);
        return list;
    }
}
