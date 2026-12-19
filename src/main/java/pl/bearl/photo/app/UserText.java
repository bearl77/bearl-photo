package pl.bearl.photo.app;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/**
 * Tekst dla użytkownika niezależny od języka: klucz tekstu z argumentami albo gotowy
 * tekst (np. komunikat systemu operacyjnego). Interfejs składa z niego zdanie w
 * wybranym języku, więc po przełączeniu języka komunikat zmienia się razem z resztą.
 *
 * @param key   klucz tekstu albo {@code null} dla gotowego tekstu
 * @param args  argumenty klucza
 * @param plain gotowy tekst, gdy nie ma klucza; inaczej pusty
 */
public record UserText(String key, List<Object> args, String plain) {

    /** Brak tekstu (np. pozycja wykonana bez błędu). */
    public static final UserText NONE = plain("");

    public UserText {
        args = List.copyOf(args);
        plain = Objects.requireNonNull(plain);
    }

    /** Tekst z klucza; argumenty to zwykle ścieżki i liczby. */
    public static UserText of(String key, Object... args) {
        return new UserText(Objects.requireNonNull(key), Arrays.stream(args).<Object>map(String::valueOf).toList(), "");
    }

    /** Gotowy tekst, którego nie tłumaczymy. */
    public static UserText plain(String text) {
        return new UserText(null, List.of(), String.valueOf(text));
    }

    /** Tekst błędu: klucz, gdy wyjątek (albo jego przyczyna) go niesie, inaczej komunikat wyjątku. */
    public static UserText from(Throwable error) {
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            if (cause instanceof Localized localized) {
                return localized.text();
            }
        }
        return plain(String.valueOf(error.getMessage()));
    }

    public boolean localized() {
        return key != null;
    }

    public boolean isEmpty() {
        return key == null && plain.isEmpty();
    }

    /** Wyjątek z tekstem dla użytkownika w postaci klucza. */
    public interface Localized {
        UserText text();
    }

    @Override
    public String toString() {
        return key == null ? plain : key + args;
    }
}
