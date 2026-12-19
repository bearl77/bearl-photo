package pl.bearl.photo;

import java.io.IOException;
import java.time.Clock;
import java.time.ZoneId;
import java.util.Locale;
import javafx.application.Application;
import javafx.application.ColorScheme;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import pl.bearl.photo.app.port.CardEject;
import pl.bearl.photo.app.port.PreviewReader;
import pl.bearl.photo.infra.FileSystemArchiveStore;
import pl.bearl.photo.infra.FileSystemCardFiles;
import pl.bearl.photo.infra.FileSystemCardScanner;
import pl.bearl.photo.infra.FormatPreviewReader;
import pl.bearl.photo.infra.JsonPlanStore;
import pl.bearl.photo.infra.MacCardEject;
import pl.bearl.photo.infra.MountRoots;
import pl.bearl.photo.infra.PreferencesSettings;
import pl.bearl.photo.infra.PreviewThumbnailMaker;
import pl.bearl.photo.infra.SystemFolderOpener;
import pl.bearl.photo.infra.UdisksCardEject;
import pl.bearl.photo.infra.cache.CacheJanitor;
import pl.bearl.photo.infra.cache.CacheLocation;
import pl.bearl.photo.infra.cache.CacheSession;
import pl.bearl.photo.infra.cache.CachedPreviewReader;
import pl.bearl.photo.ui.FxBackgroundTasks;
import pl.bearl.photo.ui.ColorMode;
import pl.bearl.photo.ui.Language;
import pl.bearl.photo.ui.Messages;
import pl.bearl.photo.ui.Navigator;
import pl.bearl.photo.ui.Theme;

/**
 * Klasa startowa aplikacji i jedyne miejsce, w którym tworzymy usługi i łączymy
 * je z ekranami (composition root), bez frameworka do wstrzykiwania zależności.
 */
public final class BearlPhotoApp extends Application {

    private static final System.Logger LOG = System.getLogger(BearlPhotoApp.class.getName());
    private static final double WINDOW_WIDTH = 1280;
    private static final double WINDOW_HEIGHT = 860;
    /** Poniżej tej szerokości pasek narzędzi E3 się nie mieści. */
    private static final double MIN_WIDTH = 1180;
    private static final double MIN_HEIGHT = 720;

    private final FxBackgroundTasks tasks = new FxBackgroundTasks();

    @Override
    public void start(Stage stage) throws IOException {
        var scanner = new FileSystemCardScanner(MountRoots.forCurrentSystem(), ZoneId.systemDefault());
        var cache = CacheSession.create(CacheLocation.forCurrentSystem(), Clock.systemUTC());
        cleanCacheInBackground(cache);
        PreviewReader previews = new CachedPreviewReader(FormatPreviewReader.forAllFormats(), cache);
        var settings = PreferencesSettings.forCurrentUser();
        Messages.setLanguage(Language.choose(settings.language(), Locale.getDefault()));
        boolean systemDark = Platform.getPreferences().getColorScheme() == ColorScheme.DARK;
        Theme.setMode(ColorMode.choose(settings.colorMode(), systemDark));
        Theme.modeProperty().addListener((obs, oldMode, newMode) -> settings.setColorMode(newMode.code()));
        var scene = new Scene(new StackPane(), WINDOW_WIDTH, WINDOW_HEIGHT);
        Theme.apply(scene);
        var navigator = new Navigator(scene, scanner, previews, tasks, settings,
                FileSystemArchiveStore.forCurrentSystem(), new PreviewThumbnailMaker(previews),
                new FileSystemCardFiles(), cardEjectForCurrentSystem(), SystemFolderOpener.forCurrentSystem(), Platform::exit,
                new JsonPlanStore());

        stage.setTitle(AppInfo.NAME);
        Theme.applyIcon(stage);
        stage.setScene(scene);
        stage.setMinWidth(MIN_WIDTH);
        stage.setMinHeight(MIN_HEIGHT);
        navigator.showStart();
        stage.show();
    }

    /** Odłączanie karty: {@code diskutil} na macOS, {@code udisksctl} na Ubuntu. */
    private static CardEject cardEjectForCurrentSystem() {
        boolean mac = System.getProperty("os.name").toLowerCase(Locale.ROOT).contains("mac");
        return mac ? new MacCardEject() : new UdisksCardEject();
    }

    /** Usuwa stare foldery pamięci podręcznej (starsze niż 7 dni, powyżej 5 GB), nie blokując okna. */
    private void cleanCacheInBackground(CacheSession current) {
        var janitor = new CacheJanitor(CacheLocation.forCurrentSystem(), Clock.systemUTC());
        tasks.run(() -> {
            janitor.clean(current.folder());
            return null;
        }, done -> { }, error -> LOG.log(System.Logger.Level.WARNING, "Sprzątanie pamięci podręcznej nie powiodło się", error));
    }

    @Override
    public void stop() {
        tasks.close();
    }

    public static void main(String[] args) {
        launch(args);
    }
}
