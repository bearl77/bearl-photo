package pl.bearl.photo.app.command;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class CommandHistoryTest {

    private final List<String> state = new ArrayList<>();
    private final CommandHistory history = new CommandHistory();

    @Test
    void undoGoesBackFromNewestToOldest() {
        history.execute(add("a"));
        history.execute(add("b"));

        history.undo();
        assertThat(state).containsExactly("a");
        history.undo();
        assertThat(state).isEmpty();
        assertThat(history.canUndo()).isFalse();
    }

    @Test
    void redoRepeatsUndoneInReverseOrder() {
        history.execute(add("a"));
        history.execute(add("b"));
        history.undo();
        history.undo();

        history.redo();
        assertThat(state).containsExactly("a");
        history.redo();
        assertThat(state).containsExactly("a", "b");
        assertThat(history.canRedo()).isFalse();
    }

    @Test
    void newCommandAfterUndoClearsRedo() {
        history.execute(add("a"));
        history.undo();

        history.execute(add("c"));

        assertThat(history.canRedo()).isFalse();
        history.redo();
        assertThat(state).containsExactly("c");
    }

    @Test
    void undoAndRedoOnEmptyHistoryDoNothing() {
        history.undo();
        history.redo();

        assertThat(state).isEmpty();
        assertThat(history.canUndo()).isFalse();
        assertThat(history.canRedo()).isFalse();
    }

    private Command add(String value) {
        return new Command() {
            @Override
            public void execute() {
                state.add(value);
            }

            @Override
            public void undo() {
                state.remove(value);
            }
        };
    }
}
