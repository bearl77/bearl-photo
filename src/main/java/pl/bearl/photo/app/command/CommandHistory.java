package pl.bearl.photo.app.command;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Historia poleceń dla Ctrl+Z i Ctrl+Y.
 *
 * <ul>
 *   <li>{@link #undo()} cofa polecenia od najnowszego do najstarszego,</li>
 *   <li>{@link #redo()} ponawia cofnięte w odwrotnej kolejności,</li>
 *   <li>nowe polecenie po cofnięciu kasuje możliwość ponowienia.</li>
 * </ul>
 */
public final class CommandHistory {

    private final Deque<Command> done = new ArrayDeque<>();
    private final Deque<Command> undone = new ArrayDeque<>();

    /** Wykonuje polecenie i zapisuje je w historii. */
    public void execute(Command command) {
        command.execute();
        done.push(command);
        undone.clear();
    }

    /** Cofa ostatnie polecenie; bez skutku, gdy nie ma czego cofać. */
    public void undo() {
        if (!done.isEmpty()) {
            Command command = done.pop();
            command.undo();
            undone.push(command);
        }
    }

    /** Ponawia ostatnio cofnięte polecenie; bez skutku, gdy nie ma czego ponawiać. */
    public void redo() {
        if (!undone.isEmpty()) {
            Command command = undone.pop();
            command.execute();
            done.push(command);
        }
    }

    public boolean canUndo() {
        return !done.isEmpty();
    }

    public boolean canRedo() {
        return !undone.isEmpty();
    }
}
