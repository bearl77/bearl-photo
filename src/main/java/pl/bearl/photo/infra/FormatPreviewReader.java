package pl.bearl.photo.infra;

import java.io.IOException;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.Map;
import pl.bearl.photo.app.UserText;
import pl.bearl.photo.app.LocalizedIOException;
import pl.bearl.photo.app.port.PreviewImage;
import pl.bearl.photo.app.port.PreviewReader;
import pl.bearl.photo.domain.FileFormat;

/**
 * Wybiera czytnik podglądów według formatu pliku (rozszerzenia nazwy).
 * Reszta aplikacji widzi jeden {@link PreviewReader} dla wszystkich formatów.
 */
public final class FormatPreviewReader implements PreviewReader {

    private final Map<FileFormat, PreviewReader> readers;

    public FormatPreviewReader(Map<FileFormat, PreviewReader> readers) {
        this.readers = new EnumMap<>(readers);
    }

    /** Czytniki dla wszystkich obsługiwanych formatów: JPG i CR3. */
    public static FormatPreviewReader forAllFormats() {
        return new FormatPreviewReader(Map.of(
                FileFormat.JPG, new JpgPreviewReader(),
                FileFormat.RAW, new Cr3PreviewReader()));
    }

    @Override
    public PreviewImage thumbnail(Path file) throws IOException {
        return readerFor(file).thumbnail(file);
    }

    @Override
    public PreviewImage preview(Path file) throws IOException {
        return readerFor(file).preview(file);
    }

    private PreviewReader readerFor(Path file) throws IOException {
        String name = file.getFileName().toString();
        FileFormat format = FileFormat.fromFileName(name)
                .orElseThrow(() -> new LocalizedIOException(UserText.of("problem.preview.unsupported", name)));
        PreviewReader reader = readers.get(format);
        if (reader == null) {
            throw new LocalizedIOException(UserText.of("problem.preview.noReader", format, name));
        }
        return reader;
    }
}
