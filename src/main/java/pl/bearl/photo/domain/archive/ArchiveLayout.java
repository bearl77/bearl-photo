package pl.bearl.photo.domain.archive;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import pl.bearl.photo.domain.plan.PlanItem;

/**
 * Układ folderu docelowego: trzy podfoldery bez dalszego podziału.
 * Pliki trafiają bezpośrednio do nich, pod swoimi nazwami z karty.
 */
public final class ArchiveLayout {

    public static final String THUMBNAILS = "minis";
    public static final String RAW = "RAW";
    public static final String JPG = "JPG";

    /** Podfoldery w kolejności, w jakiej pokazuje je ekran E5. */
    public static final List<String> SUBFOLDERS = List.of(THUMBNAILS, RAW, JPG);

    private ArchiveLayout() {
    }

    /**
     * Ścieżka pliku w archiwum dla pozycji kopiowania albo zapisu miniaturki.
     * Usunięcia z karty nie mają pliku w archiwum.
     */
    public static Optional<Path> targetOf(PlanItem item, Path root) {
        return switch (item) {
            case PlanItem.CopyFile copy -> Optional.of(root.resolve(
                    copy.folder() == PlanItem.ArchiveFolder.RAW ? RAW : JPG).resolve(copy.fileName()));
            case PlanItem.WriteThumbnail thumbnail -> Optional.of(root.resolve(THUMBNAILS).resolve(thumbnail.fileName()));
            case PlanItem.DeleteFromCard delete -> Optional.empty();
        };
    }
}
