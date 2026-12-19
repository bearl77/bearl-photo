package pl.bearl.photo;

/**
 * Stałe opisujące aplikację: nazwa w tytule okna i minimalna wersja Javy.
 */
public final class AppInfo {

    /** Nazwa aplikacji widoczna w tytule okna. */
    public static final String NAME = "Bearl Photo";

    /** Najniższa wersja Javy, na której aplikacja działa (Java 25 LTS). */
    public static final int REQUIRED_JAVA_VERSION = 25;

    private AppInfo() {
        // tylko stałe, bez obiektów
    }

    /** Zwraca {@code true}, gdy bieżąca Java ma co najmniej wymaganą wersję. */
    public static boolean isSupportedJava(Runtime.Version version) {
        return version.feature() >= REQUIRED_JAVA_VERSION;
    }
}
