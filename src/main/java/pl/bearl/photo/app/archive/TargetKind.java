package pl.bearl.photo.app.archive;

/** Rodzaj lokalizacji folderu docelowego wybrany na ekranie E5. */
public enum TargetKind {
    /** Folder na dysku komputera. */
    LOCAL,
    /** Udział sieciowy: smb://serwer/udział albo zamontowany na stałe folder, np. /mnt/zdjecia. */
    NETWORK
}
