package pl.bearl.photo.ui.report;

import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.SimpleObjectProperty;
import pl.bearl.photo.app.UserText;
import pl.bearl.photo.app.execution.RunReport;
import pl.bearl.photo.app.execution.RunReport.Ending;
import pl.bearl.photo.app.port.BackgroundTasks;
import pl.bearl.photo.app.port.CardEject;
import pl.bearl.photo.app.port.FolderOpener;
import pl.bearl.photo.app.resume.SavedRun;
import pl.bearl.photo.ui.Formats;
import pl.bearl.photo.ui.LocalizedText;
import pl.bearl.photo.ui.Messages;
import pl.bearl.photo.ui.resume.PlanSaver;

/**
 * Stan i akcje ekranu E8 (raport, kroki 14 i 15). Gdy archiwizacja przebiegła
 * w całości, karta jest od razu odłączana; po przerwaniu albo błędzie zostaje
 * podłączona (można ją odłączyć przyciskiem).
 */
public final class ReportViewModel {

    private final RunReport report;
    private final Path card;
    private final CardEject eject;
    private final FolderOpener opener;
    private final BackgroundTasks tasks;
    private final Runnable onNewImport;
    private final Runnable onQuit;
    private final Optional<SavedRun> resumable;
    private final PlanSaver saver;

    private final ObjectProperty<EjectState> ejectState = new SimpleObjectProperty<>(EjectState.CONNECTED);
    private final LocalizedText cardInfo = new LocalizedText();
    private final LocalizedText note = new LocalizedText();

    public ReportViewModel(RunReport report, Path card, CardEject eject, FolderOpener opener, BackgroundTasks tasks,
                           Runnable onNewImport, Runnable onQuit, SavedRun state, PlanSaver saver) {
        this.report = Objects.requireNonNull(report);
        this.card = Objects.requireNonNull(card);
        this.eject = Objects.requireNonNull(eject);
        this.opener = Objects.requireNonNull(opener);
        this.tasks = Objects.requireNonNull(tasks);
        this.onNewImport = Objects.requireNonNull(onNewImport);
        this.onQuit = Objects.requireNonNull(onQuit);
        this.resumable = report.ending().finished() ? Optional.empty() : Optional.of(state);
        this.saver = Objects.requireNonNull(saver);
        cardInfo.setLocalized(() -> Messages.get("report.card.CONNECTED"));
    }

    /** Krok 15, „Odłącz kartę”: karta jest odłączana tylko na żądanie, także po pełnej archiwizacji. */
    public void ejectCard() {
        if (ejectState.get() == EjectState.EJECTING || ejectState.get() == EjectState.EJECTED) {
            return;
        }
        setEjectState(EjectState.EJECTING);
        tasks.run(() -> {
            eject.eject(card);
            return null;
        }, done -> setEjectState(EjectState.EJECTED), error -> {
            ejectState.set(EjectState.FAILED);
            cardInfo.setLocalized(() -> Messages.get("report.card.FAILED", Messages.text(UserText.from(error))));
        });
    }

    private void setEjectState(EjectState state) {
        ejectState.set(state);
        cardInfo.setLocalized(() -> Messages.get("report.card." + state.name()));
    }

    /** „Otwórz folder archiwum”. */
    public void openArchive() {
        note.set("");
        tasks.run(() -> {
            opener.open(report.targetRoot());
            return null;
        }, done -> { }, error -> note.setLocalized(() -> Messages.get("report.openFailed", Messages.text(UserText.from(error)))));
    }

    /** Czy plan nie został wykonany w całości, więc można go zapisać do wznowienia. */
    public boolean resumable() {
        return resumable.isPresent();
    }

    /** Folder, od którego zaczyna okno zapisu planu. */
    public Path planFolder() {
        return saver.initialFolder(card);
    }

    public String planFileName() {
        return resumable.map(run -> PlanSaver.fileName(run, LocalDateTime.now())).orElse("");
    }

    /** „Zapisz plan do wznowienia…”: zapis w tle, wynik w stopce. */
    public void savePlan(Path file) {
        resumable.ifPresent(run -> saver.save(run, file,
                saved -> note.setLocalized(() -> Messages.get("execution.status.planSaved", saved.toString())),
                error -> note.setLocalized(() -> Messages.get("execution.status.planSaveFailed", Messages.text(UserText.from(error))))));
    }

    /** „Nowe zgrywanie”: powrót do ekranu startowego. */
    public void newImport() {
        if (ejectState.get() != EjectState.EJECTING) {
            onNewImport.run();
        }
    }

    /** „Zamknij”: koniec pracy aplikacji. */
    public void quit() {
        if (ejectState.get() != EjectState.EJECTING) {
            onQuit.run();
        }
    }

    public Level level() {
        return switch (report.ending()) {
            case COMPLETE, CARD_KEPT -> report.problems().isEmpty() ? Level.OK : Level.WARNING;
            case COPY_CANCELLED, DELETE_CANCELLED -> Level.WARNING;
            case COPY_FAILED, DELETE_FAILED -> Level.ERROR;
        };
    }

    public String title() {
        return Messages.get("report.title." + report.ending().name());
    }

    public String subtitle() {
        return Messages.get("report.subtitle." + report.ending().name());
    }

    /** Cztery kafelki: wartość i opis pod nią. */
    public List<Stat> stats() {
        long skipped = report.skippedPhotos().size() + report.duplicatePhotos();
        long errors = report.problems().size();
        return List.of(
                new Stat(Messages.get("report.stat.archived"), Formats.number(report.archivedPhotos()),
                        Messages.get("report.stat.archivedSub", Formats.number(report.asRaw()),
                                Formats.number(report.asJpg()), Formats.thumbnails(report.thumbnails())), ""),
                new Stat(Messages.get("report.stat.deleted"), Formats.number(report.deletedFiles()),
                        deletedSub(), ""),
                new Stat(Messages.get("report.stat.skipped"), Formats.number(skipped),
                        Messages.get("report.stat.skippedSub", Formats.number(report.skippedPhotos().size()),
                                Formats.number(report.duplicatePhotos())), skipped > 0 ? "warning" : ""),
                new Stat(Messages.get("report.stat.errors"), Formats.number(errors),
                        errors > 0 ? Messages.get("report.stat.errorsSub")
                                : report.ending() == Ending.COPY_CANCELLED ? Messages.get("report.stat.noErrorsCancelled")
                                : Messages.get("report.stat.noErrors"),
                        errors > 0 ? "danger" : "ok"));
    }

    private String deletedSub() {
        return switch (report.ending()) {
            case COMPLETE, DELETE_CANCELLED, DELETE_FAILED -> Messages.get("report.stat.deletedSub");
            case CARD_KEPT -> Messages.get("report.stat.deletedKept");
            case COPY_CANCELLED, COPY_FAILED -> Messages.get("report.stat.deletedHeld");
        };
    }

    /** Wiersze sekcji „Szczegóły”: etykieta i wartość. */
    public List<String[]> details() {
        var rows = new ArrayList<String[]>();
        rows.add(new String[] {Messages.get("report.detail.source"), report.source()});
        rows.add(new String[] {Messages.get("report.detail.target"), Messages.get("report.detail.targetValue", report.target())});
        rows.add(new String[] {Messages.get("report.detail.copied"), Messages.get("report.detail.copiedValue",
                Formats.files(report.copiedFiles()), Formats.size(report.copiedBytes()))});
        if (!report.skippedPhotos().isEmpty()) {
            rows.add(new String[] {Messages.get("report.detail.leftOnCard"), Messages.get("report.detail.leftOnCardValue",
                    String.join(", ", report.skippedPhotos()))});
        }
        rows.add(new String[] {Messages.get("report.detail.time"), Formats.elapsed(report.elapsed())});
        return rows;
    }

    /** Błędy: „plik: opis” albo sam opis przy błędzie ogólnym. */
    public List<String> problems() {
        return report.problems().stream()
                .map(problem -> problem.file().isEmpty() ? Messages.text(problem.error())
                        : Messages.get("execution.failure", problem.file(), Messages.text(problem.error())))
                .toList();
    }

    public RunReport report() {
        return report;
    }

    public ReadOnlyObjectProperty<EjectState> ejectStateProperty() {
        return ejectState;
    }

    public ReadOnlyStringProperty cardInfoProperty() {
        return cardInfo;
    }

    public ReadOnlyStringProperty noteProperty() {
        return note;
    }

    /** Odłączenie karty. */
    public enum EjectState { CONNECTED, EJECTING, EJECTED, FAILED }

    /** Wydźwięk raportu: kolor ramki u góry. */
    public enum Level { OK, WARNING, ERROR }

    /** Kafelek z liczbą. {@code style}: dodatkowa klasa wartości (np. „danger”), może być pusta. */
    public record Stat(String title, String value, String caption, String style) {
    }
}
