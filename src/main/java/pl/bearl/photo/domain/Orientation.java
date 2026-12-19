package pl.bearl.photo.domain;

/**
 * Orientacja zdjęcia zapisana przez aparat w EXIF (znacznik Orientation, wartości 1–8).
 *
 * <p>Aparat nie obraca pikseli: zapisuje obraz tak, jak widzi go matryca, i
 * dopisuje, jak go obrócić przy wyświetlaniu. Każdą wartość opisujemy jako
 * dwa kroki wykonywane po kolei: najpierw ewentualne odbicie w poziomie,
 * potem obrót o wielokrotność 90° zgodnie z ruchem wskazówek zegara.
 */
public enum Orientation {
    /** 1: bez zmian. */
    NORMAL(1, false, 0),
    /** 2: odbicie w poziomie. */
    MIRROR_HORIZONTAL(2, true, 0),
    /** 3: obrót o 180°. */
    ROTATE_180(3, false, 2),
    /** 4: odbicie w pionie (= odbicie w poziomie i obrót o 180°). */
    MIRROR_VERTICAL(4, true, 2),
    /** 5: zamiana osi (= odbicie w poziomie i obrót o 270°). */
    TRANSPOSE(5, true, 3),
    /** 6: obrót o 90° w prawo; typowe zdjęcie pionowe. */
    ROTATE_90_CW(6, false, 1),
    /** 7: zamiana osi na krzyż (= odbicie w poziomie i obrót o 90°). */
    TRANSVERSE(7, true, 1),
    /** 8: obrót o 90° w lewo; zdjęcie pionowe trzymane odwrotnie. */
    ROTATE_270_CW(8, false, 3);

    private final int exifValue;
    private final boolean mirrored;
    private final int quarterTurns;

    Orientation(int exifValue, boolean mirrored, int quarterTurns) {
        this.exifValue = exifValue;
        this.mirrored = mirrored;
        this.quarterTurns = quarterTurns;
    }

    /** Orientacja z wartości EXIF; brak lub nieznana wartość oznacza {@link #NORMAL}. */
    public static Orientation fromExif(int value) {
        for (Orientation orientation : values()) {
            if (orientation.exifValue == value) {
                return orientation;
            }
        }
        return NORMAL;
    }

    /** Wartość znacznika EXIF (1–8). */
    public int exifValue() {
        return exifValue;
    }

    /** Czy przed obrotem trzeba odbić obraz w poziomie. */
    public boolean mirrored() {
        return mirrored;
    }

    /** Liczba obrotów o 90° zgodnie z ruchem wskazówek zegara (0–3), po ewentualnym odbiciu. */
    public int quarterTurns() {
        return quarterTurns;
    }

    /** Czy po zastosowaniu orientacji szerokość i wysokość zamieniają się miejscami. */
    public boolean swapsSides() {
        return quarterTurns % 2 == 1;
    }
}
