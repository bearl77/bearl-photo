package pl.bearl.photo.ui;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.text.MessageFormat;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import java.util.MissingResourceException;
import java.util.Properties;
import java.util.Set;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import pl.bearl.photo.app.UserText;

/**
 * Teksty interfejsu z plików {@code messages_<język>.properties} w pakiecie
 * {@code pl.bearl.photo.ui}, w bieżącym języku. Język można zmienić w trakcie
 * działania programu; obserwatorzy {@link #languageProperty()} odświeżają wtedy teksty.
 *
 * <p>Pliki są wczytywane wprost, a nie przez {@code ResourceBundle}, żeby brak
 * tekstu nigdy nie podsunął po cichu innego języka (np. języka systemu).
 */
public final class Messages {

    private static final Map<Language, Properties> TEXTS = new EnumMap<>(Language.class);
    private static final ReadOnlyObjectWrapper<Language> LANGUAGE = new ReadOnlyObjectWrapper<>(Language.POLISH);

    private Messages() {
    }

    /** Tekst o podanym kluczu w bieżącym języku, z wstawionymi argumentami ({@code {0}}, {@code {1}}, …). */
    public static String get(String key, Object... args) {
        String pattern = texts(language()).getProperty(key);
        if (pattern == null) {
            throw new MissingResourceException("Brak tekstu " + key + " (" + language().code() + ")",
                    Messages.class.getName(), key);
        }
        return args.length == 0 ? pattern : new MessageFormat(pattern, locale()).format(args);
    }

    /** Tekst z warstwy aplikacji (np. opis błędu) w bieżącym języku. */
    public static String text(UserText text) {
        return text.localized() ? get(text.key(), text.args().toArray()) : text.plain();
    }

    public static Language language() {
        return LANGUAGE.get();
    }

    public static Locale locale() {
        return language().locale();
    }

    /** Zmienia język interfejsu. Wywoływać w wątku okna. */
    public static void setLanguage(Language language) {
        LANGUAGE.set(language);
    }

    public static ReadOnlyObjectProperty<Language> languageProperty() {
        return LANGUAGE.getReadOnlyProperty();
    }

    /** Klucze tekstów danego języka (do testu zgodności plików). */
    static Set<String> keys(Language language) {
        return texts(language).stringPropertyNames();
    }

    /** Surowy wzorzec tekstu w danym języku (do testu zgodności plików). */
    static String pattern(Language language, String key) {
        return texts(language).getProperty(key);
    }

    private static synchronized Properties texts(Language language) {
        return TEXTS.computeIfAbsent(language, Messages::load);
    }

    private static Properties load(Language language) {
        String file = "messages_" + language.code() + ".properties";
        try (InputStream in = Messages.class.getResourceAsStream(file)) {
            if (in == null) {
                throw new IllegalStateException("Brak pliku tekstów " + file);
            }
            var properties = new Properties();
            properties.load(new InputStreamReader(in, StandardCharsets.UTF_8));
            return properties;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
