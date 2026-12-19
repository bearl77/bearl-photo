package pl.bearl.photo.ui.execution;

import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import javafx.beans.binding.BooleanBinding;
import javafx.beans.binding.Bindings;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyDoubleProperty;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import pl.bearl.photo.app.UserText;
import pl.bearl.photo.app.execution.CopyProgress;
import pl.bearl.photo.app.execution.CopyResult;
import pl.bearl.photo.app.execution.CopyRun;
import pl.bearl.photo.app.execution.DeleteOutcome;
import pl.bearl.photo.app.execution.DeleteResult;
import pl.bearl.photo.app.execution.DeleteRun;
import pl.bearl.photo.app.execution.ItemOutcome;
import pl.bearl.photo.app.execution.RunReport;
import pl.bearl.photo.app.port.BackgroundTasks;
import pl.bearl.photo.app.resume.SavedRun;
import pl.bearl.photo.domain.CardFolder;
import pl.bearl.photo.domain.plan.PlanItem;
import pl.bearl.photo.ui.Formats;
import pl.bearl.photo.ui.LocalizedText;
import pl.bearl.photo.ui.Messages;
import pl.bearl.photo.ui.resume.PlanSaver;

/**
 * Stan i akcje ekranu E7 (wykonanie planu, kroki 12 i 13): najpierw kopiowanie
 * i weryfikacja, potem (po potwierdzeniu kompletu i odpowiedzi na pytanie)
 * usuwanie plików z karty. Przy „Niczego nie usuwaj z karty” drugi etap jest wyłączony.
 */
public final class ExecutionViewModel {

    private static final long NANOS_PER_SECOND = 1_000_000_000L;
    /** Szacowanie czasu dopiero po chwili kopiowania, żeby nie skakało. */
    private static final long ESTIMATE_AFTER_NANOS = 2 * NANOS_PER_SECOND;

    private final CopyRun copyRun;
    private final Function<CopyResult, DeleteRun> deleteRuns;
    private final String target;
    private final CardFolder folder;
    private final List<String> skippedNames;
    private final long filesToDelete;
    private final boolean keepCard;
    private final BackgroundTasks tasks;
    private final LongSupplier nanoTime;
    private final Runnable onClose;
    private final RunReport.Context reportContext;
    private final BiConsumer<RunReport, SavedRun> onReport;
    private final PlanSaver saver;
    private final Function<Set<PlanItem>, SavedRun> snapshot;
    private Path pendingSave;

    private final AtomicBoolean cancel = new AtomicBoolean();
    private final AtomicReference<CopyProgress> latest = new AtomicReference<>();
    private final AtomicBoolean updateScheduled = new AtomicBoolean();
    private volatile Consumer<CopyProgress> progressView = progress -> { };
    private CopyResult copyResult;
    private DeleteResult deleteResult;
    private UserText error;
    private long startNanos;
    private long endNanos;

    private final ObjectProperty<State> state = new SimpleObjectProperty<>(State.RUNNING);
    private final ObjectProperty<DeletePhase> deletePhase = new SimpleObjectProperty<>();
    private final DoubleProperty copyFraction = new SimpleDoubleProperty();
    private final DoubleProperty deleteFraction = new SimpleDoubleProperty();
    private final LocalizedText copyBadge = new LocalizedText();
    private final LocalizedText copyLeft = new LocalizedText();
    private final LocalizedText copyRight = new LocalizedText();
    private final LocalizedText deleteBadge = new LocalizedText();
    private final LocalizedText deleteLeft = new LocalizedText();
    private final LocalizedText deleteRight = new LocalizedText();
    private final LocalizedText status = new LocalizedText();
    private final BooleanProperty stopDialog = new SimpleBooleanProperty();
    private final BooleanProperty stopping = new SimpleBooleanProperty();
    private final ObservableList<Failure> failures = FXCollections.observableArrayList();
    /** Widok tylko do odczytu trzymany w polu: słuchacze dodani do niego żyją tak długo jak model. */
    private final ObservableList<Failure> failuresView = FXCollections.unmodifiableObservableList(failures);
    private final BooleanBinding busy;

    public ExecutionViewModel(CopyRun copyRun, Function<CopyResult, DeleteRun> deleteRuns, String target,
                              CardFolder folder, List<String> skippedNames, long filesToDelete, boolean keepCard,
                              BackgroundTasks tasks, LongSupplier nanoTime, Runnable onClose,
                              RunReport.Context reportContext, BiConsumer<RunReport, SavedRun> onReport,
                              PlanSaver saver, Function<Set<PlanItem>, SavedRun> snapshot) {
        this.copyRun = Objects.requireNonNull(copyRun);
        this.deleteRuns = Objects.requireNonNull(deleteRuns);
        this.target = Objects.requireNonNull(target);
        this.folder = Objects.requireNonNull(folder);
        this.skippedNames = List.copyOf(skippedNames);
        this.filesToDelete = filesToDelete;
        this.keepCard = keepCard;
        this.tasks = Objects.requireNonNull(tasks);
        this.nanoTime = Objects.requireNonNull(nanoTime);
        this.onClose = Objects.requireNonNull(onClose);
        this.reportContext = Objects.requireNonNull(reportContext);
        this.onReport = Objects.requireNonNull(onReport);
        this.saver = Objects.requireNonNull(saver);
        this.snapshot = Objects.requireNonNull(snapshot);
        busy = Bindings.createBooleanBinding(
                () -> state.get() == State.RUNNING || deletePhase.get() == DeletePhase.RUNNING
                        || deletePhase.get() == DeletePhase.ASKING,
                state, deletePhase);
        setDeletePhase(keepCard ? DeletePhase.DISABLED : DeletePhase.WAITING);
        deleteRight.setLocalized(() -> keepCard ? "" : Messages.get("execution.delete.count", Formats.files(filesToDelete)));
        status.setLocalized(() -> Messages.get("execution.status.running"));
    }

    /** Rozpoczyna kopiowanie w tle. */
    public void start() {
        startNanos = nanoTime.getAsLong();
        progressView = this::showCopyProgress;
        tasks.run(() -> copyRun.run(this::post, cancel::get), this::copyFinished, error -> {
            this.error = UserText.from(error);
            endNanos = nanoTime.getAsLong();
            state.set(State.FAILED);
            copyBadge.setLocalized(() -> Messages.get("execution.copy.error"));
            copyLeft.setLocalized(() -> Messages.get("execution.copy.errorInfo", Messages.text(UserText.from(error))));
            status.setLocalized(() -> Messages.get("execution.status.failed"));
            holdDeletion();
            savePending();
        });
    }

    /** Postęp z wątku pracy: do okna trafia najnowszy, bez kolejki zaległych. */
    private void post(CopyProgress progress) {
        latest.set(progress);
        if (!updateScheduled.getAndSet(true)) {
            tasks.onUiThread(() -> {
                updateScheduled.set(false);
                progressView.accept(latest.get());
            });
        }
    }

    private void showCopyProgress(CopyProgress progress) {
        if (state.get() != State.RUNNING) {
            return;
        }
        copyFraction.set(progress.fraction());
        copyBadge.setLocalized(() -> Messages.get("execution.copy.running", Math.round(progress.fraction() * 100)));
        copyLeft.setLocalized(() -> progress.current().isEmpty()
                ? Messages.get("execution.copy.files", Formats.number(progress.doneFiles()), Formats.filesOf(progress.totalFiles()))
                : Messages.get("execution.copy.filesNow", Formats.number(progress.doneFiles()),
                        Formats.filesOf(progress.totalFiles()), progress.current()));
        long elapsed = nanoTime.getAsLong() - startNanos;
        long remainingSeconds = -1;
        if (elapsed > ESTIMATE_AFTER_NANOS && progress.doneBytes() > 0 && progress.doneBytes() < progress.totalBytes()) {
            long remainingNanos = (long) (elapsed * ((double) (progress.totalBytes() - progress.doneBytes())
                    / progress.doneBytes()));
            remainingSeconds = remainingNanos / NANOS_PER_SECOND;
        }
        long secondsLeft = remainingSeconds;
        copyRight.setLocalized(() -> bytesText(progress, secondsLeft));
    }

    /** „1,2 GB z 4,0 GB · zostało ok. 3 min”; bez szacunku, gdy {@code secondsLeft} jest ujemne. */
    private static String bytesText(CopyProgress progress, long secondsLeft) {
        String bytes = Messages.get("execution.copy.bytes", Formats.size(progress.doneBytes()),
                Formats.size(progress.totalBytes()));
        return secondsLeft < 0 ? bytes : bytes + " · " + Messages.get("execution.copy.remaining", remaining(secondsLeft));
    }

    /** „ Duplikaty pominięte: 2. Wykonane przed przerwaniem…: 5.” albo pusty tekst. */
    private static String duplicatesInfo(long duplicates, long doneBefore) {
        String info = duplicates == 0 ? "" : " " + Messages.get("execution.copy.duplicates", Formats.number(duplicates));
        return doneBefore == 0 ? info
                : info + " " + Messages.get("execution.copy.doneBefore", Formats.number(doneBefore));
    }

    /** „ok. 3 min” albo „mniej niż minuta”. */
    static String remaining(long seconds) {
        if (seconds < 60) {
            return Messages.get("execution.remaining.lessThanMinute");
        }
        return Messages.get("execution.remaining.minutes", Formats.number((seconds + 30) / 60));
    }

    private void copyFinished(CopyResult result) {
        copyResult = result;
        endNanos = nanoTime.getAsLong();
        stopDialog.set(false);
        stopping.set(false);
        result.failures().forEach(failure -> failures.add(new Failure(failure.target().toString(), failure.error())));
        long written = result.count(ItemOutcome.Status.COPIED);
        long duplicates = result.count(ItemOutcome.Status.DUPLICATE);
        long doneBefore = result.count(ItemOutcome.Status.DONE_BEFORE);
        long total = result.outcomes().size() - duplicates - doneBefore;
        long bytes = result.outcomes().stream().filter(o -> o.status() == ItemOutcome.Status.COPIED)
                .mapToLong(o -> o.item().size()).sum();
        copyRight.setLocalized(() -> Formats.size(bytes));
        if (result.complete()) {
            state.set(State.DONE);
            copyFraction.set(1);
            copyBadge.setLocalized(() -> Messages.get("execution.copy.done"));
            copyLeft.setLocalized(() -> Messages.get("execution.copy.doneInfo", Formats.number(written), Formats.filesOf(total))
                    + duplicatesInfo(duplicates, doneBefore));
            if (keepCard) {
                status.setLocalized(() -> Messages.get("execution.status.doneKeepCard"));
            } else if (filesToDelete == 0) {
                setDeletePhase(DeletePhase.DONE);
                deleteLeft.setLocalized(() -> Messages.get("execution.delete.nothing"));
                status.setLocalized(() -> Messages.get("execution.status.done"));
            } else {
                // Komplet potwierdzony: przed kasowaniem z karty jeszcze jedno, wyraźne pytanie.
                setDeletePhase(DeletePhase.ASKING);
                status.setLocalized(() -> Messages.get("execution.status.copied"));
            }
        } else if (result.cancelled()) {
            state.set(State.CANCELLED);
            copyBadge.setLocalized(() -> Messages.get("execution.copy.cancelled"));
            copyLeft.setLocalized(() -> Messages.get("execution.copy.cancelledInfo", Formats.number(written), Formats.filesOf(total)));
            status.setLocalized(() -> Messages.get("execution.status.cancelled"));
            holdDeletion();
        } else {
            state.set(State.FAILED);
            copyBadge.setLocalized(() -> Messages.get("execution.copy.errors", Formats.number(failures.size())));
            copyLeft.setLocalized(() -> Messages.get("execution.copy.errorsInfo", Formats.number(written), Formats.filesOf(total)));
            status.setLocalized(() -> Messages.get("execution.status.failed"));
            holdDeletion();
        }
        savePending();
    }

    private void holdDeletion() {
        if (!keepCard) {
            setDeletePhase(DeletePhase.HELD);
        }
    }

    /** Okno przed kasowaniem: „Usuń pliki z karty”. Rozpoczyna usuwanie w tle. */
    public void confirmDelete() {
        if (deletePhase.get() != DeletePhase.ASKING) {
            return;
        }
        DeleteRun run = deleteRuns.apply(copyResult);
        setDeletePhase(DeletePhase.RUNNING);
        status.setLocalized(() -> Messages.get("execution.status.deleting"));
        cancel.set(false);
        progressView = this::showDeleteProgress;
        tasks.run(() -> run.run(this::post, cancel::get), this::deleteFinished, error -> {
            this.error = UserText.from(error);
            endNanos = nanoTime.getAsLong();
            setDeletePhase(DeletePhase.FAILED);
            deleteLeft.setLocalized(() -> Messages.get("execution.delete.errorInfo", Messages.text(UserText.from(error))));
            status.setLocalized(() -> Messages.get("execution.status.deleteFailed"));
            savePending();
        });
    }

    private void showDeleteProgress(CopyProgress progress) {
        if (deletePhase.get() != DeletePhase.RUNNING) {
            return;
        }
        double fraction = progress.totalFiles() == 0 ? 1 : (double) progress.doneFiles() / progress.totalFiles();
        deleteFraction.set(fraction);
        deleteBadge.setLocalized(() -> Messages.get("execution.copy.running", Math.round(fraction * 100)));
        deleteLeft.setLocalized(() -> progress.current().isEmpty()
                ? Messages.get("execution.copy.files", Formats.number(progress.doneFiles()), Formats.filesOf(progress.totalFiles()))
                : Messages.get("execution.copy.filesNow", Formats.number(progress.doneFiles()),
                        Formats.filesOf(progress.totalFiles()), progress.current()));
    }

    private void deleteFinished(DeleteResult result) {
        deleteResult = result;
        endNanos = nanoTime.getAsLong();
        stopDialog.set(false);
        stopping.set(false);
        result.failures().forEach(failure -> failures.add(
                new Failure(failure.item().file().path().toString(), failure.error())));
        long deleted = result.count(DeleteOutcome.Status.DELETED);
        int outcomes = result.outcomes().size();
        Supplier<String> counts = () -> Messages.get("execution.copy.files", Formats.number(deleted), Formats.filesOf(outcomes));
        if (result.complete()) {
            setDeletePhase(DeletePhase.DONE);
            deleteFraction.set(1);
            deleteLeft.setLocalized(() -> Messages.get("execution.delete.doneInfo", counts.get()));
            status.setLocalized(() -> Messages.get("execution.status.done"));
        } else if (result.cancelled()) {
            setDeletePhase(DeletePhase.CANCELLED);
            deleteLeft.setLocalized(() -> Messages.get("execution.delete.cancelledInfo", counts.get()));
            status.setLocalized(() -> Messages.get("execution.status.deleteCancelled"));
        } else {
            setDeletePhase(DeletePhase.FAILED);
            deleteLeft.setLocalized(() -> Messages.get("execution.delete.failedInfo", counts.get(),
                    Formats.number(result.failures().size())));
            status.setLocalized(() -> Messages.get("execution.status.deleteFailed"));
        }
        savePending();
    }

    /** Okno przed kasowaniem: „Przerwij, nie usuwaj”. Zdjęcia są już w archiwum, karta zostaje nietknięta. */
    public void abortDelete() {
        if (deletePhase.get() != DeletePhase.ASKING) {
            return;
        }
        setDeletePhase(DeletePhase.ABORTED);
        status.setLocalized(() -> Messages.get("execution.status.doneKeepCard"));
    }

    private void setDeletePhase(DeletePhase phase) {
        deletePhase.set(phase);
        deleteBadge.setLocalized(() -> Messages.get("execution.delete.badge." + phase.name()));
        deleteLeft.setLocalized(() -> Messages.get("execution.delete.info." + phase.name()));
    }

    /** Tekst okna przed kasowaniem, z liczbą plików. */
    public String deleteDialogText() {
        return Messages.get("execution.deleteDialog.text", Formats.number(filesToDelete));
    }

    /** „Przerwij…”: pyta o potwierdzenie (w trakcie kopiowania albo usuwania). */
    public void requestStop() {
        boolean running = state.get() == State.RUNNING || deletePhase.get() == DeletePhase.RUNNING;
        if (running && !stopping.get()) {
            stopDialog.set(true);
        }
    }

    public void cancelStop() {
        stopDialog.set(false);
    }

    /**
     * „Przerwij i zapisz plan…”: przerywa jak {@link #confirmStop()}, a gdy praca się
     * zatrzyma, zapisuje plan z oznaczonymi wykonanymi pozycjami do podanego pliku.
     */
    public void confirmStopAndSave(Path file) {
        pendingSave = Objects.requireNonNull(file);
        boolean running = state.get() == State.RUNNING || deletePhase.get() == DeletePhase.RUNNING;
        if (running) {
            confirmStop();
        } else {
            // Praca skończyła się, zanim wybrano plik: zapis od razu.
            stopDialog.set(false);
            savePending();
        }
    }

    private void savePending() {
        if (pendingSave == null) {
            return;
        }
        Path file = pendingSave;
        pendingSave = null;
        saver.save(snapshot(), file,
                saved -> status.setLocalized(() -> Messages.get("execution.status.planSaved", saved.toString())),
                error -> status.setLocalized(() -> Messages.get("execution.status.planSaveFailed", Messages.text(UserText.from(error)))));
    }

    /** Pozycje wykonane do tej pory: wcześniej (przy wznowieniu) i w tym uruchomieniu. */
    Set<PlanItem> doneItems() {
        var done = new HashSet<>(reportContext.doneBefore());
        if (copyResult != null) {
            copyResult.outcomes().stream().filter(ItemOutcome::ok).map(ItemOutcome::item).forEach(done::add);
        }
        if (deleteResult != null) {
            deleteResult.outcomes().stream().filter(outcome -> outcome.status() == DeleteOutcome.Status.DELETED)
                    .map(DeleteOutcome::item).forEach(done::add);
        }
        return done;
    }

    /** Stan planu do zapisu w pliku. */
    public SavedRun snapshot() {
        return snapshot.apply(doneItems());
    }

    /** Folder, od którego zaczyna okno zapisu planu. */
    public Path planFolder() {
        return saver.initialFolder(folder.path());
    }

    /** Podpowiadana nazwa pliku planu. */
    public String planFileName() {
        return PlanSaver.fileName(snapshot(), LocalDateTime.now());
    }

    /** Przerywa po bieżącym pliku; skopiowane pliki zostają w archiwum, usunięte nie wracają. */
    public void confirmStop() {
        stopDialog.set(false);
        stopping.set(true);
        cancel.set(true);
        status.setLocalized(() -> Messages.get("execution.status.stopping"));
    }

    /** Po zakończeniu: powrót do wyboru karty. */
    public void close() {
        if (!busy.get()) {
            onClose.run();
        }
    }

    /** „Pokaż raport”: po zakończeniu przechodzi do raportu (E8), ze stanem planu do ewentualnego zapisu. */
    public void showReport() {
        if (!busy.get()) {
            onReport.accept(report(), snapshot());
        }
    }

    /** Raport z bieżącego stanu wykonania. */
    RunReport report() {
        return RunReport.of(reportContext, ending(), Optional.ofNullable(copyResult), Optional.ofNullable(deleteResult),
                Optional.ofNullable(error), Duration.ofNanos(Math.max(0, endNanos - startNanos)));
    }

    private RunReport.Ending ending() {
        return switch (state.get()) {
            case RUNNING, FAILED -> RunReport.Ending.COPY_FAILED;
            case CANCELLED -> RunReport.Ending.COPY_CANCELLED;
            case DONE -> switch (deletePhase.get()) {
                case DONE -> RunReport.Ending.COMPLETE;
                case CANCELLED -> RunReport.Ending.DELETE_CANCELLED;
                case FAILED -> RunReport.Ending.DELETE_FAILED;
                case WAITING, ASKING, RUNNING, ABORTED, HELD, DISABLED -> RunReport.Ending.CARD_KEPT;
            };
        };
    }

    /** Czy wybrano „Niczego nie usuwaj z karty”. */
    public boolean keepCard() {
        return keepCard;
    }

    public String target() {
        return target;
    }

    public CardFolder folder() {
        return folder;
    }

    /** „Pominięte w kroku 11 …”, albo pusty tekst, gdy nic nie pominięto. */
    public String skippedInfo() {
        return skippedNames.isEmpty() ? ""
                : Messages.get("execution.skipped", String.join(", ", skippedNames));
    }

    /** Okno pytania o kasowanie jest otwarte. */
    public BooleanBinding deleteDialogProperty() {
        return deletePhase.isEqualTo(DeletePhase.ASKING);
    }

    /** Trwa kopiowanie, usuwanie albo pytanie o kasowanie: nie można opuścić ekranu. */
    public BooleanBinding busyProperty() {
        return busy;
    }

    public ReadOnlyObjectProperty<State> stateProperty() {
        return state;
    }

    public ReadOnlyObjectProperty<DeletePhase> deletePhaseProperty() {
        return deletePhase;
    }

    public ReadOnlyDoubleProperty copyFractionProperty() {
        return copyFraction;
    }

    public ReadOnlyDoubleProperty deleteFractionProperty() {
        return deleteFraction;
    }

    public ReadOnlyStringProperty copyBadgeProperty() {
        return copyBadge;
    }

    public ReadOnlyStringProperty copyLeftProperty() {
        return copyLeft;
    }

    public ReadOnlyStringProperty copyRightProperty() {
        return copyRight;
    }

    public ReadOnlyStringProperty deleteBadgeProperty() {
        return deleteBadge;
    }

    public ReadOnlyStringProperty deleteLeftProperty() {
        return deleteLeft;
    }

    public ReadOnlyStringProperty deleteRightProperty() {
        return deleteRight;
    }

    public ReadOnlyStringProperty statusProperty() {
        return status;
    }

    public ReadOnlyBooleanProperty stopDialogProperty() {
        return stopDialog;
    }

    public ReadOnlyBooleanProperty stoppingProperty() {
        return stopping;
    }

    public ObservableList<Failure> failures() {
        return failuresView;
    }

    /** Etap kopiowania. */
    public enum State { RUNNING, DONE, FAILED, CANCELLED }

    /** Etap usuwania z karty. */
    public enum DeletePhase {
        /** Czeka na potwierdzenie kompletu plików w archiwum. */
        WAITING,
        /** Komplet potwierdzony, okno pyta o kasowanie. */
        ASKING,
        RUNNING,
        DONE,
        FAILED,
        CANCELLED,
        /** Użytkownik wybrał „Przerwij, nie usuwaj”. */
        ABORTED,
        /** Kopiowanie nie potwierdziło kompletu: nic nie zostanie usunięte. */
        HELD,
        /** „Niczego nie usuwaj z karty”. */
        DISABLED
    }

    /** Plik, przy którym coś się nie udało, i opis problemu. */
    public record Failure(String file, UserText error) {
    }
}
