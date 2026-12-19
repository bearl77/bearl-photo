package pl.bearl.photo.app.archive;

import java.util.OptionalLong;

/**
 * Stan wskazanej ścieżki w systemie plików.
 *
 * @param exists      czy ścieżka istnieje
 * @param directory   czy jest folderem
 * @param writable    czy można w niej zapisywać; dla nieistniejącej ścieżki: czy można ją
 *                    założyć w najbliższym istniejącym folderze nadrzędnym
 * @param usableSpace wolne miejsce na nośniku; puste, gdy system go nie podaje
 *                    (zdarza się przy udziałach sieciowych)
 */
public record FolderState(boolean exists, boolean directory, boolean writable, OptionalLong usableSpace) {
}
