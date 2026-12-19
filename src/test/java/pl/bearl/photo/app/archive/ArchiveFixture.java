package pl.bearl.photo.app.archive;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import pl.bearl.photo.domain.Mark;
import pl.bearl.photo.domain.Marks;
import pl.bearl.photo.domain.Photo;
import pl.bearl.photo.domain.PhotoFile;
import pl.bearl.photo.domain.plan.Plan;
import pl.bearl.photo.infra.FileSystemArchiveStore;

/** Karta i folder docelowy w katalogu tymczasowym, do testów sprawdzania folderu. */
public final class ArchiveFixture {

    public final Path card;
    public final Path archive;
    public final FileSystemArchiveStore store;

    public ArchiveFixture(Path root) throws IOException {
        this.card = Files.createDirectories(root.resolve("karta/DCIM/100EOSR5"));
        this.archive = Files.createDirectories(root.resolve("archiwum"));
        this.store = new FileSystemArchiveStore(root.resolve("gvfs"), root.resolve("dom"));
    }

    /** Plik zdjęcia na karcie z podaną treścią. */
    public PhotoFile cardFile(String name, String content) throws IOException {
        Path path = Files.writeString(card.resolve(name), content, StandardCharsets.UTF_8);
        Instant modified = Instant.parse("2026-12-14T10:00:00Z");
        Files.setLastModifiedTime(path, FileTime.from(modified));
        return PhotoFile.of(path, Files.size(path), modified).orElseThrow();
    }

    /** Plik w podfolderze archiwum. */
    public Path stored(String subfolder, String name, String content) throws IOException {
        Path folder = Files.createDirectories(archive.resolve(subfolder));
        return Files.writeString(folder.resolve(name), content, StandardCharsets.UTF_8);
    }

    public static Plan plan(List<Photo> photos, Map<Photo, Mark> marked) {
        var marks = new Marks();
        marks.set(marked);
        return Plan.build(photos, marks);
    }
}
