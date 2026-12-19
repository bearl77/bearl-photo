package pl.bearl.photo.app.archive;

import java.nio.file.Path;
import java.util.List;
import pl.bearl.photo.domain.plan.PlanItem;

/**
 * Wynik sprawdzenia nazw w folderze docelowym.
 *
 * @param target     folder docelowy
 * @param duplicates pozycje, których pliki już są w archiwum (ta sama suma kontrolna);
 *                   nie są kopiowane, a plik z karty i tak zostanie usunięty po weryfikacji
 * @param conflicts  inne pliki pod tymi samymi nazwami, najwyżej jeden na zdjęcie
 */
public record TargetReport(Path target, List<PlanItem> duplicates, List<Conflict> conflicts) {

    public TargetReport {
        duplicates = List.copyOf(duplicates);
        conflicts = List.copyOf(conflicts);
    }

    /** Liczba zdjęć, których plik już jest w archiwum (miniaturki się nie liczą). */
    public long duplicatePhotos() {
        return duplicates.stream().filter(item -> item instanceof PlanItem.CopyFile).count();
    }
}
