package pl.bearl.photo.ui.target;

import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.TextStyle;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import pl.bearl.photo.app.UserText;
import pl.bearl.photo.app.archive.ConflictFinder;
import pl.bearl.photo.app.archive.TargetCheck;
import pl.bearl.photo.app.archive.TargetKind;
import pl.bearl.photo.app.port.ArchiveStore;
import pl.bearl.photo.app.port.BackgroundTasks;
import pl.bearl.photo.app.port.Settings;
import pl.bearl.photo.domain.CardFolder;
import pl.bearl.photo.domain.archive.ArchiveLayout;
import pl.bearl.photo.domain.plan.Plan;
import pl.bearl.photo.ui.Formats;
import pl.bearl.photo.ui.LocalizedText;
import pl.bearl.photo.ui.Messages;

/**
 * Stan i akcje ekranu E5 (folder docelowy, krok 11): rodzaj lokalizacji, ścieżka,
 * opcjonalny nowy folder i sprawdzenie folderu (podfoldery, miejsce). Każda zmiana
 * uruchamia sprawdzenie w tle; wynik starszego sprawdzenia jest pomijany.
 */
public final class TargetViewModel {

    private static final Locale POLISH = Locale.forLanguageTag("pl-PL");

    private final Plan plan;
    private final CardFolder folder;
    private final ArchiveStore store;
    private final BackgroundTasks tasks;
    private final Settings settings;
    private final Runnable onBack;
    private final Consumer<TargetSelection> onChecked;
    private final long needed;

    private final ObjectProperty<TargetKind> kind = new SimpleObjectProperty<>();
    private final StringProperty path = new SimpleStringProperty("");
    private final BooleanProperty createFolder = new SimpleBooleanProperty(false);
    private final StringProperty folderName = new SimpleStringProperty("");
    private final ObjectProperty<TargetCheck.Result> result = new SimpleObjectProperty<>();
    private final StringProperty target = new SimpleStringProperty("");
    private final LocalizedText status = new LocalizedText();
    private final ObjectProperty<StatusLevel> statusLevel = new SimpleObjectProperty<>(StatusLevel.INFO);
    private final BooleanProperty checking = new SimpleBooleanProperty(false);
    private final BooleanProperty networkUnreachable = new SimpleBooleanProperty(false);
    private final BooleanProperty canContinue = new SimpleBooleanProperty(false);
    private long generation;
    private boolean checkRunning;

    public TargetViewModel(Plan plan, CardFolder folder, ArchiveStore store, BackgroundTasks tasks, Settings settings,
                           LocalDate today, Runnable onBack, Consumer<TargetSelection> onChecked) {
        this.plan = Objects.requireNonNull(plan);
        this.folder = Objects.requireNonNull(folder);
        this.store = Objects.requireNonNull(store);
        this.tasks = Objects.requireNonNull(tasks);
        this.settings = Objects.requireNonNull(settings);
        this.onBack = Objects.requireNonNull(onBack);
        this.onChecked = Objects.requireNonNull(onChecked);
        this.needed = plan.summary().archiveSize();
        folderName.set(defaultFolderName(today));
        kind.set(settings.targetKind());
        path.set(settings.targetPath(kind.get()));
        kind.addListener((obs, oldKind, newKind) -> {
            settings.setTargetKind(newKind);
            path.set(settings.targetPath(newKind));
            recheck();
        });
        path.addListener((obs, oldPath, newPath) -> recheck());
        createFolder.addListener((obs, oldValue, newValue) -> recheck());
        folderName.addListener((obs, oldName, newName) -> recheck());
    }

    /** Bieżące wartości formularza, do odtworzenia po powrocie na ekran. */
    public TargetDraft draft() {
        return new TargetDraft(kind.get(), path.get(), createFolder.get(), folderName.get());
    }

    /** Odtwarza wartości formularza z poprzedniej wizyty na ekranie (bez zmiany zapamiętanych ustawień ścieżek). */
    public void restore(TargetDraft draft) {
        kind.set(draft.kind());
        path.set(draft.path());
        createFolder.set(draft.createFolder());
        folderName.set(draft.folderName());
    }

    /** Nazwa nowego folderu podpowiadana na start: bieżący miesiąc i rok, np. „Grudzień2026”. */
    static String defaultFolderName(LocalDate today) {
        String month = today.getMonth().getDisplayName(TextStyle.FULL_STANDALONE, POLISH);
        return month.substring(0, 1).toUpperCase(POLISH) + month.substring(1) + today.getYear();
    }

    /** Sprawdza folder od nowa (np. po powrocie z E6, bo zawartość folderu mogła się zmienić). */
    public void recheck() {
        long current = ++generation;
        String base = path.get();
        Optional<String> newFolder = createFolder.get() ? Optional.of(folderName.get()) : Optional.empty();
        target.set(displayTarget(base, newFolder));
        canContinue.set(false);
        checkRunning = true;
        tasks.run(() -> TargetCheck.check(store, base, newFolder, needed),
                checked -> {
                    if (current == generation) {
                        checkRunning = false;
                        show(checked);
                    }
                },
                error -> {
                    if (current == generation) {
                        checkRunning = false;
                        result.set(null);
                        networkUnreachable.set(kind.get() == TargetKind.NETWORK);
                        setStatus(StatusLevel.ERROR, () -> Messages.get("target.status.failed", Messages.text(UserText.from(error))));
                    }
                });
    }

    /**
     * Gdy ścieżka sieciowa była niedostępna, sprawdza ją od nowa, bo użytkownik mógł w tym
     * czasie zalogować się do udziału w menedżerze plików. Widok wywołuje to po powrocie do
     * okna i co kilka sekund, bo menedżer plików montuje udział z opóźnieniem po zalogowaniu.
     * Nie zaczyna nowego sprawdzenia, dopóki poprzednie trwa (np. serwer nie odpowiada).
     */
    public void recheckNetwork() {
        if (networkUnreachable.get() && !checkRunning && !checking.get()) {
            recheck();
        }
    }

    /** „Sprawdź konflikty i kontynuuj”: szuka w folderze plików o nazwach z planu. */
    public void continueToConflicts() {
        TargetCheck.Result checked = result.get();
        if (!canContinue.get() || checked == null) {
            return;
        }
        settings.setTargetPath(kind.get(), path.get().strip());
        String display = target.get();
        Path targetPath = checked.target();
        checking.set(true);
        canContinue.set(false);
        tasks.run(() -> new ConflictFinder(store).find(plan, targetPath),
                report -> {
                    checking.set(false);
                    canContinue.set(true);
                    onChecked.accept(new TargetSelection(display, report));
                },
                error -> {
                    checking.set(false);
                    canContinue.set(true);
                    setStatus(StatusLevel.ERROR, () -> Messages.get("target.status.failed", Messages.text(UserText.from(error))));
                });
    }

    /**
     * Folder, od którego zaczyna okno „Przeglądaj…”: wpisana ścieżka (także adres
     * smb:// zamontowanego udziału) albo jej najbliższy istniejący folder nadrzędny.
     */
    public Optional<Path> browseStart() {
        String text = path.get() == null ? "" : path.get().strip();
        if (text.isEmpty()) {
            return Optional.empty();
        }
        try {
            Path current = store.resolve(text);
            while (current != null && !store.inspect(current).directory()) {
                current = current.getParent();
            }
            return Optional.ofNullable(current);
        } catch (ArchiveStore.InvalidTargetException e) {
            return Optional.empty();
        }
    }

    /** Folder wybrany w oknie „Przeglądaj…”; udział GVFS wraca do postaci smb://. */
    public void choose(Path folder) {
        path.set(store.display(folder));
    }

    public void back() {
        onBack.run();
    }

    private void show(TargetCheck.Result checked) {
        result.set(checked);
        canContinue.set(checked.usable());
        networkUnreachable.set(checked.problem() == TargetCheck.Problem.NOT_MOUNTED);
        switch (checked.problem()) {
            case NONE -> {
                if (checked.free().isPresent()) {
                    setStatus(StatusLevel.OK, () -> Messages.get("target.status.ok"));
                } else {
                    setStatus(StatusLevel.WARNING, () -> Messages.get("target.status.unknownSpace"));
                }
            }
            case EMPTY -> setStatus(StatusLevel.INFO, () -> Messages.get("target.status.EMPTY"));
            case NO_SPACE -> setStatus(StatusLevel.ERROR, () -> Messages.get("target.status.NO_SPACE",
                    Formats.size(checked.needed() - checked.free().orElse(0))));
            case NOT_DIRECTORY -> setStatus(StatusLevel.ERROR,
                    () -> Messages.get("target.status.NOT_DIRECTORY", String.valueOf(checked.target())));
            default -> setStatus(StatusLevel.ERROR, () -> Messages.get("target.status." + checked.problem().name()));
        }
    }

    private void setStatus(StatusLevel level, Supplier<String> text) {
        statusLevel.set(level);
        status.setLocalized(text);
    }

    /** Folder docelowy tak, jak go zapisał użytkownik: ścieżka i ewentualnie nowy folder. */
    static String displayTarget(String base, Optional<String> newFolder) {
        String trimmed = base == null ? "" : base.strip();
        if (newFolder.isEmpty() || newFolder.get().isBlank()) {
            return trimmed;
        }
        return trimmed.replaceAll("/+$", "") + "/" + newFolder.get().strip();
    }

    /** Wiersze „Sprawdzenie folderu”: podfolder i jego stan. */
    public List<String[]> subfolderRows() {
        TargetCheck.Result checked = result.get();
        if (checked == null || checked.subfolders().isEmpty()) {
            return ArchiveLayout.SUBFOLDERS.stream()
                    .map(name -> new String[] {name, "—"}).toList();
        }
        return checked.subfolders().stream().map(sub -> new String[] {sub.name(),
                Messages.get(sub.exists() ? "target.sub.exists" : "target.sub.created")}).toList();
    }

    /** Wolne miejsce jako tekst: „412,0 GB”, „nieznane” albo „—”, gdy ścieżka jest zła. */
    public String freeText() {
        TargetCheck.Result checked = result.get();
        if (checked == null || checked.target() == null || checked.problem() == TargetCheck.Problem.BASE_MISSING) {
            return "—";
        }
        return checked.free().isPresent() ? Formats.size(checked.free().getAsLong()) : Messages.get("target.free.unknown");
    }

    public String neededText() {
        return Formats.size(needed);
    }

    public CardFolder folder() {
        return folder;
    }

    public ObjectProperty<TargetKind> kindProperty() {
        return kind;
    }

    public StringProperty pathProperty() {
        return path;
    }

    public BooleanProperty createFolderProperty() {
        return createFolder;
    }

    public StringProperty folderNameProperty() {
        return folderName;
    }

    public ReadOnlyObjectProperty<TargetCheck.Result> resultProperty() {
        return result;
    }

    /** Folder docelowy do pokazania w ramce pod formularzem. */
    public ReadOnlyStringProperty targetProperty() {
        return target;
    }

    /** Udział sieciowy nie jest zamontowany (np. użytkownik nie zalogował się jeszcze do serwera) albo nie odpowiada. */
    public ReadOnlyBooleanProperty networkUnreachableProperty() {
        return networkUnreachable;
    }

    public ReadOnlyStringProperty statusProperty() {
        return status;
    }

    public ReadOnlyObjectProperty<StatusLevel> statusLevelProperty() {
        return statusLevel;
    }

    /** Trwa szukanie konfliktów (przycisk pokazuje „Sprawdzam…”). */
    public ReadOnlyBooleanProperty checkingProperty() {
        return checking;
    }

    public ReadOnlyBooleanProperty canContinueProperty() {
        return canContinue;
    }

    /** Kolor komunikatu pod sprawdzeniem folderu. */
    public enum StatusLevel { INFO, OK, WARNING, ERROR }
}
