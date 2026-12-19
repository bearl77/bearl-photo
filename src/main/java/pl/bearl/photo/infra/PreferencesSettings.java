package pl.bearl.photo.infra;

import java.util.prefs.BackingStoreException;
import java.util.prefs.Preferences;
import pl.bearl.photo.app.archive.TargetKind;
import pl.bearl.photo.app.port.Settings;

/**
 * Ustawienia zapisane mechanizmem {@link Preferences} z Javy. Na Linuksie trafiają
 * do pliku w {@code ~/.java/.userPrefs/pl/bearl/photo/}.
 */
public final class PreferencesSettings implements Settings {

    private static final String RESPECT_ORIENTATION = "respectOrientation";
    private static final String TARGET_KIND = "targetKind";
    private static final String TARGET_PATH = "targetPath.";
    private static final String PLAN_FOLDER = "planFolder";
    private static final String LANGUAGE = "language";
    private static final String COLOR_MODE = "colorMode";

    private final Preferences node;

    public PreferencesSettings(Preferences node) {
        this.node = node;
    }

    /** Ustawienia bieżącego użytkownika systemu. */
    public static PreferencesSettings forCurrentUser() {
        return new PreferencesSettings(Preferences.userRoot().node("pl/bearl/photo"));
    }

    @Override
    public boolean respectOrientation() {
        return node.getBoolean(RESPECT_ORIENTATION, true);
    }

    @Override
    public void setRespectOrientation(boolean value) {
        node.putBoolean(RESPECT_ORIENTATION, value);
        flush();
    }

    @Override
    public TargetKind targetKind() {
        try {
            return TargetKind.valueOf(node.get(TARGET_KIND, TargetKind.LOCAL.name()));
        } catch (IllegalArgumentException e) {
            return TargetKind.LOCAL;
        }
    }

    @Override
    public void setTargetKind(TargetKind kind) {
        node.put(TARGET_KIND, kind.name());
        flush();
    }

    @Override
    public String targetPath(TargetKind kind) {
        return node.get(TARGET_PATH + kind.name(), "");
    }

    @Override
    public void setTargetPath(TargetKind kind, String path) {
        node.put(TARGET_PATH + kind.name(), path);
        flush();
    }

    @Override
    public String planFolder() {
        return node.get(PLAN_FOLDER, "");
    }

    @Override
    public void setPlanFolder(String folder) {
        node.put(PLAN_FOLDER, folder);
        flush();
    }

    /** Zapisuje od razu: domyślnie Java zapisuje ustawienia co pół minuty, a aplikację można zamknąć wcześniej. */
    private void flush() {
        try {
            node.flush();
        } catch (BackingStoreException e) {
            // ustawienie zostanie zapisane przy następnej okazji
        }
    }

    @Override
    public String language() {
        return node.get(LANGUAGE, "");
    }

    @Override
    public void setLanguage(String code) {
        node.put(LANGUAGE, code);
        flush();
    }

    @Override
    public String colorMode() {
        return node.get(COLOR_MODE, "");
    }

    @Override
    public void setColorMode(String code) {
        node.put(COLOR_MODE, code);
        flush();
    }
}
