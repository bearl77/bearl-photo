package pl.bearl.photo.ui.photoselection;

import java.util.function.Predicate;
import pl.bearl.photo.domain.Photo;

/**
 * Filtr widoku siatki w E3. Zmienia tylko to, co widać: nie zmienia
 * oznaczeń, a ukryte zdjęcia nadal trafiają do planu. Lista będzie
 * rozszerzana w kolejnych iteracjach.
 */
public enum PhotoFilter {
    /** Wszystkie zdjęcia folderu (domyślnie). */
    ALL(photo -> true),
    /** Zdjęcia, które na karcie mają wyłącznie plik JPG. */
    JPG_ONLY(photo -> !photo.hasRaw());

    private final Predicate<Photo> shows;

    PhotoFilter(Predicate<Photo> shows) {
        this.shows = shows;
    }

    public boolean shows(Photo photo) {
        return shows.test(photo);
    }
}
