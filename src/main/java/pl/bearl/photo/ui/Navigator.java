package pl.bearl.photo.ui;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import javafx.scene.Parent;
import javafx.scene.Scene;
import pl.bearl.photo.app.execution.CopyRun;
import pl.bearl.photo.app.execution.DeleteRun;
import pl.bearl.photo.app.execution.RunReport;
import pl.bearl.photo.app.port.ArchiveStore;
import pl.bearl.photo.app.port.BackgroundTasks;
import pl.bearl.photo.app.port.CardEject;
import pl.bearl.photo.app.port.CardFiles;
import pl.bearl.photo.app.port.CardScanner;
import pl.bearl.photo.app.port.FolderOpener;
import pl.bearl.photo.app.port.PlanStore;
import pl.bearl.photo.app.port.PreviewImage;
import pl.bearl.photo.app.port.PreviewReader;
import pl.bearl.photo.app.port.Settings;
import pl.bearl.photo.app.port.ThumbnailMaker;
import pl.bearl.photo.app.resume.PlanRestore;
import pl.bearl.photo.app.resume.SavedRun;
import pl.bearl.photo.domain.CardFolder;
import pl.bearl.photo.domain.Photo;
import pl.bearl.photo.domain.PhotoFile;
import pl.bearl.photo.domain.plan.Plan;
import pl.bearl.photo.domain.plan.PlanItem;
import pl.bearl.photo.ui.cardselection.CardSelectionView;
import pl.bearl.photo.ui.cardselection.CardSelectionViewModel;
import pl.bearl.photo.ui.conflicts.ConflictsView;
import pl.bearl.photo.ui.conflicts.ConflictsViewModel;
import pl.bearl.photo.ui.execution.ExecutionView;
import pl.bearl.photo.ui.execution.ExecutionViewModel;
import pl.bearl.photo.ui.photoselection.PhotoSelectionView;
import pl.bearl.photo.ui.photoselection.PhotoSelectionViewModel;
import pl.bearl.photo.ui.plan.PhotoImages;
import pl.bearl.photo.ui.plan.PlanView;
import pl.bearl.photo.ui.plan.PlanViewModel;
import pl.bearl.photo.ui.report.ReportView;
import pl.bearl.photo.ui.report.ReportViewModel;
import pl.bearl.photo.ui.resume.PlanSaver;
import pl.bearl.photo.ui.resume.ResumeView;
import pl.bearl.photo.ui.resume.ResumeViewModel;
import pl.bearl.photo.ui.start.StartView;
import pl.bearl.photo.ui.start.StartViewModel;
import pl.bearl.photo.ui.target.TargetDraft;
import pl.bearl.photo.ui.target.TargetSelection;
import pl.bearl.photo.ui.target.TargetView;
import pl.bearl.photo.ui.target.TargetViewModel;

/**
 * Przełącza ekrany w jednym oknie i zna dozwolone przejścia między nimi.
 * Na razie: E2 (wybór karty i folderu) ⇄ E3 (selekcja zdjęć) ⇄ E4 (plan)
 * ⇄ E5 (folder docelowy) ⇄ E6 (konflikty nazw) → E7 (wykonanie planu: kopiowanie i usuwanie z karty).
 */
public final class Navigator {

    private final Scene scene;
    private final CardScanner scanner;
    private final PreviewReader previews;
    private final BackgroundTasks tasks;
    private final Settings settings;
    private final ArchiveStore archive;
    private final ThumbnailMaker thumbnails;
    private final CardFiles card;
    private final CardEject eject;
    private final FolderOpener opener;
    private final Runnable onQuit;
    private final PlanStore planStore;
    private ResumeViewModel resume;
    private Screen resumeScreen;
    /** Ekran pokazany teraz; po zmianie języka budowany od nowa. */
    private Screen current;

    /** Bieżący ekran E3; zostaje w pamięci na czas wizyty w planie. */
    private PhotoSelectionViewModel photoSelection;
    private Screen photoSelectionScreen;
    private Set<PlanItem> planExclusions = Set.of();
    /** Stan przełącznika „Niczego nie usuwaj z karty” z ostatniej wizyty na E4 albo z wczytanego planu. */
    private boolean keepCardChoice;
    /** Ekrany E4 i E5 zostają w pamięci, żeby powrót z kolejnego ekranu zachował ich stan. */
    private Screen planScreen;
    private TargetViewModel target;
    private Screen targetScreen;

    public Navigator(Scene scene, CardScanner scanner, PreviewReader previews, BackgroundTasks tasks, Settings settings,
                     ArchiveStore archive, ThumbnailMaker thumbnails, CardFiles card, CardEject eject,
                     FolderOpener opener, Runnable onQuit, PlanStore planStore) {
        this.scene = scene;
        this.scanner = scanner;
        this.previews = previews;
        this.tasks = tasks;
        this.settings = settings;
        this.archive = archive;
        this.thumbnails = thumbnails;
        this.card = card;
        this.eject = eject;
        this.opener = opener;
        this.onQuit = onQuit;
        this.planStore = planStore;
        Messages.languageProperty().addListener((obs, oldLanguage, newLanguage) -> languageChanged(newLanguage));
    }

    /**
     * Zmiana języka: wybór trafia do ustawień, a bieżący ekran jest budowany od nowa.
     * Stan ekranów (oznaczenia, plan, postęp) jest w modelach widoków, więc nic nie ginie.
     * Ekrany trzymane w pamięci (E3, E4, E5, E9) przebudują się przy następnym pokazaniu.
     */
    private void languageChanged(Language language) {
        settings.setLanguage(language.code());
        if (current != null) {
            scene.setRoot(current.get());
        }
    }

    /** Ekran E1: nowe zgrywanie albo wczytanie zapisanego planu. */
    public void showStart() {
        closePhotoSelection();
        var model = startModel();
        show(new Screen(() -> new StartView(model).build()));
    }

    private StartViewModel startModel() {
        return new StartViewModel(planStore, settings, tasks, this::showCardSelection, this::planLoaded);
    }

    /**
     * „Wybierz inny plik…” na E9 albo plan znaleziony w folderze karty na E2:
     * wczytanie przez E1, który pokaże ewentualny błąd.
     */
    private void loadOtherPlan(Path file) {
        var model = startModel();
        show(new Screen(() -> new StartView(model).build()));
        model.load(file);
    }

    /**
     * Po wczytaniu planu: jeśli jego wykonanie się nie zaczęło, a folder karty jest dostępny,
     * wraca do selekcji (E3) z oznaczeniami, poprawkami planu i przełącznikiem „Niczego nie usuwaj”
     * odtworzonymi z pliku. W przeciwnym razie ekran wznowienia (E9).
     */
    private void planLoaded(Path file, SavedRun run) {
        if (run.done().isEmpty() && Files.isDirectory(run.folder())) {
            List<Photo> photos = run.photos();
            var folder = new CardFolder(run.folder(), photos.size(),
                    photos.stream().mapToLong(Photo::totalSize).sum(), Optional.empty());
            showPhotoSelection(folder, run);
        } else {
            showResume(file, run);
        }
    }

    /** Ekran E9: wczytany plan, parametry do poprawienia i sprawdzenie przed kontynuacją. */
    private void showResume(Path file, SavedRun run) {
        resume = new ResumeViewModel(file, run, card, archive, tasks, ZoneId.systemDefault(), this::showStart,
                this::loadOtherPlan, this::showResumeConflicts);
        var model = resume;
        resumeScreen = new Screen(() -> new ResumeView(model).build());
        show(resumeScreen);
        resume.recheck();
    }

    /**
     * E6 przy wznowieniu: konflikty nazw tylko dla niewykonanych pozycji. Potem E7 z całym
     * planem; pozycje wykonane przed przerwaniem nie są powtarzane.
     */
    private void showResumeConflicts(ResumeViewModel.Resume resumed) {
        SavedRun run = resumed.run();
        Plan whole = Plan.of(run.items(), run.ignored());
        Plan remaining = Plan.of(run.remaining());
        List<Photo> photos = run.photos();
        var folder = new CardFolder(run.folder(), photos.size(), photos.stream().mapToLong(Photo::totalSize).sum(),
                Optional.empty());
        var selection = new TargetSelection(run.target(), resumed.report());
        var model = new ConflictsViewModel(remaining, run.keepCard(), selection, folder, previews, tasks,
                ZoneId.systemDefault(), () -> {
                    show(resumeScreen);
                    resume.recheck();
                }, skipped -> {
                    var allSkipped = new HashSet<>(run.skipped());
                    allSkipped.addAll(skipped);
                    showExecution(whole, folder, selection, allSkipped, run.keepCard(), run.done());
                });
        show(new Screen(() -> new ConflictsView(model, imagesFromCard()).build()));
    }

    /** Ekran E2. Za każdym razem szuka kart od nowa (aplikacja nie pamięta poprzedniego wyboru). */
    public void showCardSelection() {
        closePhotoSelection();
        var model = new CardSelectionViewModel(scanner, tasks, this::showPhotoSelection, planStore,
                this::loadOtherPlan);
        show(new Screen(() -> new CardSelectionView(model, this::showStart).build()));
        model.refresh();
    }

    /** Ekran E3 dla wybranego folderu. */
    public void showPhotoSelection(CardFolder folder) {
        showPhotoSelection(folder, null);
    }

    /** Ekran E3; gdy podano wczytany plan, oznaczenia i poprawki planu są z niego odtwarzane. */
    private void showPhotoSelection(CardFolder folder, SavedRun restoredFrom) {
        var model = new PhotoSelectionViewModel(folder, scanner, previews, tasks, settings,
                this::showCardSelection, this::showPlan);
        photoSelection = model;
        photoSelectionScreen = new Screen(() -> new PhotoSelectionView(model).build());
        planExclusions = Set.of();
        keepCardChoice = restoredFrom != null && restoredFrom.keepCard();
        target = null;
        targetScreen = null;
        if (restoredFrom != null) {
            model.startWith(photos -> {
                PlanRestore.Restored restored = PlanRestore.restore(restoredFrom, photos);
                planExclusions = restored.exclusions();
                return restored.marks();
            });
        }
        show(photoSelectionScreen);
        model.load();
    }

    /**
     * Ekran E4. Plan powstaje od nowa z bieżących oznaczeń, a poprawki z
     * poprzedniej wizyty w planie są nakładane ponownie.
     */
    private void showPlan() {
        var selection = photoSelection;
        Plan plan = Plan.build(selection.photos(), selection.marks());
        plan.exclude(planExclusions);
        var model = new PlanViewModel(plan, selection.folder(), () -> backToSelection(plan),
                keepCard -> showTarget(plan, keepCard), new PlanSaver(planStore, settings, tasks));
        model.keepCardProperty().set(keepCardChoice);
        model.keepCardProperty().addListener((obs, oldValue, newValue) -> keepCardChoice = newValue);
        planScreen = new Screen(() -> new PlanView(model, imagesOf(selection)).build());
        show(planScreen);
    }

    /**
     * Ekran E5 po akceptacji planu. Powrót prowadzi do tego samego ekranu planu, a ponowne
     * wejście odtwarza wartości wpisane przy poprzedniej wizycie (dla tego samego folderu karty).
     */
    private void showTarget(Plan plan, boolean keepCard) {
        Optional<TargetDraft> previous = Optional.ofNullable(target).map(TargetViewModel::draft);
        target = new TargetViewModel(plan, photoSelection.folder(), archive, tasks, settings, LocalDate.now(),
                () -> show(planScreen), selection -> showConflicts(plan, selection, keepCard));
        previous.ifPresent(target::restore);
        var model = target;
        targetScreen = new Screen(() -> new TargetView(model).build());
        show(targetScreen);
        target.recheck();
    }

    /**
     * Ekran E6: konflikty nazw w wybranym folderze (albo wynik sprawdzenia, gdy ich nie ma)
     * i ostrzeżenie o plikach usuwanych z karty bez kopii, przed wykonaniem planu.
     */
    private void showConflicts(Plan plan, TargetSelection selection, boolean keepCard) {
        var model = new ConflictsViewModel(plan, keepCard, selection, photoSelection.folder(), previews, tasks,
                ZoneId.systemDefault(), this::backToTarget,
                skipped -> showExecution(plan, photoSelection.folder(), selection, skipped, keepCard, Set.of()));
        PhotoImages images = imagesOf(photoSelection);
        show(new Screen(() -> new ConflictsView(model, images).build()));
    }

    /**
     * Ekran E7: kopiowanie i weryfikacja zaczynają się od razu. Z E7 nie ma powrotu
     * do wcześniejszych ekranów; po zakończeniu można wrócić do wyboru karty.
     */
    private void showExecution(Plan plan, CardFolder folder, TargetSelection selection, Set<Photo> skipped,
                               boolean keepCard, Set<PlanItem> doneBefore) {
        var run = new CopyRun(archive, thumbnails, plan, selection.report(), skipped, doneBefore);
        List<String> skippedNames = plan.includedItems().stream().map(PlanItem::photo)
                .filter(skipped::contains).distinct().map(Photo::name).toList();
        long filesToDelete = plan.includedItems().stream()
                .filter(item -> item instanceof PlanItem.DeleteFromCard && !skipped.contains(item.photo()))
                .filter(item -> !doneBefore.contains(item))
                .count();
        List<PlanItem> items = plan.includedItems();
        Function<Set<PlanItem>, SavedRun> snapshot = done -> new SavedRun(folder.path(), selection.display(),
                keepCard, items, done.stream().filter(items::contains).collect(Collectors.toSet()), skipped,
                Instant.now(), plan.ignored());
        var model = new ExecutionViewModel(run,
                copied -> new DeleteRun(card, archive, plan, copied, skipped, doneBefore),
                selection.display(), folder, skippedNames,
                keepCard ? 0 : filesToDelete, keepCard, tasks, System::nanoTime, this::showCardSelection,
                new RunReport.Context(folder.path().toString(), selection.display(),
                        selection.report().target(), skipped, doneBefore),
                (report, state) -> showReport(report, state, folder.path()),
                new PlanSaver(planStore, settings, tasks), snapshot);
        show(new Screen(() -> new ExecutionView(model).build()));
        model.start();
    }

    /**
     * Ekran E8: raport. Odczyt z karty jest już zakończony, więc przed odłączeniem
     * karty zatrzymujemy jeszcze wczytywanie miniaturek w tle.
     */
    private void showReport(RunReport report, SavedRun state, Path folder) {
        closePhotoSelection();
        var model = new ReportViewModel(report, folder, eject, opener, tasks, this::showStart, onQuit, state,
                new PlanSaver(planStore, settings, tasks));
        show(new Screen(() -> new ReportView(model).build()));
    }

    /** Powrót z E6 do E5: ten sam formularz, folder sprawdzany od nowa. */
    private void backToTarget() {
        show(targetScreen);
        target.recheck();
    }

    /** Powrót z E4 do tego samego ekranu E3: oznaczenia, historia, filtr i miniaturki zostają. */
    private void backToSelection(Plan plan) {
        planExclusions = plan.excluded();
        show(photoSelectionScreen);
    }

    private void closePhotoSelection() {
        if (photoSelection != null) {
            photoSelection.close();
            photoSelection = null;
            photoSelectionScreen = null;
        }
    }

    /**
     * Obrazy zdjęć czytane wprost z karty (przez pamięć podręczną), gdy nie ma selekcji
     * E3, np. przy wznowieniu planu z pliku.
     */
    private PhotoImages imagesFromCard() {
        return new PhotoImages() {
            @Override
            public Optional<PreviewImage> thumbnail(Photo photo) {
                try {
                    return Optional.of(previews.thumbnail(photo.jpg().path()));
                } catch (IOException | RuntimeException e) {
                    return Optional.empty();
                }
            }

            @Override
            public void preview(Photo photo, Consumer<Optional<PreviewImage>> callback) {
                Path file = photo.raw().map(PhotoFile::path).orElse(photo.jpg().path());
                tasks.run(() -> Optional.of(previews.preview(file)), callback, error -> callback.accept(Optional.empty()));
            }

            @Override
            public boolean respectOrientation() {
                return settings.respectOrientation();
            }
        };
    }

    private static PhotoImages imagesOf(PhotoSelectionViewModel selection) {
        return new PhotoImages() {
            @Override
            public Optional<PreviewImage> thumbnail(Photo photo) {
                return selection.thumbnailOf(photo);
            }

            @Override
            public void preview(Photo photo, Consumer<Optional<PreviewImage>> callback) {
                selection.previewOf(photo, callback);
            }

            @Override
            public boolean respectOrientation() {
                return selection.respectOrientationProperty().get();
            }
        };
    }

    private void show(Screen screen) {
        current = screen;
        scene.setRoot(screen.get());
    }

    /**
     * Ekran budowany na żądanie: widok powstaje od nowa, gdy zmienił się język interfejsu
     * od czasu jego zbudowania. Model widoku zostaje ten sam.
     */
    private static final class Screen implements Supplier<Parent> {

        private final Supplier<Parent> factory;
        private Parent built;
        private Language builtIn;

        Screen(Supplier<Parent> factory) {
            this.factory = factory;
        }

        @Override
        public Parent get() {
            if (built == null || builtIn != Messages.language()) {
                built = factory.get();
                builtIn = Messages.language();
            }
            return built;
        }
    }
}
