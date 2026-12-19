package pl.bearl.photo.app;

import java.io.IOException;

/** Błąd wejścia-wyjścia z tekstem dla użytkownika w postaci klucza (komunikat dla logu to klucz z argumentami). */
public class LocalizedIOException extends IOException implements UserText.Localized {

    private final UserText text;

    public LocalizedIOException(UserText text) {
        super(text.toString());
        this.text = text;
    }

    public LocalizedIOException(UserText text, Throwable cause) {
        super(text.toString(), cause);
        this.text = text;
    }

    @Override
    public UserText text() {
        return text;
    }
}
