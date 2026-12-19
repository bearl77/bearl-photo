package pl.bearl.photo.domain.plan;

import pl.bearl.photo.domain.Photo;
import pl.bearl.photo.domain.PhotoFile;

/**
 * Jedna pozycja planu: jedno działanie na jednym pliku. Zbiór rodzajów jest
 * zamknięty (sealed), więc {@code switch} po pozycjach musi obsłużyć każdy.
 */
public sealed interface PlanItem permits PlanItem.CopyFile, PlanItem.WriteThumbnail, PlanItem.DeleteFromCard {

    /** Zdjęcie, którego dotyczy pozycja. */
    Photo photo();

    /** Rozmiar w bajtach: pliku z karty albo szacowany rozmiar miniaturki. */
    long size();

    /** Nazwa pliku, którego dotyczy pozycja (w archiwum albo na karcie). */
    String fileName();

    /** Skopiowanie zachowanej wersji zdjęcia do podfolderu RAW albo JPG. */
    record CopyFile(Photo photo, PhotoFile file, ArchiveFolder folder) implements PlanItem {
        @Override
        public long size() {
            return file.size();
        }

        @Override
        public String fileName() {
            return file.path().getFileName().toString();
        }
    }

    /**
     * Zapis miniaturki (dłuższy bok 1620 px) do podfolderu miniaturki. Ma nazwę
     * oryginału, najwyżej z innym rozszerzeniem: IMG_0001.JPG dla IMG_0001.CR3.
     *
     * @param source plik, z którego powstanie miniaturka (zachowana wersja zdjęcia)
     */
    record WriteThumbnail(Photo photo, PhotoFile source) implements PlanItem {

        /** Szacowany rozmiar miniaturki; prawdziwy znany jest dopiero po jej zapisaniu. */
        public static final long ESTIMATED_SIZE = 300_000;

        @Override
        public long size() {
            return ESTIMATED_SIZE;
        }

        @Override
        public String fileName() {
            return photo.jpg().path().getFileName().toString();
        }
    }

    /** Usunięcie pliku z karty, z podanego powodu. */
    record DeleteFromCard(Photo photo, PhotoFile file, DeleteReason reason) implements PlanItem {
        @Override
        public long size() {
            return file.size();
        }

        @Override
        public String fileName() {
            return file.path().getFileName().toString();
        }
    }

    /** Podfolder archiwum na zachowane pliki. */
    enum ArchiveFolder { RAW, JPG }

    /** Dlaczego plik znika z karty. */
    enum DeleteReason {
        /** Zdjęcie oznaczone do usunięcia (JPG i RAW). */
        MARKED,
        /** Niezachowana wersja: JPG przy zachowanym RAW albo RAW przy zachowanym JPG. */
        UNKEPT_VERSION,
        /** Plik skopiowany do archiwum, usuwany po weryfikacji sumą kontrolną. */
        ARCHIVED
    }
}
