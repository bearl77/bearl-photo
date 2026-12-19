package pl.bearl.photo.ui.plan;

import java.io.ByteArrayInputStream;
import java.util.HashMap;
import java.util.Map;
import javafx.beans.binding.Bindings;
import javafx.geometry.HPos;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.image.Image;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import pl.bearl.photo.domain.Orientation;
import pl.bearl.photo.domain.Photo;
import pl.bearl.photo.domain.plan.Plan;
import pl.bearl.photo.domain.plan.PlanGroup.Section;
import pl.bearl.photo.domain.plan.PlanItem;
import pl.bearl.photo.ui.Formats;
import pl.bearl.photo.ui.Messages;
import pl.bearl.photo.ui.components.AppShell;
import pl.bearl.photo.ui.components.Controls;
import pl.bearl.photo.ui.components.OrientedImage;
import pl.bearl.photo.ui.resume.PlanFiles;

/**
 * Widok ekranu E4 według makiety: tytuł, pięć kafelków podsumowania, panel
 * z zakładkami „Kopiowanie do archiwum” i „Usunięcia z karty”, lista grup
 * z pozycjami i stopka. Spacja na wybranej pozycji albo kliknięcie miniaturki
 * otwiera powiększenie zdjęcia.
 */
public final class PlanView {

    private static final double THUMB_WIDTH = 54;
    private static final double THUMB_HEIGHT = 36;
    private static final double[] ENTRY_COLUMNS = {THUMB_WIDTH, 200, -1, 110, 160};

    private final PlanViewModel model;
    private final PhotoImages images;
    private final PlanPreviewDialog dialog;
    /** Zdekodowane miniaturki, po jednej na zdjęcie (zdjęcie ma kilka pozycji w planie). */
    private final Map<Photo, Image> thumbnails = new HashMap<>();

    public PlanView(PlanViewModel model, PhotoImages images) {
        this.model = model;
        this.images = images;
        this.dialog = new PlanPreviewDialog(images);
    }

    public Parent build() {
        var title = new VBox(4,
                Controls.label(Messages.get("plan.title"), "plan-title"),
                Controls.label(Messages.get("plan.subtitle"), "muted", "small"));
        var list = itemList();
        var content = new VBox(16, title, stats(), sectionPanel(list));
        VBox.setVgrow(content.getChildren().getLast(), Priority.ALWAYS);

        var back = new Button(Messages.get("plan.back"));
        back.setOnAction(event -> model.back());
        back.setFocusTraversable(false);
        var info = Controls.label("", "footer-summary");
        info.textProperty().bind(Bindings.when(model.saveNoteProperty().isEmpty())
                .then(model.excludedInfoProperty()).otherwise(model.saveNoteProperty()));
        info.setMinWidth(0);
        info.setMaxWidth(Double.MAX_VALUE);
        info.setAlignment(Pos.CENTER_RIGHT);
        HBox.setHgrow(info, Priority.ALWAYS);
        var accept = Controls.primaryButton(Messages.get("plan.accept"));
        accept.disableProperty().bind(model.canAcceptProperty().not());
        accept.setOnAction(event -> model.accept());

        var save = new Button(Messages.get("plan.save"));
        save.setOnAction(event -> PlanFiles.chooseSave(save, model.planFolder(), model.planFileName())
                .ifPresent(model::savePlan));
        save.setFocusTraversable(false);
        save.setMinWidth(Region.USE_PREF_SIZE);

        var keepCard = Controls.toggleSwitch(Messages.get("plan.keepCard"));
        keepCard.selectedProperty().bindBidirectional(model.keepCardProperty());
        keepCard.setFocusTraversable(false);

        var screen = AppShell.workScreen(Messages.get("plan.step"), model.folder().path().toString(), null,
                content, back, keepCard, save, info, accept);
        var root = new StackPane(screen, dialog.build());
        root.addEventFilter(KeyEvent.KEY_PRESSED, event -> onKey(event, list));
        return root;
    }

    private void onKey(KeyEvent event, ListView<PlanRow> list) {
        if (event.getCode() == KeyCode.ESCAPE && dialog.isOpen()) {
            dialog.close();
        } else if (event.getCode() == KeyCode.SPACE && !event.isShortcutDown() && !event.isAltDown()) {
            // Spacja otwiera powiększenie wybranej pozycji, a gdy jest otwarte, zamyka je (jak w E3).
            if (dialog.isOpen()) {
                dialog.close();
            } else if (list.getSelectionModel().getSelectedItem() instanceof PlanRow.Entry entry) {
                dialog.open(entry.item());
            }
        } else {
            return;
        }
        event.consume();
    }

    private Node stats() {
        var grid = new GridPane();
        grid.setHgap(12);
        for (int i = 0; i < 5; i++) {
            var column = new ColumnConstraints();
            column.setPercentWidth(20);
            grid.getColumnConstraints().add(column);
        }
        Label[] values = new Label[5];
        String[][] texts = {
            {"plan.stat.asRaw", "plan.stat.photos", "raw"},
            {"plan.stat.asJpg", "plan.stat.photos", ""},
            {"plan.stat.deleted", "plan.stat.deletedSub", "danger"},
            {"plan.stat.filesToDelete", "plan.stat.allGroups", ""},
            {"plan.stat.archiveSize", "plan.stat.archiveSizeSub", ""},
        };
        for (int i = 0; i < texts.length; i++) {
            values[i] = Controls.label("", "stat-value", texts[i][2]);
            var card = new VBox(4, Controls.label(Messages.get(texts[i][0]), "muted", "small"),
                    values[i], Controls.label(Messages.get(texts[i][1]), "muted", "caption"));
            card.getStyleClass().add("stat-card");
            grid.add(i == 2 || i == 3 ? withDeletionOverlay(card) : card, i, 0);
        }
        model.summaryProperty().addListener((obs, oldSummary, summary) -> showSummary(values, summary));
        showSummary(values, model.summaryProperty().get());
        return grid;
    }

    /**
     * Kafelek z liczbą usuwanych zdjęć albo plików: przy „Niczego nie usuwaj z karty”
     * zakrywa go szara, półprzezroczysta nakładka z napisem.
     */
    private Node withDeletionOverlay(Node card) {
        var overlay = new StackPane(Controls.label(Messages.get("plan.deletionDisabled"), "disabled-overlay-text"));
        overlay.getStyleClass().add("disabled-overlay");
        overlay.visibleProperty().bind(model.keepCardProperty());
        return new StackPane(card, overlay);
    }

    private static void showSummary(Label[] values, Plan.Summary summary) {
        values[0].setText(Formats.number(summary.asRaw()));
        values[1].setText(Formats.number(summary.asJpg()));
        values[2].setText(Formats.number(summary.deletedPhotos()));
        values[3].setText(Formats.number(summary.filesToDelete()));
        values[4].setText(Formats.size(summary.archiveSize()));
    }

    private Node sectionPanel(ListView<PlanRow> list) {
        var group = new ToggleGroup();
        var copy = tab(group, Section.COPY);
        copy.textProperty().bind(model.copyTabProperty());
        var delete = tab(group, Section.DELETE);
        delete.textProperty().bind(model.deleteTabProperty());
        group.selectToggle(copy);
        group.selectedToggleProperty().addListener((obs, oldTab, newTab) -> {
            if (newTab == null) {
                group.selectToggle(oldTab);
            } else {
                model.sectionProperty().set((Section) newTab.getUserData());
            }
        });
        var tabs = new HBox(4, copy, delete);
        tabs.getStyleClass().add("tabs");

        var panel = new VBox(tabs, list);
        VBox.setVgrow(list, Priority.ALWAYS);
        panel.getStyleClass().add("plan-panel");
        return panel;
    }

    private static ToggleButton tab(ToggleGroup group, Section section) {
        var tab = new ToggleButton();
        tab.getStyleClass().setAll("tab-button");
        tab.setUserData(section);
        tab.setToggleGroup(group);
        tab.setFocusTraversable(false);
        return tab;
    }

    private ListView<PlanRow> itemList() {
        var list = new ListView<>(model.rows());
        list.getStyleClass().add("plan-list");
        list.setCellFactory(view -> new ListCell<>() {
            {
                setPrefWidth(0);
            }

            @Override
            protected void updateItem(PlanRow row, boolean empty) {
                super.updateItem(row, empty);
                setText(null);
                getStyleClass().removeAll("header-row", "entry-row");
                if (empty || row == null) {
                    setGraphic(null);
                    return;
                }
                getStyleClass().add(row instanceof PlanRow.Header ? "header-row" : "entry-row");
                setGraphic(switch (row) {
                    case PlanRow.Header header -> headerNode(header);
                    case PlanRow.Entry entry -> entryNode(entry);
                });
            }
        });
        model.sectionProperty().addListener((obs, oldSection, newSection) -> list.scrollTo(0));
        return list;
    }

    private static Node headerNode(PlanRow.Header header) {
        var box = new HBox(Controls.label(header.title(), "group-title"), Controls.spacer(),
                Controls.label(header.info(), "muted", "small"));
        box.setAlignment(Pos.BASELINE_LEFT);
        return box;
    }

    private Node entryNode(PlanRow.Entry entry) {
        PlanItem item = entry.item();
        var thumb = new OrientedImage(THUMB_WIDTH, THUMB_HEIGHT);
        thumb.getStyleClass().add("plan-thumb");
        images.thumbnail(item.photo()).ifPresent(preview -> {
            Image image = thumbnails.computeIfAbsent(item.photo(),
                    photo -> new Image(new ByteArrayInputStream(preview.jpeg())));
            thumb.show(image, images.respectOrientation() ? preview.orientation() : Orientation.NORMAL);
        });
        thumb.setOnMouseClicked(event -> dialog.open(item));

        String size = (item instanceof PlanItem.WriteThumbnail ? "≈ " : "") + Formats.size(item.size());
        var toggle = new Button(Messages.get(entry.included() ? "plan.exclude" : "plan.include"));
        toggle.getStyleClass().add("small-button");
        toggle.setFocusTraversable(false);
        toggle.setOnAction(event -> model.toggle(item));

        var grid = new GridPane();
        grid.setHgap(12);
        grid.setAlignment(Pos.CENTER_LEFT);
        for (double width : ENTRY_COLUMNS) {
            var column = width < 0 ? new ColumnConstraints() : new ColumnConstraints(width);
            if (width < 0) {
                column.setHgrow(Priority.ALWAYS);
                column.setMinWidth(0);
            }
            grid.getColumnConstraints().add(column);
        }
        grid.getColumnConstraints().get(3).setHalignment(HPos.RIGHT);
        grid.getColumnConstraints().get(4).setHalignment(HPos.RIGHT);
        var name = Controls.label(item.fileName(), "medium", "small", "plan-text");
        var detail = Controls.label(entry.detail(), "muted", "small", "plan-text");
        detail.setMinWidth(0);
        grid.addRow(0, thumb, name, detail, Controls.label(size, "muted", "small", "plan-text"), toggle);
        if (!entry.included()) {
            grid.getStyleClass().add("excluded");
        }
        return grid;
    }
}
