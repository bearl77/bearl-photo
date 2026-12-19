package pl.bearl.photo.ui.photoselection;

import java.nio.file.Path;
import java.util.Optional;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import pl.bearl.photo.app.port.PreviewImage;
import pl.bearl.photo.domain.Mark;
import pl.bearl.photo.domain.Photo;
import pl.bearl.photo.domain.PhotoFile;
import pl.bearl.photo.ui.Formats;
import pl.bearl.photo.ui.Messages;

/**
 * Jedno zdjęcie w siatce E3 razem z jego miniaturką (gdy już jest wczytana)
 * i oznaczeniem. Oba ustawia tylko model widoku, w wątku okna.
 */
public final class PhotoTile {

    private final Photo photo;
    private PreviewImage thumbnail;
    private boolean failed;
    private final ReadOnlyObjectWrapper<Mark> mark = new ReadOnlyObjectWrapper<>(Mark.NONE);

    PhotoTile(Photo photo) {
        this.photo = photo;
    }

    public Photo photo() {
        return photo;
    }

    /** Miniaturka; pusta, dopóki się nie wczyta albo gdy odczyt się nie udał. */
    public Optional<PreviewImage> thumbnail() {
        return Optional.ofNullable(thumbnail);
    }

    /** Czy odczyt miniaturki się nie udał (np. uszkodzony plik). */
    public boolean failed() {
        return failed;
    }

    /** Bieżące oznaczenie zdjęcia; widok słucha zmian, żeby odświeżyć kafelek. */
    public ReadOnlyObjectProperty<Mark> markProperty() {
        return mark.getReadOnlyProperty();
    }

    public Mark mark() {
        return mark.get();
    }

    /** Co stanie się ze zdjęciem przy bieżącym oznaczeniu, np. „Archiwizacja jako JPG.”. */
    public String outcome() {
        return switch (mark.get()) {
            case DELETE -> Messages.get(photo.hasRaw() ? "outcome.delete.both" : "outcome.delete.jpg");
            case KEEP_RAW -> Messages.get("outcome.keepRaw");
            case IGNORE -> Messages.get("outcome.ignore");
            case NONE -> Messages.get(photo.hasRaw() ? "outcome.archiveJpg.dropRaw" : "outcome.archiveJpg");
        };
    }

    /** Oznaczenie formatu na kafelku: „RAW+JPG” albo „JPG”. */
    public String formatLabel() {
        return Messages.get(photo.hasRaw() ? "photoSelection.format.both" : "photoSelection.format.jpg");
    }

    /** Pliki zdjęcia z rozmiarami, np. „IMG_0001.CR3 · 46,1 MB   IMG_0001.JPG · 9,7 MB”. */
    public String filesDescription() {
        String jpg = describe(photo.jpg());
        return photo.raw()
                .map(raw -> describe(raw) + "   " + jpg)
                .orElseGet(() -> Messages.get("photoSelection.jpgOnly", jpg));
    }

    /** Skąd jest podgląd: „podgląd z CR3” albo „podgląd z JPG”. */
    public String previewSourceLabel() {
        return Messages.get(photo.hasRaw() ? "photoSelection.previewFromRaw" : "photoSelection.previewFromJpg");
    }

    /**
     * Plik, z którego czytamy miniaturkę i podgląd: CR3, jeśli jest (gotowe
     * obrazy w nagłówku, mniej danych z karty), w przeciwnym razie JPG.
     */
    Path previewSource() {
        return photo.raw().orElse(photo.jpg()).path();
    }

    void showThumbnail(PreviewImage image) {
        this.thumbnail = image;
    }

    void setMark(Mark value) {
        mark.set(value);
    }

    void markFailed() {
        this.failed = true;
    }

    private static String describe(PhotoFile file) {
        return file.path().getFileName() + " · " + Formats.size(file.size());
    }
}
