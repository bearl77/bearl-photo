package pl.bearl.photo.infra.cache;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;

/**
 * Klucz obrazu w pamięci podręcznej: nazwa pliku zdjęcia, rozmiar i czas
 * ostatniej zmiany. Jeśli którakolwiek się zmieni, to jest inny plik.
 */
public record CacheKey(String fileName, long size, long lastModifiedMillis) {

    /** Klucz dla pliku na karcie (odczyt atrybutów, bez czytania zawartości). */
    public static CacheKey of(Path file) throws IOException {
        var attributes = Files.readAttributes(file, BasicFileAttributes.class);
        return new CacheKey(file.getFileName().toString(), attributes.size(), attributes.lastModifiedTime().toMillis());
    }

    String fileNamePrefix() {
        return fileName + "_" + size + "_" + lastModifiedMillis;
    }
}
