package pl.bearl.photo.ui.resume;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Objects;
import java.util.function.Consumer;
import pl.bearl.photo.app.port.BackgroundTasks;
import pl.bearl.photo.app.port.PlanStore;
import pl.bearl.photo.app.port.Settings;
import pl.bearl.photo.app.resume.SavedRun;

/**
 * Zapis planu do pliku z ekranów E4, E7 i E8: podpowiada folder (folder karty,
 * z którego pochodzą zdjęcia) i nazwę pliku, zapisuje w tle i zapamiętuje folder
 * zapisu dla okna wczytywania planu na ekranie startowym.
 */
public final class PlanSaver {

    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmm");

    private final PlanStore store;
    private final Settings settings;
    private final BackgroundTasks tasks;

    public PlanSaver(PlanStore store, Settings settings, BackgroundTasks tasks) {
        this.store = Objects.requireNonNull(store);
        this.settings = Objects.requireNonNull(settings);
        this.tasks = Objects.requireNonNull(tasks);
    }

    /**
     * Folder, od którego zaczyna okno zapisu: folder karty, a gdy go już nie ma
     * (np. karta wyjęta), ostatnio używany albo folder domowy. Użytkownik może go zmienić w oknie.
     */
    public Path initialFolder(Path cardFolder) {
        return cardFolder != null && Files.isDirectory(cardFolder) ? cardFolder : initialFolder(settings);
    }

    /** Folder ostatnio używanego planu, jeśli nadal istnieje, albo folder domowy. */
    public static Path initialFolder(Settings settings) {
        String last = settings.planFolder();
        if (!last.isBlank() && Files.isDirectory(Path.of(last))) {
            return Path.of(last);
        }
        return Path.of(System.getProperty("user.home"));
    }

    /** Podpowiadana nazwa, np. {@code plan-100EOSR5-2026-12-16-1907.bearlplan}. */
    public static String fileName(SavedRun run, LocalDateTime now) {
        return "plan-" + run.folder().getFileName() + "-" + STAMP.format(now) + PlanStore.EXTENSION;
    }

    /** Zapisuje plan w tle; dopisuje rozszerzenie, gdy go brak. */
    public void save(SavedRun run, Path file, Consumer<Path> onSaved, Consumer<Throwable> onError) {
        Path target = file.getFileName().toString().endsWith(PlanStore.EXTENSION) ? file
                : file.resolveSibling(file.getFileName() + PlanStore.EXTENSION);
        tasks.run(() -> {
            store.save(run, target);
            return target;
        }, saved -> {
            if (saved.getParent() != null) {
                settings.setPlanFolder(saved.getParent().toString());
            }
            onSaved.accept(saved);
        }, onError);
    }
}
