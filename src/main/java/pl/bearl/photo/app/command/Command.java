package pl.bearl.photo.app.command;

/**
 * Akcja użytkownika, którą da się cofnąć (wzorzec polecenie).
 * {@link #undo()} przywraca dokładnie stan sprzed {@link #execute()}.
 */
public interface Command {

    void execute();

    void undo();
}
