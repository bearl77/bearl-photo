package pl.bearl.photo.app.archive;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import pl.bearl.photo.app.port.ArchiveStore;
import pl.bearl.photo.domain.Photo;
import pl.bearl.photo.domain.archive.ArchiveLayout;
import pl.bearl.photo.domain.plan.Plan;
import pl.bearl.photo.domain.plan.PlanItem;

/**
 * Szuka w folderze docelowym plików o nazwach z planu (krok 11).
 *
 * <ul>
 *   <li>Plik o tej samej nazwie i tej samej sumie kontrolnej to duplikat: zdjęcie
 *       zgrane wcześniej. Nie jest kopiowane ponownie, bez pytania.</li>
 *   <li>Inny plik pod tą samą nazwą to konflikt. Sumy liczymy tylko przy równych
 *       rozmiarach; różny rozmiar oznacza od razu inny plik.</li>
 *   <li>Istniejąca miniaturka zdjęcia, które jest duplikatem, też jest duplikatem.
 *       Przy zdjęciu, którego w archiwum nie ma, oznacza konflikt.</li>
 * </ul>
 */
public final class ConflictFinder {

    private final ArchiveStore store;

    public ConflictFinder(ArchiveStore store) {
        this.store = store;
    }

    public TargetReport find(Plan plan, Path target) throws IOException {
        var duplicates = new ArrayList<PlanItem>();
        var conflicts = new ArrayList<Conflict>();
        Set<Photo> duplicatePhotos = new HashSet<>();
        Set<Photo> conflictPhotos = new HashSet<>();
        for (PlanItem item : plan.includedItems()) {
            if (item instanceof PlanItem.CopyFile copy) {
                Optional<StoredFile> stored = store.find(ArchiveLayout.targetOf(copy, target).orElseThrow());
                if (stored.isEmpty()) {
                    continue;
                }
                if (sameContent(copy.file().path(), copy.file().size(), stored.get())) {
                    duplicates.add(copy);
                    duplicatePhotos.add(copy.photo());
                } else {
                    conflicts.add(new Conflict(copy.photo(), copy, copy.file(), stored.get()));
                    conflictPhotos.add(copy.photo());
                }
            }
        }
        for (PlanItem item : plan.includedItems()) {
            if (item instanceof PlanItem.WriteThumbnail thumbnail && !conflictPhotos.contains(thumbnail.photo())) {
                Optional<StoredFile> stored = store.find(ArchiveLayout.targetOf(thumbnail, target).orElseThrow());
                if (stored.isEmpty()) {
                    continue;
                }
                if (duplicatePhotos.contains(thumbnail.photo())) {
                    duplicates.add(thumbnail);
                } else {
                    conflicts.add(new Conflict(thumbnail.photo(), thumbnail, thumbnail.source(), stored.get()));
                }
            }
        }
        return new TargetReport(target, duplicates, conflicts);
    }

    private boolean sameContent(Path cardFile, long cardSize, StoredFile stored) throws IOException {
        return cardSize == stored.size() && store.checksum(cardFile).equals(store.checksum(stored.path()));
    }
}
