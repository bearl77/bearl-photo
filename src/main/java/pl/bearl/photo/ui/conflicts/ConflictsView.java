package pl.bearl.photo.ui.conflicts;

import java.io.ByteArrayInputStream;
import java.util.Optional;
import javafx.collections.SetChangeListener;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ScrollPane;
import javafx.scene.image.Image;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import pl.bearl.photo.app.archive.Conflict;
import pl.bearl.photo.app.port.PreviewImage;
import pl.bearl.photo.domain.Orientation;
import pl.bearl.photo.domain.Photo;
import pl.bearl.photo.ui.Formats;
import pl.bearl.photo.ui.Messages;
import pl.bearl.photo.ui.components.AppShell;
import pl.bearl.photo.ui.components.Controls;
import pl.bearl.photo.ui.components.OrientedImage;
import pl.bearl.photo.ui.plan.PhotoImages;

/**
 * Widok ekranu E6 według makiety: lista konfliktów z miniaturkami obu zdjęć
 * (z karty i z archiwum), opisem i decyzją. Gdy konfliktów nie ma, pokazuje
 * wynik sprawdzenia folderu.
 */
public final class ConflictsView {

    private static final double THUMB_WIDTH = 120;
    private static final double THUMB_HEIGHT = 80;
    private static final double[] COLUMNS = {180, 150, 150, -1, 170};

    private final ConflictsViewModel model;
    private final PhotoImages images;

    public ConflictsView(ConflictsViewModel model, PhotoImages images) {
        this.model = model;
        this.images = images;
    }

    public Parent build() {
        String titleKey = model.hasConflicts() ? "conflicts.title" : "conflicts.titleNone";
        String subtitle = Messages.get(model.hasConflicts() ? "conflicts.subtitle" : "conflicts.subtitleNone",
                model.target());
        var subtitleLabel = Controls.label(subtitle, "muted", "small");
        subtitleLabel.setWrapText(true);
        var title = new VBox(6, Controls.label(Messages.get(titleKey), "plan-title"), subtitleLabel);

        var summary = Controls.label("", "notice", model.hasConflicts() ? "warning" : "ok");
        summary.textProperty().bind(model.summaryProperty());
        model.resolvedProperty().addListener((obs, wasResolved, resolved) -> {
            summary.getStyleClass().removeAll("warning", "ok");
            summary.getStyleClass().add(resolved ? "ok" : "warning");
        });
        var duplicates = Controls.label(model.duplicatesText(), "notice", "info");
        summary.setMinWidth(Region.USE_PREF_SIZE);
        duplicates.setMinWidth(Region.USE_PREF_SIZE);
        var notices = new HBox(12, summary, duplicates);

        var content = new VBox(18, title, notices);
        if (model.keepCard()) {
            var keepCard = Controls.label(Messages.get("conflicts.keepCard"), "notice", "info");
            keepCard.setWrapText(true);
            keepCard.setMaxWidth(Double.MAX_VALUE);
            content.getChildren().add(keepCard);
        }
        if (model.hasConflicts()) {
            var list = list();
            VBox.setVgrow(list, Priority.ALWAYS);
            content.getChildren().add(list);
        }
        content.getChildren().add(deletionWarning());

        var back = new Button(Messages.get("conflicts.back"));
        back.setOnAction(event -> model.back());
        back.setFocusTraversable(false);
        var skipAll = new Button(Messages.get("conflicts.skipAll"));
        skipAll.setOnAction(event -> model.skipAll());
        skipAll.setFocusTraversable(false);
        skipAll.setVisible(model.hasConflicts());
        skipAll.setManaged(model.hasConflicts());
        var info = Controls.label("", "footer-summary");
        info.setMaxWidth(Double.MAX_VALUE);
        info.setAlignment(Pos.CENTER_RIGHT);
        HBox.setHgrow(info, Priority.ALWAYS);
        var start = Controls.primaryButton(Messages.get("conflicts.start"));
        start.disableProperty().bind(model.canStartProperty().not());
        start.setOnAction(event -> model.start());
        return AppShell.workScreen(Messages.get(model.hasConflicts() ? "conflicts.step" : "conflicts.stepNone"),
                model.folder().path().toString(), null, content, back, skipAll, info, start);
    }

    /**
     * Czerwona ramka: ile plików zniknie z karty bez kopii w archiwum. Bez zaznaczenia
     * checkboxa nie da się rozpocząć wykonania planu.
     */
    private Node deletionWarning() {
        var title = Controls.label(Messages.get("conflicts.warning.title"), "semibold", "warning-title");
        var marked = Controls.label("", "warning-line");
        var unkept = Controls.label("", "warning-line");
        marked.setWrapText(true);
        unkept.setWrapText(true);
        var confirm = new CheckBox(Messages.get("conflicts.warning.confirm"));
        confirm.getStyleClass().add("warning-confirm");
        confirm.selectedProperty().bindBidirectional(model.confirmedProperty());
        var frame = new VBox(8, title, marked, unkept, confirm);
        frame.getStyleClass().add("danger-frame");
        Runnable update = () -> {
            ConflictsViewModel.Deletions deletions = model.deletionsProperty().get();
            marked.setText(Messages.get("conflicts.warning.marked",
                    Formats.files(deletions.markedFiles()), Formats.photos(deletions.markedPhotos())));
            unkept.setText(Messages.get("conflicts.warning.unkeptRaw", Formats.files(deletions.unkeptRaw())));
            show(marked, deletions.markedFiles() > 0);
            show(unkept, deletions.unkeptRaw() > 0);
            show(frame, deletions.any());
        };
        model.deletionsProperty().addListener((obs, oldValue, newValue) -> update.run());
        update.run();
        return frame;
    }

    private static void show(Node node, boolean visible) {
        node.setVisible(visible);
        node.setManaged(visible);
    }

    private Node list() {
        var rows = new VBox();
        rows.getChildren().add(row(true, Controls.label(Messages.get("conflicts.col.file"), "semibold", "caption", "muted"),
                Controls.label(Messages.get("conflicts.col.card"), "semibold", "caption", "muted"),
                Controls.label(Messages.get("conflicts.col.archive"), "semibold", "caption", "muted"),
                Controls.label(Messages.get("conflicts.col.detail"), "semibold", "caption", "muted"),
                Controls.label(Messages.get("conflicts.col.decision"), "semibold", "caption", "muted")));
        for (Conflict conflict : model.conflicts()) {
            rows.getChildren().add(conflictRow(conflict));
        }
        var scroll = new ScrollPane(rows);
        scroll.setFitToWidth(true);
        scroll.getStyleClass().add("conflict-list");
        return scroll;
    }

    private Node conflictRow(Conflict conflict) {
        var card = new OrientedImage(THUMB_WIDTH, THUMB_HEIGHT);
        card.getStyleClass().add("conflict-thumb");
        show(card, images.thumbnail(conflict.photo()));
        var stored = new OrientedImage(THUMB_WIDTH, THUMB_HEIGHT);
        stored.getStyleClass().add("conflict-thumb");
        model.storedThumbnail(conflict, image -> show(stored, image));

        String name = conflict.isThumbnail()
                ? Messages.get("conflicts.thumbnailName", conflict.item().fileName())
                : conflict.item().fileName();
        var file = Controls.label(name, "semibold", "small");
        file.setWrapText(true);
        var detail = Controls.label(model.detail(conflict), "muted", "small");
        detail.setWrapText(true);
        detail.setMinWidth(0);
        var decision = new Button();
        decision.getStyleClass().add("decision-button");
        decision.setMaxWidth(Double.MAX_VALUE);
        Runnable update = () -> {
            boolean skipped = model.isSkipped(conflict);
            decision.setText(Messages.get(skipped ? "conflicts.skipped" : "conflicts.skip"));
            decision.getStyleClass().remove("on");
            if (skipped) {
                decision.getStyleClass().add("on");
            }
        };
        model.skippedProperty().addListener((SetChangeListener<Photo>) change -> update.run());
        update.run();
        decision.setOnAction(event -> model.toggle(conflict));
        return row(false, file, card, stored, detail, decision);
    }

    private void show(OrientedImage view, Optional<PreviewImage> preview) {
        preview.ifPresent(image -> view.show(new Image(new ByteArrayInputStream(image.jpeg())),
                images.respectOrientation() ? image.orientation() : Orientation.NORMAL));
    }

    private static GridPane row(boolean header, Node... cells) {
        var grid = new GridPane();
        grid.setHgap(16);
        grid.setAlignment(Pos.CENTER_LEFT);
        for (double width : COLUMNS) {
            var column = width < 0 ? new ColumnConstraints() : new ColumnConstraints(width);
            if (width < 0) {
                column.setHgrow(Priority.ALWAYS);
                column.setMinWidth(0);
            }
            grid.getColumnConstraints().add(column);
        }
        grid.addRow(0, cells);
        grid.getStyleClass().add(header ? "conflict-header" : "conflict-row");
        return grid;
    }
}
