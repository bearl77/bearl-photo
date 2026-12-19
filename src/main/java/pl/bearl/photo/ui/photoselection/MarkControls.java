package pl.bearl.photo.ui.photoselection;

import javafx.beans.value.ChangeListener;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.Region;
import pl.bearl.photo.domain.Mark;
import pl.bearl.photo.ui.Messages;
import pl.bearl.photo.ui.components.Controls;

/**
 * Skutek oznaczenia wybranego zdjęcia (albo liczba zaznaczonych) i przyciski
 * „Usuń (X)”, „Zachowaj RAW (R)” oraz „Ignoruj (I)”, działające na całe zaznaczenie.
 * Używane w panelu i w oknie pełnego podglądu.
 */
final class MarkControls {

    private final PhotoSelectionViewModel model;
    private final Label outcome = Controls.label("", "outcome");
    private final Button delete = new Button();
    private final Button keepRaw = new Button();
    private final Button ignore = new Button();
    private final ChangeListener<Mark> markListener = (obs, oldMark, newMark) -> update();

    MarkControls(PhotoSelectionViewModel model) {
        this.model = model;
        outcome.setWrapText(true);
        outcome.setMaxWidth(Double.MAX_VALUE);
        outcome.setMinHeight(Region.USE_PREF_SIZE); // dwa wiersze tekstu zamiast wielokropka
        delete.getStyleClass().add("danger");
        delete.setOnAction(event -> model.toggleDelete());
        keepRaw.getStyleClass().add("soft-accent");
        keepRaw.setOnAction(event -> model.toggleKeepRaw());
        ignore.getStyleClass().add("ignore-button");
        ignore.setOnAction(event -> model.toggleIgnore());
        for (Button button : new Button[] {delete, keepRaw, ignore}) {
            // Przyciski nie przejmują fokusu, żeby spacja i strzałki nie trafiały do nich.
            button.setFocusTraversable(false);
            button.setMaxWidth(Double.MAX_VALUE);
        }
        model.selectedProperty().addListener((obs, oldTile, newTile) -> {
            if (oldTile != null) {
                oldTile.markProperty().removeListener(markListener);
            }
            if (newTile != null) {
                newTile.markProperty().addListener(markListener);
            }
            update();
        });
        model.selectionStateProperty().addListener((obs, oldState, newState) -> update());
        update();
    }

    Node outcome() {
        return outcome;
    }

    Button deleteButton() {
        return delete;
    }

    Button keepRawButton() {
        return keepRaw;
    }

    Button ignoreButton() {
        return ignore;
    }

    private void update() {
        PhotoTile tile = model.selectedProperty().get();
        for (Node node : new Node[] {outcome, delete, keepRaw, ignore}) {
            node.setVisible(tile != null);
        }
        if (tile == null) {
            return;
        }
        var state = model.selectionStateProperty().get();
        boolean many = state.count() > 1;
        // Przy wielu zaznaczonych: wspólne oznaczenie albo null, gdy są różne.
        Mark mark = many ? state.mark() : tile.mark();
        outcome.setText(many ? Messages.get("photoSelection.selectedCount", state.count()) : tile.outcome());
        setState(outcome, mark == Mark.DELETE ? "delete" : mark == Mark.KEEP_RAW ? "raw"
                : mark == Mark.IGNORE ? "ignored" : null);

        delete.setText(Messages.get(mark == Mark.DELETE ? "photoSelection.undoDelete" : "photoSelection.delete"));
        setState(delete, mark == Mark.DELETE ? "on" : null);

        ignore.setText(Messages.get(mark == Mark.IGNORE ? "photoSelection.undoIgnore" : "photoSelection.ignore"));
        setState(ignore, mark == Mark.IGNORE ? "on" : null);

        boolean hasRaw = many ? state.anyRaw() : tile.photo().hasRaw();
        keepRaw.setDisable(!hasRaw);
        keepRaw.setText(Messages.get(!hasRaw ? "photoSelection.noRaw"
                : mark == Mark.KEEP_RAW ? "photoSelection.undoKeepRaw" : "photoSelection.keepRaw"));
        setState(keepRaw, mark == Mark.KEEP_RAW ? "on" : null);
    }

    /** Ustawia jedną z klas stanu ({@code on}, {@code delete}, {@code raw}, {@code ignored}) albo żadną. */
    private static void setState(Node node, String state) {
        node.getStyleClass().removeAll("on", "delete", "raw", "ignored");
        if (state != null) {
            node.getStyleClass().add(state);
        }
    }
}
