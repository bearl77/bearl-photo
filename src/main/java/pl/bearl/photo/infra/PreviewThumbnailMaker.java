package pl.bearl.photo.infra;

import java.io.IOException;
import java.nio.file.Path;
import pl.bearl.photo.app.port.PreviewReader;
import pl.bearl.photo.app.port.ThumbnailMaker;

/**
 * Miniaturka do archiwum z podglądu zdjęcia. Podgląd pochodzi z pamięci
 * podręcznej, jeśli był oglądany w selekcji; inaczej jest czytany z karty.
 */
public final class PreviewThumbnailMaker implements ThumbnailMaker {

    private final PreviewReader previews;

    public PreviewThumbnailMaker(PreviewReader previews) {
        this.previews = previews;
    }

    @Override
    public byte[] archiveThumbnail(Path source) throws IOException {
        return ArchiveThumbnails.fromPreview(previews.preview(source));
    }
}
