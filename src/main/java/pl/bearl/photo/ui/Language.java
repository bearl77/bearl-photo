package pl.bearl.photo.ui;

import java.util.Locale;

/** Języki interfejsu. Kod języka służy też do zapisu wyboru w ustawieniach. */
public enum Language {
    POLISH("pl", "PL"),
    ENGLISH("en", "EN");

    private final String code;
    private final String label;

    Language(String code, String label) {
        this.code = code;
        this.label = label;
    }

    public String code() {
        return code;
    }

    /** Krótka nazwa na przełączniku w nagłówku, np. „PL”. */
    public String label() {
        return label;
    }

    public Locale locale() {
        return Locale.forLanguageTag(code);
    }

    /**
     * Język zapisany w ustawieniach, a gdy go nie ma (pierwsze uruchomienie): polski dla
     * systemu po polsku, angielski dla każdego innego.
     */
    public static Language choose(String saved, Locale system) {
        for (Language language : values()) {
            if (language.code.equals(saved)) {
                return language;
            }
        }
        return POLISH.code.equals(system.getLanguage()) ? POLISH : ENGLISH;
    }
}
