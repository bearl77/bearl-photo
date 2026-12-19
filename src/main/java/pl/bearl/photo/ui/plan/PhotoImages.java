package pl.bearl.photo.ui.plan;

import java.util.Optional;
import java.util.function.Consumer;
import pl.bearl.photo.app.port.PreviewImage;
import pl.bearl.photo.domain.Photo;

/**
 * Obrazy zdjęć wczytane już w selekcji (E3): miniaturki do listy pozycji
 * i podglądy do powiększenia. Plan nie czyta karty sam.
 */
public interface PhotoImages {

    Optional<PreviewImage> thumbnail(Photo photo);

    /** Podgląd zdjęcia; wynik przychodzi w wątku okna, pusty przy błędzie odczytu. */
    void preview(Photo photo, Consumer<Optional<PreviewImage>> callback);

    /** Czy obracać obrazy według orientacji (przełącznik z E3). */
    boolean respectOrientation();
}
