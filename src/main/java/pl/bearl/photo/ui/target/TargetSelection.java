package pl.bearl.photo.ui.target;

import pl.bearl.photo.app.archive.TargetReport;

/**
 * Folder docelowy po sprawdzeniu nazw.
 *
 * @param display ścieżka tak, jak ją wpisał użytkownik (np. smb://nas/zdjecia/Grudzień2026)
 * @param report  duplikaty i konflikty nazw w tym folderze
 */
public record TargetSelection(String display, TargetReport report) {
}
