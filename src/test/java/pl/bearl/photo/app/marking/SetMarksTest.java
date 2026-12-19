package pl.bearl.photo.app.marking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import pl.bearl.photo.domain.Mark;
import pl.bearl.photo.domain.Marks;
import pl.bearl.photo.domain.Photo;
import pl.bearl.photo.domain.PhotoFile;

class SetMarksTest {

    private static final Photo WITH_RAW = Photo.withRaw(file("IMG_0001.JPG"), file("IMG_0001.CR3"));
    private static final Photo JPG_ONLY = Photo.jpgOnly(file("IMG_0002.JPG"));
    private static final Photo OTHER_RAW = Photo.withRaw(file("IMG_0003.JPG"), file("IMG_0003.CR3"));

    private final Marks marks = new Marks();

    @Test
    void deleteTogglesAndReplacesKeepRaw() {
        SetMarks.toggleKeepRaw(marks, WITH_RAW).orElseThrow().execute();

        SetMarks.toggleDelete(marks, WITH_RAW).execute();
        assertThat(marks.of(WITH_RAW)).isEqualTo(Mark.DELETE);

        SetMarks.toggleDelete(marks, WITH_RAW).execute();
        assertThat(marks.of(WITH_RAW)).isEqualTo(Mark.NONE);
    }

    @Test
    void keepRawReplacesDelete() {
        SetMarks.toggleDelete(marks, WITH_RAW).execute();

        SetMarks.toggleKeepRaw(marks, WITH_RAW).orElseThrow().execute();

        assertThat(marks.of(WITH_RAW)).isEqualTo(Mark.KEEP_RAW);
    }

    @Test
    void keepRawIsNotPossibleWithoutRaw() {
        assertThat(SetMarks.toggleKeepRaw(marks, JPG_ONLY)).isEmpty();
        assertThatThrownBy(() -> marks.set(Map.of(JPG_ONLY, Mark.KEEP_RAW)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void undoRestoresPreviousMarksOfAllPhotos() {
        SetMarks.toggleKeepRaw(marks, WITH_RAW).orElseThrow().execute();
        var bulk = new SetMarks(marks, Map.of(WITH_RAW, Mark.DELETE, JPG_ONLY, Mark.DELETE));
        bulk.execute();

        bulk.undo();

        assertThat(marks.of(WITH_RAW)).isEqualTo(Mark.KEEP_RAW);
        assertThat(marks.of(JPG_ONLY)).isEqualTo(Mark.NONE);
        assertThat(marks.count(Mark.DELETE)).isZero();
    }

    @Test
    void listenersGetChangedPhotos() {
        List<Set<Photo>> changes = new ArrayList<>();
        marks.addListener(changes::add);

        SetMarks.toggleDelete(marks, JPG_ONLY).execute();

        assertThat(changes).containsExactly(Set.of(JPG_ONLY));
    }

    @Test
    void bulkDeleteMarksAllAndSecondUseUnmarks() {
        var photos = List.of(WITH_RAW, JPG_ONLY);
        SetMarks.toggleDelete(marks, JPG_ONLY).execute();

        SetMarks.toggleDeleteAll(marks, photos).orElseThrow().execute();
        assertThat(marks.count(Mark.DELETE)).isEqualTo(2);

        SetMarks.toggleDeleteAll(marks, photos).orElseThrow().execute();
        assertThat(marks.count(Mark.DELETE)).isZero();
    }

    @Test
    void bulkKeepRawSkipsPhotosWithoutRaw() {
        SetMarks.toggleKeepRawAll(marks, List.of(WITH_RAW, JPG_ONLY)).orElseThrow().execute();

        assertThat(marks.of(WITH_RAW)).isEqualTo(Mark.KEEP_RAW);
        assertThat(marks.of(JPG_ONLY)).isEqualTo(Mark.NONE);
        assertThat(SetMarks.toggleKeepRawAll(marks, List.of(JPG_ONLY))).isEmpty();
    }

    @Test
    void bulkKeepRawLeavesPhotosMarkedForDeletion() {
        SetMarks.toggleDelete(marks, WITH_RAW).execute();

        SetMarks.toggleKeepRawAll(marks, List.of(WITH_RAW, OTHER_RAW)).orElseThrow().execute();
        assertThat(marks.of(WITH_RAW)).isEqualTo(Mark.DELETE);
        assertThat(marks.of(OTHER_RAW)).isEqualTo(Mark.KEEP_RAW);

        // Drugie użycie cofa zachowanie RAW, usunięcie nadal zostaje.
        SetMarks.toggleKeepRawAll(marks, List.of(WITH_RAW, OTHER_RAW)).orElseThrow().execute();
        assertThat(marks.of(WITH_RAW)).isEqualTo(Mark.DELETE);
        assertThat(marks.of(OTHER_RAW)).isEqualTo(Mark.NONE);

        assertThat(SetMarks.toggleKeepRawAll(marks, List.of(WITH_RAW, JPG_ONLY))).isEmpty();
    }

    @Test
    void bulkActionsForVisiblePhotosSkipIgnored() {
        SetMarks.toggleIgnoreSelected(marks, List.of(WITH_RAW)).orElseThrow().execute();

        SetMarks.toggleDeleteAll(marks, List.of(WITH_RAW, JPG_ONLY)).orElseThrow().execute();
        SetMarks.toggleKeepRawAll(marks, List.of(WITH_RAW, OTHER_RAW)).orElseThrow().execute();

        assertThat(marks.of(WITH_RAW)).isEqualTo(Mark.IGNORE);
        assertThat(marks.of(JPG_ONLY)).isEqualTo(Mark.DELETE);
        assertThat(marks.of(OTHER_RAW)).isEqualTo(Mark.KEEP_RAW);
    }

    @Test
    void selectionActionsReplaceOtherMarksAndToggleBack() {
        SetMarks.toggleDelete(marks, WITH_RAW).execute();

        SetMarks.toggleKeepRawSelected(marks, List.of(WITH_RAW, JPG_ONLY)).orElseThrow().execute();
        assertThat(marks.of(WITH_RAW)).isEqualTo(Mark.KEEP_RAW); // świadomy wybór zastępuje „Usuń”
        assertThat(marks.of(JPG_ONLY)).isEqualTo(Mark.NONE);

        SetMarks.toggleIgnoreSelected(marks, List.of(WITH_RAW, JPG_ONLY)).orElseThrow().execute();
        assertThat(marks.of(WITH_RAW)).isEqualTo(Mark.IGNORE);
        assertThat(marks.of(JPG_ONLY)).isEqualTo(Mark.IGNORE);

        SetMarks.toggleIgnoreSelected(marks, List.of(WITH_RAW, JPG_ONLY)).orElseThrow().execute();
        assertThat(marks.of(WITH_RAW)).isEqualTo(Mark.NONE);
        assertThat(marks.of(JPG_ONLY)).isEqualTo(Mark.NONE);
    }

    @Test
    void bulkActionIsUndoneAsOne() {
        SetMarks.toggleKeepRaw(marks, OTHER_RAW).orElseThrow().execute();
        var bulk = SetMarks.toggleKeepRawAll(marks, List.of(WITH_RAW, OTHER_RAW)).orElseThrow();
        bulk.execute();
        assertThat(marks.of(WITH_RAW)).isEqualTo(Mark.KEEP_RAW);

        bulk.undo();

        assertThat(marks.of(WITH_RAW)).isEqualTo(Mark.NONE);
        assertThat(marks.of(OTHER_RAW)).isEqualTo(Mark.KEEP_RAW);
    }

    private static PhotoFile file(String name) {
        return PhotoFile.of(Path.of("/karta/DCIM/100EOSR5", name), 1, Instant.EPOCH).orElseThrow();
    }
}
