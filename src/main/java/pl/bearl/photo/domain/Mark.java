package pl.bearl.photo.domain;

/**
 * Decyzja użytkownika o zdjęciu w selekcji (E3). Zdjęcie ma zawsze dokładnie
 * jedną decyzję: oznaczenie do usunięcia i zachowanie RAW wykluczają się.
 */
public enum Mark {
    /** Bez oznaczenia: zdjęcie trafi do archiwum jako JPG, RAW zostanie usunięty z karty. */
    NONE,
    /** Do usunięcia z karty (JPG i RAW), bez archiwizacji. */
    DELETE,
    /** Do archiwizacji jako RAW (CR3); JPG zostanie usunięty z karty. Tylko dla zdjęć z RAW. */
    KEEP_RAW,
    /** Ignorowane w tej sesji: poza planem, nic nie jest kopiowane ani usuwane, oba pliki zostają na karcie. */
    IGNORE
}
