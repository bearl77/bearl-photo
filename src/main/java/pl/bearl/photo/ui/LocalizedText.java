package pl.bearl.photo.ui;

import java.util.function.Supplier;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.value.ChangeListener;
import javafx.beans.value.WeakChangeListener;

/**
 * Tekst w modelu widoku, który sam się tłumaczy po zmianie języka interfejsu.
 * Zamiast gotowego zdania pamięta sposób jego złożenia ({@link #setLocalized})
 * i składa je od nowa w nowym języku. Tekst ustawiony przez {@link #set} (np. ścieżka)
 * zostaje bez zmian.
 */
public final class LocalizedText extends SimpleStringProperty {

    private Supplier<String> source = () -> "";
    /** Trzymany w polu: słuchacz jest zarejestrowany słabo, żeby nie przedłużać życia modelu widoku. */
    private final ChangeListener<Language> refresh = (obs, oldLanguage, newLanguage) -> super.set(source.get());

    public LocalizedText() {
        super("");
        Messages.languageProperty().addListener(new WeakChangeListener<>(refresh));
    }

    /** Ustawia tekst składany z tekstów interfejsu; po zmianie języka zostanie złożony ponownie. */
    public void setLocalized(Supplier<String> text) {
        source = text;
        super.set(text.get());
    }

    @Override
    public void set(String value) {
        source = () -> value;
        super.set(value);
    }
}
