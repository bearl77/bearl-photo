package pl.bearl.photo.tools;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import pl.bearl.photo.app.port.PreviewImage;
import pl.bearl.photo.app.port.PreviewReader;
import pl.bearl.photo.infra.ArchiveThumbnails;
import pl.bearl.photo.infra.FormatPreviewReader;
import pl.bearl.photo.infra.cache.CacheLocation;
import pl.bearl.photo.infra.cache.CacheSession;
import pl.bearl.photo.infra.cache.CachedPreviewReader;
import pl.bearl.photo.ui.Formats;

/**
 * Program w konsoli do sprawdzenia podglądów na prawdziwym pliku JPG lub CR3.
 * Czyta plik zdjęcia i zapisuje miniaturkę i podgląd do folderu wyjściowego,
 * obrócone zgodnie z orientacją zdjęcia (tak jak miniaturki do archiwum).
 * Każdy obraz czyta dwa razy, żeby pokazać czas odczytu z pamięci podręcznej.
 *
 * <pre>./mvnw -q compile javafx:run -Dmain.class=pl.bearl.photo/pl.bearl.photo.tools.PreviewDemo "-Djavafx.args=/run/media/bearl/EOS_DIGITAL/DCIM/100EOSR5/IMG_1234.CR3 /tmp/podglady"</pre>
 */
public final class PreviewDemo {

    private PreviewDemo() {
    }

    public static void main(String[] args) throws IOException {
        if (args.length != 2) {
            System.out.println("Użycie: PreviewDemo <plik.JPG lub .CR3> <folder wyjściowy>");
            return;
        }
        Path photo = Path.of(args[0]);
        if (!Files.isRegularFile(photo)) {
            System.out.println("Nie ma takiego pliku: " + photo);
            return;
        }
        Path output = Files.createDirectories(Path.of(args[1]));
        String name = photo.getFileName().toString().replaceFirst("\\.[^.]+$", "");
        CacheSession cache = CacheSession.create(CacheLocation.forCurrentSystem(), Clock.systemUTC());
        PreviewReader reader = new CachedPreviewReader(FormatPreviewReader.forAllFormats(), cache);
        try {
            System.out.println("Pierwszy odczyt (z karty, zapis do pamięci podręcznej " + cache.folder() + "):");
            save("miniaturka", () -> reader.thumbnail(photo), output.resolve(name + "-miniaturka.jpg"));
            save("podgląd", () -> reader.preview(photo), output.resolve(name + "-podglad.jpg"));
            System.out.println("Drugi odczyt (z pamięci podręcznej):");
            save("miniaturka", () -> reader.thumbnail(photo), output.resolve(name + "-miniaturka.jpg"));
            save("podgląd", () -> reader.preview(photo), output.resolve(name + "-podglad.jpg"));
        } finally {
            cache.delete();
        }
    }

    private static void save(String what, ImageSource source, Path target) throws IOException {
        long start = System.nanoTime();
        PreviewImage image = source.read();
        long millis = (System.nanoTime() - start) / 1_000_000;
        byte[] rotated = ArchiveThumbnails.fromPreview(image);
        Files.write(target, rotated);
        System.out.printf("%-11s %8s  %5d ms  orientacja %-17s → %s%n",
                what, Formats.size(rotated.length), millis, image.orientation(), target);
    }

    @FunctionalInterface
    private interface ImageSource {
        PreviewImage read() throws IOException;
    }
}
