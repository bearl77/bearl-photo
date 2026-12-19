package pl.bearl.photo.infra.cache;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Optional;
import pl.bearl.photo.app.port.PreviewImage;
import pl.bearl.photo.app.port.PreviewReader;

/**
 * Czytnik podglądów z pamięcią podręczną (wzorzec dekorator): opakowuje
 * zwykły czytnik i dla każdego pliku czyta kartę tylko raz. Kolejne odczyty
 * idą z dysku lokalnego, który jest dużo szybszy niż karta.
 */
public final class CachedPreviewReader implements PreviewReader {

    private final PreviewReader source;
    private final CacheSession cache;

    public CachedPreviewReader(PreviewReader source, CacheSession cache) {
        this.source = source;
        this.cache = cache;
    }

    @Override
    public PreviewImage thumbnail(Path file) throws IOException {
        return cached(file, CacheSession.Kind.THUMBNAIL, () -> source.thumbnail(file));
    }

    @Override
    public PreviewImage preview(Path file) throws IOException {
        return cached(file, CacheSession.Kind.PREVIEW, () -> source.preview(file));
    }

    private PreviewImage cached(Path file, CacheSession.Kind kind, Loader loader) throws IOException {
        CacheKey key = CacheKey.of(file);
        Optional<PreviewImage> hit = cache.find(key, kind);
        if (hit.isPresent()) {
            return hit.get();
        }
        PreviewImage image = loader.load();
        cache.store(key, kind, image);
        return image;
    }

    @FunctionalInterface
    private interface Loader {
        PreviewImage load() throws IOException;
    }
}
