package pl.bearl.photo.app.archive;

import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import pl.bearl.photo.app.port.ArchiveStore;
import pl.bearl.photo.domain.archive.ArchiveLayout;

/**
 * Sprawdzenie folderu docelowego na ekranie E5 (krok 11): czy ścieżka istnieje,
 * czy można w niej zapisywać, które podfoldery już są i czy wystarczy miejsca.
 * Niczego nie zakłada: nowy folder i podfoldery powstają dopiero przy wykonaniu planu.
 */
public final class TargetCheck {

    private TargetCheck() {
    }

    /**
     * @param baseText  ścieżka wpisana przez użytkownika (lokalna albo smb://)
     * @param newFolder nazwa nowego folderu zakładanego w tej ścieżce, jeśli użytkownik go zakłada
     * @param needed    miejsce potrzebne na pliki z planu, w bajtach
     */
    public static Result check(ArchiveStore store, String baseText, Optional<String> newFolder, long needed) {
        if (baseText == null || baseText.isBlank()) {
            return Result.problem(Problem.EMPTY, null, needed);
        }
        Path base;
        try {
            base = store.resolve(baseText.strip());
        } catch (ArchiveStore.InvalidTargetException e) {
            return Result.problem(Problem.valueOf(e.reason()), null, needed);
        }
        FolderState baseState = store.inspect(base);
        if (!baseState.exists()) {
            return Result.problem(Problem.BASE_MISSING, base, needed);
        }
        if (!baseState.directory()) {
            return Result.problem(Problem.NOT_DIRECTORY, base, needed);
        }
        Path target = base;
        if (newFolder.isPresent()) {
            String name = newFolder.get().strip();
            if (!isValidName(name)) {
                return Result.problem(Problem.BAD_NAME, base, needed);
            }
            try {
                target = base.resolve(name);
            } catch (InvalidPathException e) {
                return Result.problem(Problem.INVALID_PATH, base, needed); // np. znaki spoza kodowania systemu
            }
        }
        FolderState state = store.inspect(target);
        if (state.exists() && !state.directory()) {
            return Result.problem(Problem.NOT_DIRECTORY, target, needed);
        }
        var subfolders = new ArrayList<Subfolder>();
        for (String name : ArchiveLayout.SUBFOLDERS) {
            FolderState sub = state.exists() ? store.inspect(target.resolve(name)) : null;
            if (sub != null && sub.exists() && !sub.directory()) {
                return Result.problem(Problem.NOT_DIRECTORY, target.resolve(name), needed);
            }
            subfolders.add(new Subfolder(name, sub != null && sub.exists()));
        }
        Problem problem = Problem.NONE;
        if (!state.writable()) {
            problem = Problem.NOT_WRITABLE;
        } else if (state.usableSpace().isPresent() && state.usableSpace().getAsLong() < needed) {
            problem = Problem.NO_SPACE;
        }
        return new Result(target, problem, state.exists(), List.copyOf(subfolders), state.usableSpace(), needed);
    }

    /** Nazwa jednego folderu: bez ukośników i bez „.” ani „..”. */
    static boolean isValidName(String name) {
        return !name.isEmpty() && !name.equals(".") && !name.equals("..")
                && name.indexOf('/') < 0 && name.indexOf('\\') < 0 && name.indexOf('\0') < 0;
    }

    /** Co nie pozwala użyć folderu; {@link #NONE}, gdy wszystko w porządku. */
    public enum Problem {
        NONE,
        /** Nie wpisano ścieżki. */
        EMPTY,
        /** Adres smb:// wskazuje udział, którego system nie zamontował. */
        NOT_MOUNTED,
        /** Ścieżki nie da się odczytać, np. adres sieciowy bez nazwy udziału. */
        INVALID_PATH,
        /** Wskazana ścieżka nie istnieje. */
        BASE_MISSING,
        /** Pod ścieżką jest plik, a nie folder. */
        NOT_DIRECTORY,
        /** Niepoprawna nazwa nowego folderu. */
        BAD_NAME,
        /** Brak prawa zapisu. */
        NOT_WRITABLE,
        /** Za mało wolnego miejsca na pliki z planu. */
        NO_SPACE
    }

    /** Podfolder archiwum i informacja, czy już istnieje. */
    public record Subfolder(String name, boolean exists) {
    }

    /**
     * @param target       folder docelowy (ze ścieżką nowego folderu, jeśli jest zakładany); pusty przy złej ścieżce
     * @param problem      co nie pozwala użyć folderu
     * @param targetExists czy folder docelowy już istnieje
     * @param subfolders   podfoldery miniaturki, RAW i JPG
     * @param free         wolne miejsce, jeśli system je podaje
     * @param needed       potrzebne miejsce
     */
    public record Result(Path target, Problem problem, boolean targetExists, List<Subfolder> subfolders,
                         OptionalLong free, long needed) {

        static Result problem(Problem problem, Path target, long needed) {
            return new Result(target, problem, false, List.of(), OptionalLong.empty(), needed);
        }

        public boolean usable() {
            return problem == Problem.NONE;
        }
    }
}
