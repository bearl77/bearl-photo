package pl.bearl.photo.app.port;

import pl.bearl.photo.app.archive.TargetKind;

/**
 * Ustawienia użytkownika zapamiętywane między uruchomieniami aplikacji.
 */
public interface Settings {

    /** Czy miniaturki i podglądy mają być obracane według orientacji zdjęcia. Domyślnie tak. */
    boolean respectOrientation();

    void setRespectOrientation(boolean value);

    /** Rodzaj ostatnio wybranej lokalizacji folderu docelowego. Domyślnie folder lokalny. */
    TargetKind targetKind();

    void setTargetKind(TargetKind kind);

    /** Ostatnio wpisana ścieżka dla danego rodzaju lokalizacji; pusty tekst, gdy jeszcze jej nie było. */
    String targetPath(TargetKind kind);

    void setTargetPath(TargetKind kind, String path);

    /** Folder, w którym ostatnio zapisano albo z którego wczytano plan; pusty tekst, gdy jeszcze go nie było. */
    String planFolder();

    void setPlanFolder(String folder);

    /** Kod języka interfejsu (np. „pl”, „en”); pusty tekst, gdy użytkownik jeszcze go nie wybrał. */
    String language();

    void setLanguage(String code);

    /** Kod trybu kolorów (np. „light”, „dark”); pusty tekst, gdy użytkownik jeszcze go nie wybrał. */
    String colorMode();

    void setColorMode(String code);
}
