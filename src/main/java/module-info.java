/**
 * Moduł aplikacji Bearl Photo.
 *
 * <p>JavaFX wymaga, żeby pakiet z klasą startową był dostępny dla modułu
 * {@code javafx.graphics}, który tworzy obiekt aplikacji przez refleksję.
 */
module pl.bearl.photo {
    requires javafx.controls;
    requires java.desktop; // ImageIO: pomniejszanie i zapis JPEG
    requires com.drew.metadata; // metadata-extractor: EXIF
    requires java.prefs; // zapamiętane ustawienia użytkownika
    requires tools.jackson.databind; // plik planu (JSON)

    exports pl.bearl.photo to javafx.graphics;
    // Program konsolowy uruchamiany przez javafx-maven-plugin (ScanCardDemo)
    exports pl.bearl.photo.tools to javafx.graphics;
}
