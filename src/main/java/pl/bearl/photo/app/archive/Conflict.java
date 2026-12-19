package pl.bearl.photo.app.archive;

import pl.bearl.photo.domain.Photo;
import pl.bearl.photo.domain.PhotoFile;
import pl.bearl.photo.domain.plan.PlanItem;

/**
 * Konflikt nazw: w folderze docelowym jest już inny plik o nazwie pliku z planu.
 * Nadpisywanie nie jest możliwe, więc użytkownik pomija zdjęcie albo wybiera inny folder.
 *
 * @param photo    zdjęcie z karty
 * @param item     pozycja planu, która trafiłaby na zajętą nazwę (kopia albo miniaturka)
 * @param cardFile plik z karty, z którego powstałby plik w archiwum
 * @param stored   plik, który już jest w archiwum
 */
public record Conflict(Photo photo, PlanItem item, PhotoFile cardFile, StoredFile stored) {

    /** Czy konflikt dotyczy miniaturki, a nie samego zdjęcia. */
    public boolean isThumbnail() {
        return item instanceof PlanItem.WriteThumbnail;
    }
}
