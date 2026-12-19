package pl.bearl.photo.infra;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.attribute.BasicFileAttributes;
import pl.bearl.photo.app.UserText;
import pl.bearl.photo.app.LocalizedIOException;
import pl.bearl.photo.app.port.CardFiles;
import pl.bearl.photo.domain.PhotoFile;

/** Pliki zdjęć na karcie zamontowanej w systemie plików. */
public final class FileSystemCardFiles implements CardFiles {

    @Override
    public boolean unchanged(PhotoFile file) throws IOException {
        if (!Files.isRegularFile(file.path(), LinkOption.NOFOLLOW_LINKS)) {
            return false;
        }
        var attributes = Files.readAttributes(file.path(), BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
        // Karty FAT/exFAT zapisują czas z dokładnością do 2 s, więc porównujemy z tolerancją.
        long difference = Math.abs(attributes.lastModifiedTime().toMillis() - file.lastModified().toEpochMilli());
        return attributes.size() == file.size() && difference <= 2000;
    }

    @Override
    public void delete(PhotoFile file) throws IOException {
        if (!Files.isRegularFile(file.path(), LinkOption.NOFOLLOW_LINKS)) {
            throw new LocalizedIOException(UserText.of("problem.delete.notRegular", file.path()));
        }
        Files.delete(file.path());
    }
}
