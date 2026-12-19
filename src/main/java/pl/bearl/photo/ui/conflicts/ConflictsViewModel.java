package pl.bearl.photo.ui.conflicts;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableSet;
import pl.bearl.photo.app.archive.Conflict;
import pl.bearl.photo.app.port.BackgroundTasks;
import pl.bearl.photo.app.port.PreviewImage;
import pl.bearl.photo.app.port.PreviewReader;
import pl.bearl.photo.domain.CardFolder;
import pl.bearl.photo.domain.FileFormat;
import pl.bearl.photo.domain.Photo;
import pl.bearl.photo.domain.plan.Plan;
import pl.bearl.photo.domain.plan.PlanItem;
import pl.bearl.photo.ui.Formats;
import pl.bearl.photo.ui.LocalizedText;
import pl.bearl.photo.ui.Messages;
import pl.bearl.photo.ui.target.TargetSelection;

/**
 * Stan i akcje ekranu E6 (konflikty nazw, krok 11). Każdy konflikt trzeba
 * rozwiązać pominięciem zdjęcia; pominięte zdjęcie zostaje na karcie w obu
 * wersjach. Druga droga to powrót do E5 i wybór innego folderu.
 */
public final class ConflictsViewModel {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd.MM.yyyy");

    private final TargetSelection selection;
    private final Plan plan;
    private final boolean keepCard;
    private final CardFolder folder;
    private final PreviewReader previews;
    private final BackgroundTasks tasks;
    private final ZoneId zone;
    private final Runnable onBack;
    private final Consumer<Set<Photo>> onStart;

    private final ObservableSet<Photo> skipped = FXCollections.observableSet(new LinkedHashSet<>());
    private final LocalizedText summary = new LocalizedText();
    private final SimpleBooleanProperty resolved = new SimpleBooleanProperty();
    private final SimpleObjectProperty<Deletions> deletions = new SimpleObjectProperty<>(Deletions.NONE);
    private final SimpleBooleanProperty confirmed = new SimpleBooleanProperty();
    private final SimpleBooleanProperty canStart = new SimpleBooleanProperty();

    public ConflictsViewModel(Plan plan, boolean keepCard, TargetSelection selection, CardFolder folder, PreviewReader previews,
                              BackgroundTasks tasks, ZoneId zone, Runnable onBack, Consumer<Set<Photo>> onStart) {
        this.plan = Objects.requireNonNull(plan);
        this.keepCard = keepCard;
        this.selection = Objects.requireNonNull(selection);
        this.folder = Objects.requireNonNull(folder);
        this.previews = Objects.requireNonNull(previews);
        this.tasks = Objects.requireNonNull(tasks);
        this.zone = Objects.requireNonNull(zone);
        this.onBack = Objects.requireNonNull(onBack);
        this.onStart = Objects.requireNonNull(onStart);
        confirmed.addListener((obs, oldValue, newValue) -> updateCanStart());
        refresh();
    }

    public List<Conflict> conflicts() {
        return selection.report().conflicts();
    }

    public boolean hasConflicts() {
        return !conflicts().isEmpty();
    }

    /** „Pomiń zdjęcie” albo „Pominięte (cofnij)”. */
    public void toggle(Conflict conflict) {
        if (!skipped.remove(conflict.photo())) {
            skipped.add(conflict.photo());
        }
        refresh();
    }

    public void skipAll() {
        conflicts().forEach(conflict -> skipped.add(conflict.photo()));
        refresh();
    }

    public boolean isSkipped(Conflict conflict) {
        return skipped.contains(conflict.photo());
    }

    /** Zdjęcia pominięte przez użytkownika: nie są kopiowane ani usuwane z karty. */
    public Set<Photo> skippedPhotos() {
        return Set.copyOf(skipped);
    }

    public ObservableSet<Photo> skippedProperty() {
        return FXCollections.unmodifiableObservableSet(skipped);
    }

    /** „Rozpocznij wykonanie planu”: tylko po rozwiązaniu konfliktów i potwierdzeniu usunięć. */
    public void start() {
        if (canStart.get()) {
            onStart.accept(skippedPhotos());
        }
    }

    /** „← Wskaż inny folder docelowy”. */
    public void back() {
        onBack.run();
    }

    /** Miniaturka pliku, który już jest w archiwum; odczyt w tle. */
    public void storedThumbnail(Conflict conflict, Consumer<Optional<PreviewImage>> callback) {
        tasks.run(() -> previews.thumbnail(conflict.stored().path()),
                image -> callback.accept(Optional.of(image)),
                error -> callback.accept(Optional.empty()));
    }

    /** Opis konfliktu: daty i rozmiary obu plików. */
    public String detail(Conflict conflict) {
        if (conflict.isThumbnail()) {
            return Messages.get("conflicts.detail.thumbnail", date(conflict.stored().lastModified()));
        }
        return Messages.get("conflicts.detail.file",
                date(conflict.cardFile().lastModified()), Formats.size(conflict.cardFile().size()),
                date(conflict.stored().lastModified()), Formats.size(conflict.stored().size()));
    }

    private String date(Instant instant) {
        return DATE.format(instant.atZone(zone));
    }

    private void refresh() {
        long done = conflicts().stream().filter(this::isSkipped).count();
        resolved.set(done == conflicts().size());
        Deletions counted = countDeletions();
        if (!counted.equals(deletions.get())) {
            deletions.set(counted);
            confirmed.set(false); // potwierdzenie dotyczy konkretnych liczb: po ich zmianie trzeba je powtórzyć
        }
        updateCanStart();
        summary.setLocalized(() -> hasConflicts()
                ? Messages.get("conflicts.summary", Formats.number(conflicts().size()), Formats.number(done))
                : Messages.get("conflicts.none"));
    }

    /**
     * Pliki, które znikną z karty bez kopii w archiwum: oznaczone do usunięcia (X)
     * i RAW zdjęć bez zaznaczenia „Zachowaj RAW”. Pominięte zdjęcia zostają na karcie.
     */
    private Deletions countDeletions() {
        if (keepCard) {
            return Deletions.NONE; // „Niczego nie usuwaj z karty”: nie ma czego potwierdzać
        }
        int markedFiles = 0;
        Set<Photo> markedPhotos = new HashSet<>();
        int unkeptRaw = 0;
        for (PlanItem item : plan.includedItems()) {
            if (item instanceof PlanItem.DeleteFromCard delete && !skipped.contains(delete.photo())) {
                if (delete.reason() == PlanItem.DeleteReason.MARKED) {
                    markedFiles++;
                    markedPhotos.add(delete.photo());
                } else if (delete.reason() == PlanItem.DeleteReason.UNKEPT_VERSION
                        && delete.file().format() == FileFormat.RAW) {
                    unkeptRaw++;
                }
            }
        }
        return new Deletions(markedFiles, markedPhotos.size(), unkeptRaw);
    }

    private void updateCanStart() {
        canStart.set(resolved.get() && (!deletions.get().any() || confirmed.get()));
    }

    /** Tekst o duplikatach, np. „… Znaleziono: 3.” */
    public String duplicatesText() {
        return Messages.get("conflicts.duplicates", Formats.number(selection.report().duplicatePhotos()));
    }

    /** Czy wybrano „Niczego nie usuwaj z karty”. */
    public boolean keepCard() {
        return keepCard;
    }

    public String target() {
        return selection.display();
    }

    public CardFolder folder() {
        return folder;
    }

    public ReadOnlyStringProperty summaryProperty() {
        return summary;
    }

    /** Liczby plików usuwanych z karty bez kopii w archiwum, do ramki z ostrzeżeniem. */
    public ReadOnlyObjectProperty<Deletions> deletionsProperty() {
        return deletions;
    }

    /** Checkbox „Potwierdzam usunięcie…”; wymagany, gdy ramka z ostrzeżeniem jest widoczna. */
    public BooleanProperty confirmedProperty() {
        return confirmed;
    }

    /** Konflikty rozwiązane i usunięcia potwierdzone: można rozpocząć wykonanie planu. */
    public ReadOnlyBooleanProperty canStartProperty() {
        return canStart;
    }

    /**
     * @param markedFiles  pliki zdjęć oznaczonych do usunięcia (X), JPG i RAW
     * @param markedPhotos zdjęcia oznaczone do usunięcia
     * @param unkeptRaw    pliki RAW usuwane, bo nie zaznaczono „Zachowaj RAW”
     */
    public record Deletions(int markedFiles, int markedPhotos, int unkeptRaw) {

        static final Deletions NONE = new Deletions(0, 0, 0);

        public boolean any() {
            return markedFiles > 0 || unkeptRaw > 0;
        }
    }

    /** Wszystkie konflikty rozwiązane (albo nie było żadnego): można wykonać plan. */
    public ReadOnlyBooleanProperty resolvedProperty() {
        return resolved;
    }
}
