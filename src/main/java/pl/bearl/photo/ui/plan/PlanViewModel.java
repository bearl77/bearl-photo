package pl.bearl.photo.ui.plan;

import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.value.ChangeListener;
import javafx.beans.value.WeakChangeListener;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import pl.bearl.photo.app.UserText;
import pl.bearl.photo.app.resume.SavedRun;
import pl.bearl.photo.domain.CardFolder;
import pl.bearl.photo.domain.FileFormat;
import pl.bearl.photo.domain.plan.Plan;
import pl.bearl.photo.domain.plan.PlanGroup.Section;
import pl.bearl.photo.domain.plan.PlanGroup;
import pl.bearl.photo.domain.plan.PlanItem;
import pl.bearl.photo.ui.Formats;
import pl.bearl.photo.ui.Language;
import pl.bearl.photo.ui.LocalizedText;
import pl.bearl.photo.ui.Messages;
import pl.bearl.photo.ui.resume.PlanSaver;

/**
 * Stan i akcje ekranu E4 (plan, kroki 6–10): podsumowanie, dwie zakładki
 * (kopiowanie i usunięcia) z grupami pozycji oraz wyłączanie pozycji z planu.
 */
public final class PlanViewModel {

    private final Plan plan;
    private final CardFolder folder;
    private final Runnable onBack;
    private final Consumer<Boolean> onAccept;
    private final PlanSaver saver;
    private final LocalizedText saveNote = new LocalizedText();

    private final ObjectProperty<Section> section = new SimpleObjectProperty<>(Section.COPY);
    private final ObservableList<PlanRow> rows = FXCollections.observableArrayList();
    /** Widok tylko do odczytu trzymany w polu: słuchacze dodani do niego żyją tak długo jak model. */
    private final ObservableList<PlanRow> rowsView = FXCollections.unmodifiableObservableList(rows);
    private final ObjectProperty<Plan.Summary> summary = new SimpleObjectProperty<>();
    private final LocalizedText copyTab = new LocalizedText();
    private final LocalizedText deleteTab = new LocalizedText();
    private final LocalizedText excludedInfo = new LocalizedText();
    private final BooleanProperty canAccept = new SimpleBooleanProperty();
    private final BooleanProperty keepCard = new SimpleBooleanProperty(false);
    /** Nagłówki grup w wierszach są tekstami interfejsu: po zmianie języka wiersze powstają od nowa. */
    private final ChangeListener<Language> languageRefresh = (obs, oldLanguage, newLanguage) -> rows.setAll(buildRows());

    public PlanViewModel(Plan plan, CardFolder folder, Runnable onBack, Consumer<Boolean> onAccept, PlanSaver saver) {
        this.saver = Objects.requireNonNull(saver);
        this.plan = Objects.requireNonNull(plan);
        this.folder = Objects.requireNonNull(folder);
        this.onBack = Objects.requireNonNull(onBack);
        this.onAccept = Objects.requireNonNull(onAccept);
        section.addListener((obs, oldSection, newSection) -> rows.setAll(buildRows()));
        keepCard.addListener((obs, oldValue, newValue) -> saveNote.set(""));
        Messages.languageProperty().addListener(new WeakChangeListener<>(languageRefresh));
        refresh();
    }

    /** Wyłącza pozycję z planu albo przywraca ją do planu. */
    public void toggle(PlanItem item) {
        plan.setIncluded(item, !plan.isIncluded(item));
        saveNote.set("");
        refresh();
    }

    /** „Wróć do selekcji”: oznaczenia, historia i poprawki planu zostają. */
    public void back() {
        onBack.run();
    }

    /**
     * „Akceptuję plan”: przejście do wyboru folderu docelowego (E5). Przekazuje dalej
     * stan przełącznika „Niczego nie usuwaj z karty”.
     */
    public void accept() {
        if (canAccept.get()) {
            onAccept.accept(keepCard.get());
        }
    }

    /**
     * Przełącznik „Niczego nie usuwaj z karty”: zdjęcia trafią do archiwum, ale
     * żaden plik nie zostanie usunięty z karty, także oznaczony do usunięcia.
     */
    public BooleanProperty keepCardProperty() {
        return keepCard;
    }

    public Plan plan() {
        return plan;
    }

    public CardFolder folder() {
        return folder;
    }

    /** Odświeża liczniki i wiersze; zmienione wiersze podmienia pojedynczo, żeby lista nie skakała. */
    private void refresh() {
        List<PlanRow> fresh = buildRows();
        if (fresh.size() == rows.size()) {
            for (int i = 0; i < fresh.size(); i++) {
                if (!fresh.get(i).equals(rows.get(i))) {
                    rows.set(i, fresh.get(i));
                }
            }
        } else {
            rows.setAll(fresh);
        }
        summary.set(plan.summary());
        canAccept.set(!plan.includedItems().isEmpty());
        copyTab.setLocalized(() -> Messages.get("plan.tab.copy", Formats.number(count(Section.COPY))));
        deleteTab.setLocalized(() -> Messages.get("plan.tab.delete", Formats.number(count(Section.DELETE))));
        int excluded = plan.excluded().size();
        excludedInfo.setLocalized(() -> excluded == 0 ? Messages.get("plan.unchanged")
                : Messages.get("plan.excluded", Formats.number(excluded)));
    }

    private int count(Section part) {
        int count = 0;
        for (PlanGroup group : PlanGroup.values()) {
            if (group.section() == part) {
                count += plan.total(group).count();
            }
        }
        return count;
    }

    private List<PlanRow> buildRows() {
        var result = new ArrayList<PlanRow>();
        for (PlanGroup group : PlanGroup.values()) {
            if (group.section() != section.get()) {
                continue;
            }
            Plan.GroupTotal total = plan.total(group);
            result.add(new PlanRow.Header(Messages.get("plan.group." + group.name()),
                    Formats.files(total.count()) + " · " + Formats.size(total.size())));
            for (PlanItem item : plan.items(group)) {
                result.add(new PlanRow.Entry(item, detail(item), plan.isIncluded(item)));
            }
        }
        return result;
    }

    /** Co stanie się z plikiem, np. „kopiuj do RAW” albo „zachowany JPG, RAW niepotrzebny”. */
    static String detail(PlanItem item) {
        return switch (item) {
            case PlanItem.CopyFile copy -> Messages.get("plan.detail.copy." + copy.folder().name());
            case PlanItem.WriteThumbnail thumbnail -> Messages.get("plan.detail.thumbnail");
            case PlanItem.DeleteFromCard delete -> switch (delete.reason()) {
                case MARKED -> Messages.get("plan.detail.marked");
                case UNKEPT_VERSION -> Messages.get(delete.file().format() == FileFormat.JPG
                        ? "plan.detail.unkeptJpg" : "plan.detail.unkeptRaw");
                case ARCHIVED -> Messages.get("plan.detail.archived");
            };
        };
    }

    public ObjectProperty<Section> sectionProperty() {
        return section;
    }

    public ObservableList<PlanRow> rows() {
        return rowsView;
    }

    public ReadOnlyObjectProperty<Plan.Summary> summaryProperty() {
        return summary;
    }

    /** Np. „Kopiowanie do archiwum (36)”. */
    public ReadOnlyStringProperty copyTabProperty() {
        return copyTab;
    }

    /** Np. „Usunięcia z karty (52)”. */
    public ReadOnlyStringProperty deleteTabProperty() {
        return deleteTab;
    }

    /** Plan da się zaakceptować, gdy zostało w nim cokolwiek do zrobienia. */
    public ReadOnlyBooleanProperty canAcceptProperty() {
        return canAccept;
    }

    /**
     * Plan do zapisu przed wyborem folderu docelowego: nic nie jest jeszcze wykonane,
     * a folder docelowy wskazuje się po wczytaniu planu (E9).
     */
    public SavedRun snapshot() {
        return new SavedRun(folder.path(), "", keepCard.get(), plan.includedItems(), Set.of(), Set.of(), Instant.now(),
                plan.ignored());
    }

    /** Folder, od którego zaczyna okno zapisu planu. */
    public Path planFolder() {
        return saver.initialFolder(folder.path());
    }

    public String planFileName() {
        return PlanSaver.fileName(snapshot(), LocalDateTime.now());
    }

    /** „Zapisz plan…”: zapis w tle, wynik w stopce. */
    public void savePlan(Path file) {
        saver.save(snapshot(), file,
                saved -> saveNote.setLocalized(() -> Messages.get("execution.status.planSaved", saved.toString())),
                error -> saveNote.setLocalized(() -> Messages.get("execution.status.planSaveFailed", Messages.text(UserText.from(error)))));
    }

    /** Wynik zapisu planu do pliku albo pusty tekst. */
    public ReadOnlyStringProperty saveNoteProperty() {
        return saveNote;
    }

    /** „Plan bez zmian.” albo „Wyłączone z planu pozycje: 2”. */
    public ReadOnlyStringProperty excludedInfoProperty() {
        return excludedInfo;
    }
}
