package pl.bearl.photo.domain;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Łączy pliki RAW i JPG w zdjęcia według reguł z analizy:
 * <ul>
 *   <li>listę zdjęć wyznaczają pliki JPG,</li>
 *   <li>parę tworzą pliki z tego samego folderu o tej samej nazwie (wielkość liter bez znaczenia),</li>
 *   <li>JPG bez RAW to zdjęcie tylko w JPG,</li>
 *   <li>RAW bez JPG nie jest zdjęciem: trafia do listy plików nieprzypisanych.</li>
 * </ul>
 */
public final class PhotoPairing {

    private PhotoPairing() {
    }

    public static PairingResult pair(Collection<PhotoFile> files) {
        Map<Key, Slot> slots = new LinkedHashMap<>();
        List<PhotoFile> unmatched = new ArrayList<>();

        for (PhotoFile file : files) {
            Slot slot = slots.computeIfAbsent(Key.of(file), k -> new Slot());
            if (!slot.put(file)) {
                unmatched.add(file);
            }
        }

        List<Photo> photos = new ArrayList<>();
        for (Slot slot : slots.values()) {
            if (slot.jpg == null) {
                unmatched.add(slot.raw);
            } else {
                photos.add(new Photo(slot.jpg, Optional.ofNullable(slot.raw)));
            }
        }
        photos.sort(Comparator.comparing(Photo::name));
        unmatched.sort(Comparator.comparing(PhotoFile::path));
        return new PairingResult(photos, unmatched);
    }

    /** Klucz pary: folder i nazwa bez rozszerzenia, bez względu na wielkość liter. */
    private record Key(Path folder, String baseName) {
        static Key of(PhotoFile file) {
            return new Key(file.folder(), file.baseName().toUpperCase(Locale.ROOT));
        }
    }

    /** Miejsce na pliki jednego zdjęcia podczas łączenia. */
    private static final class Slot {
        private PhotoFile jpg;
        private PhotoFile raw;

        /** Zapisuje plik; zwraca {@code false}, gdy miejsce na ten format jest już zajęte. */
        boolean put(PhotoFile file) {
            if (file.format() == FileFormat.JPG && jpg == null) {
                jpg = file;
                return true;
            }
            if (file.format() == FileFormat.RAW && raw == null) {
                raw = file;
                return true;
            }
            return false;
        }
    }
}
