package pl.bearl.photo.ui.resume;

import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;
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
import pl.bearl.photo.app.archive.TargetReport;
import pl.bearl.photo.app.port.ArchiveStore;
import pl.bearl.photo.app.port.BackgroundTasks;
import pl.bearl.photo.app.port.CardFiles;
import pl.bearl.photo.app.resume.ResumeCheck;
import pl.bearl.photo.app.resume.SavedRun;
import pl.bearl.photo.domain.Photo;
import pl.bearl.photo.domain.plan.Plan;
import pl.bearl.photo.ui.Formats;
import pl.bearl.photo.ui.LocalizedText;
import pl.bearl.photo.ui.Messages;

/**
 * Stan i akcje ekranu E9 (wczytany plan): postęp planu, parametry uruchomienia do
 * poprawienia (folder na karcie, folder docelowy) i sprawdzenie przed kontynuacją.
 * Każda zmiana ścieżki uruchamia sprawdzenie w tle; wynik starszego jest pomijany.
 */
public final class ResumeViewModel {

    private static final DateTimeFormatter SAVED = DateTimeFormatter.ofPattern("dd.MM.yyyy, HH:mm");

    private final Path planFile;
    private final SavedRun run;
    private final CardFiles card;
    private final ArchiveStore store;
    private final BackgroundTasks tasks;
    private final ZoneId zone;
    private final Runnable onBack;
    private final Consumer<Path> onOtherFile;
    private final Consumer<Resume> onContinue;

    private final StringProperty folder = new SimpleStringProperty();
    private final StringProperty target = new SimpleStringProperty();
    private final ObjectProperty<Availability> folderState = new SimpleObjectProperty<>(Availability.CHECKING);
    private final ObjectProperty<Availability> targetState = new SimpleObjectProperty<>(Availability.CHECKING);
    private final LocalizedText problem = new LocalizedText();
    private final LocalizedText warning = new LocalizedText();
    private final BooleanProperty canContinue = new SimpleBooleanProperty(false);
    private final BooleanProperty working = new SimpleBooleanProperty(false);
    private Checked checked;
    private long generation;

    public ResumeViewModel(Path planFile, SavedRun run, CardFiles card, ArchiveStore store, BackgroundTasks tasks,
                           ZoneId zone, Runnable onBack, Consumer<Path> onOtherFile, Consumer<Resume> onContinue) {
        this.planFile = Objects.requireNonNull(planFile);
        this.run = Objects.requireNonNull(run);
        this.card = Objects.requireNonNull(card);
        this.store = Objects.requireNonNull(store);
        this.tasks = Objects.requireNonNull(tasks);
        this.zone = Objects.requireNonNull(zone);
        this.onBack = Objects.requireNonNull(onBack);
        this.onOtherFile = Objects.requireNonNull(onOtherFile);
        this.onContinue = Objects.requireNonNull(onContinue);
        folder.set(run.folder().toString());
        target.set(run.target());
        folder.addListener((obs, oldValue, newValue) -> recheck());
        target.addListener((obs, oldValue, newValue) -> recheck());
    }

    /** Sprawdza parametry od nowa (np. po podłączeniu karty albo zamontowaniu udziału). */
    public void recheck() {
        long current = ++generation;
        String folderText = folder.get().strip();
        String targetText = target.get().strip();
        folderState.set(Availability.CHECKING);
        targetState.set(Availability.CHECKING);
        canContinue.set(false);
        problem.set("");
        warning.set("");
        tasks.run(() -> check(folderText, targetText), result -> {
            if (current == generation) {
                show(result);
            }
        }, error -> {
            if (current == generation) {
                problem.setLocalized(() -> Messages.get("resume.checkFailed", Messages.text(UserText.from(error))));
            }
        });
    }

    private Checked check(String folderText, String targetText) throws Exception {
        Optional<Path> folderPath = parse(folderText).filter(Files::isDirectory);
        Optional<Path> targetPath;
        try {
            targetPath = targetText.isEmpty() ? Optional.empty()
                    : Optional.of(store.resolve(targetText)).filter(path -> store.inspect(path).directory());
        } catch (ArchiveStore.InvalidTargetException e) {
            targetPath = Optional.empty();
        }
        if (folderPath.isEmpty()) {
            return new Checked(Optional.empty(), targetPath, run.withTarget(targetText), Optional.empty());
        }
        SavedRun moved = run.withFolder(folderPath.get()).withTarget(targetText);
        return new Checked(folderPath, targetPath, moved, Optional.of(ResumeCheck.check(moved, card)));
    }

    private static Optional<Path> parse(String text) {
        try {
            return text.isEmpty() ? Optional.empty() : Optional.of(Path.of(text));
        } catch (InvalidPathException e) {
            return Optional.empty();
        }
    }

    private void show(Checked result) {
        checked = result;
        folderState.set(result.folder().isPresent() ? Availability.AVAILABLE : Availability.MISSING);
        targetState.set(result.target().isPresent() ? Availability.AVAILABLE
                : target.get().isBlank() ? Availability.EMPTY : Availability.MISSING);
        if (result.folder().isEmpty()) {
            problem.setLocalized(() -> Messages.get("resume.problem.folder"));
        } else if (result.files().map(files -> !files.ok()).orElse(false)) {
            problem.setLocalized(() -> Messages.get("resume.problem.files", names(result.files().get().blocking())));
        } else if (result.target().isEmpty()) {
            problem.setLocalized(() -> Messages.get(target.get().isBlank() ? "resume.problem.noTarget" : "resume.problem.target"));
        }
        result.files().filter(files -> !files.warnings().isEmpty())
                .ifPresent(files -> warning.setLocalized(() -> Messages.get("resume.warning.files", names(files.warnings()))));
        canContinue.set(problem.get().isEmpty() && !run.remaining().isEmpty());
        if (run.remaining().isEmpty()) {
            problem.setLocalized(() -> Messages.get("resume.problem.nothingLeft"));
        }
    }

    /** Do 8 nazw, potem „i N innych”. */
    private static String names(List<String> files) {
        int shown = Math.min(files.size(), 8);
        String text = String.join(", ", files.subList(0, shown));
        return files.size() > shown ? Messages.get("resume.andMore", text, Formats.number(files.size() - shown)) : text;
    }

    /** „Kontynuuj plan”: sprawdza konflikty nazw dla niewykonanych pozycji, potem E6. */
    public void continueRun() {
        if (!canContinue.get() || checked == null) {
            return;
        }
        Checked current = checked;
        Path targetPath = current.target().orElseThrow();
        working.set(true);
        canContinue.set(false);
        tasks.run(() -> new ConflictFinder(store).find(Plan.of(current.run().remaining()), targetPath), report -> {
            working.set(false);
            canContinue.set(true);
            onContinue.accept(new Resume(current.run(), report));
        }, error -> {
            working.set(false);
            canContinue.set(true);
            problem.setLocalized(() -> Messages.get("resume.checkFailed", Messages.text(UserText.from(error))));
        });
    }

    public void back() {
        onBack.run();
    }

    /** „Wybierz inny plik…”. */
    public void otherFile(Path file) {
        onOtherFile.accept(file);
    }

    /** Folder, od którego zaczyna okno „Przeglądaj…” dla folderu na karcie: wpisany albo najbliższy istniejący. */
    public Optional<Path> folderBrowseStart() {
        Optional<Path> current = parse(folder.get().strip());
        while (current.isPresent() && !Files.isDirectory(current.get())) {
            current = Optional.ofNullable(current.get().getParent());
        }
        return current;
    }

    /** Folder, od którego zaczyna okno „Przeglądaj…” dla folderu docelowego (także udział smb://). */
    public Optional<Path> targetBrowseStart() {
        try {
            Path current = store.resolve(target.get().strip());
            while (current != null && !store.inspect(current).directory()) {
                current = current.getParent();
            }
            return Optional.ofNullable(current);
        } catch (ArchiveStore.InvalidTargetException e) {
            return Optional.empty();
        }
    }

    public void chooseFolder(Path chosen) {
        folder.set(chosen.toString());
    }

    public void chooseTarget(Path chosen) {
        target.set(store.display(chosen));
    }

    public String planFileText() {
        return planFile.toString();
    }

    /** „22 z 73 pozycji wykonane”. */
    public String progressText() {
        int done = run.copyProgress().done() + run.deleteProgress().done();
        int total = run.copyProgress().total() + run.deleteProgress().total();
        return Messages.get("resume.progress", Formats.number(done), Formats.number(total));
    }

    public double progressFraction() {
        int total = run.copyProgress().total() + run.deleteProgress().total();
        return total == 0 ? 1 : (double) (run.copyProgress().done() + run.deleteProgress().done()) / total;
    }

    /** Kopiowanie, usuwanie i data przerwania, np. „Kopiowanie: 22 z 34”. */
    public List<String> progressDetails() {
        var copy = run.copyProgress();
        var delete = run.deleteProgress();
        String deleteText = run.keepCard() ? Messages.get("resume.deleteDisabled")
                : Messages.get(delete.done() == 0 ? "resume.deleteWaiting" : "resume.delete",
                        Formats.number(delete.done()), Formats.number(delete.total()));
        return List.of(Messages.get("resume.copy", Formats.number(copy.done()), Formats.number(copy.total())),
                deleteText, Messages.get("resume.saved", SAVED.format(run.saved().atZone(zone))));
    }

    /** Zdjęcia pominięte przy pierwszym uruchomieniu (konflikty), albo pusty tekst. */
    public String skippedText() {
        if (run.skipped().isEmpty()) {
            return "";
        }
        return Messages.get("resume.skipped", String.join(", ",
                run.skipped().stream().map(Photo::name).sorted().toList()));
    }

    public StringProperty folderProperty() {
        return folder;
    }

    public StringProperty targetProperty() {
        return target;
    }

    public ReadOnlyObjectProperty<Availability> folderStateProperty() {
        return folderState;
    }

    public ReadOnlyObjectProperty<Availability> targetStateProperty() {
        return targetState;
    }

    public ReadOnlyStringProperty problemProperty() {
        return problem;
    }

    public ReadOnlyStringProperty warningProperty() {
        return warning;
    }

    public ReadOnlyBooleanProperty canContinueProperty() {
        return canContinue;
    }

    public ReadOnlyBooleanProperty workingProperty() {
        return working;
    }

    /** Stan ścieżki parametru. */
    public enum Availability { CHECKING, AVAILABLE, MISSING, EMPTY }

    /** Plan po zmianie parametrów i wynik sprawdzenia konfliktów dla niewykonanych pozycji. */
    public record Resume(SavedRun run, TargetReport report) {
    }

    private record Checked(Optional<Path> folder, Optional<Path> target, SavedRun run,
                           Optional<ResumeCheck.Result> files) {
    }
}
