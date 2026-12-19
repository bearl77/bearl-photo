package pl.bearl.photo.ui;

/** Tryb kolorów interfejsu. Kod trybu służy też do zapisu wyboru w ustawieniach. */
public enum ColorMode {
    LIGHT("light"),
    DARK("dark");

    private final String code;

    ColorMode(String code) {
        this.code = code;
    }

    public String code() {
        return code;
    }

    /**
     * Tryb zapisany w ustawieniach, a gdy go nie ma (pierwsze uruchomienie): taki,
     * jakiego używa system.
     */
    public static ColorMode choose(String saved, boolean systemDark) {
        for (ColorMode mode : values()) {
            if (mode.code.equals(saved)) {
                return mode;
            }
        }
        return systemDark ? DARK : LIGHT;
    }
}
