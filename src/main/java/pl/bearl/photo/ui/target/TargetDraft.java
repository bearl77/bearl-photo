package pl.bearl.photo.ui.target;

import java.util.Objects;
import pl.bearl.photo.app.archive.TargetKind;

/**
 * Wpisane na ekranie E5 wartości, które mają przetrwać wyjście z ekranu i powrót
 * (np. E5 → E4 → E5): rodzaj lokalizacji, ścieżka i nowy folder.
 */
public record TargetDraft(TargetKind kind, String path, boolean createFolder, String folderName) {

    public TargetDraft {
        Objects.requireNonNull(kind);
        path = path == null ? "" : path;
        folderName = folderName == null ? "" : folderName;
    }
}
