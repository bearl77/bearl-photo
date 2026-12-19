package pl.bearl.photo.app.resume;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import pl.bearl.photo.app.port.CardFiles;
import pl.bearl.photo.domain.PhotoFile;
import pl.bearl.photo.domain.plan.PlanItem;

/**
 * Sprawdzenie karty przed wznowieniem planu: pliki niewykonanych pozycji muszą być
 * na karcie takie same jak przy zapisie planu (ten sam rozmiar i data zmiany).
 *
 * <p>Brak albo zmiana pliku do skopiowania blokuje wznowienie, bo do archiwum trafiłby
 * inny plik albo żaden. Brak pliku, który miał być tylko usunięty, jest ostrzeżeniem:
 * taki plik zostanie pominięty przy usuwaniu.
 */
public final class ResumeCheck {

    private ResumeCheck() {
    }

    public static Result check(SavedRun run, CardFiles card) throws IOException {
        var blocking = new ArrayList<String>();
        var warnings = new ArrayList<String>();
        for (PlanItem item : run.remaining()) {
            switch (item) {
                case PlanItem.CopyFile copy -> require(copy.file(), card, blocking);
                case PlanItem.WriteThumbnail thumbnail -> require(thumbnail.source(), card, blocking);
                case PlanItem.DeleteFromCard delete -> {
                    if (!run.keepCard()) {
                        require(delete.file(), card, warnings);
                    }
                }
            }
        }
        return new Result(blocking.stream().distinct().toList(),
                warnings.stream().distinct().filter(name -> !blocking.contains(name)).toList());
    }

    private static void require(PhotoFile file, CardFiles card, List<String> problems) throws IOException {
        if (!card.unchanged(file)) {
            problems.add(file.path().getFileName().toString());
        }
    }

    /**
     * @param blocking pliki do skopiowania, których brak na karcie albo które się zmieniły
     * @param warnings pliki do usunięcia, których brak albo które się zmieniły
     */
    public record Result(List<String> blocking, List<String> warnings) {
        public boolean ok() {
            return blocking.isEmpty();
        }
    }
}
