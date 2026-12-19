package pl.bearl.photo.infra;

import com.drew.imaging.jpeg.JpegProcessingException;
import com.drew.imaging.jpeg.JpegSegmentReader;
import com.drew.imaging.jpeg.JpegSegmentType;
import com.drew.metadata.Metadata;
import com.drew.metadata.exif.ExifIFD0Directory;
import com.drew.metadata.exif.ExifReader;
import com.drew.metadata.exif.ExifThumbnailDirectory;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import pl.bearl.photo.app.port.PreviewImage;
import pl.bearl.photo.app.port.PreviewReader;
import pl.bearl.photo.domain.Orientation;

/**
 * Podglądy z plików JPG.
 *
 * <ul>
 *   <li>Miniaturka: gotowa miniaturka 160×120 z danych EXIF, czytana z
 *       nagłówka pliku. Gdy jej brak, pomniejszamy cały obraz.</li>
 *   <li>Podgląd: pomniejszony plik JPG (dłuższy bok 1620 px).</li>
 *   <li>Orientacja: znacznik Orientation z EXIF (IFD0).</li>
 * </ul>
 */
public final class JpgPreviewReader implements PreviewReader {

    @Override
    public PreviewImage thumbnail(Path file) throws IOException {
        ExifHeader header = readExifHeader(file);
        byte[] jpeg = header.thumbnail().isPresent()
                ? header.thumbnail().get()
                : JpegScaler.scale(file, THUMBNAIL_SIZE);
        return new PreviewImage(jpeg, header.orientation());
    }

    @Override
    public PreviewImage preview(Path file) throws IOException {
        Orientation orientation = readExifHeader(file).orientation();
        return new PreviewImage(JpegScaler.scale(file, PREVIEW_SIZE), orientation);
    }

    /** To, co potrzebujemy z nagłówka EXIF: orientacja i miniaturka (jeśli jest). */
    record ExifHeader(Orientation orientation, Optional<byte[]> thumbnail) {
        static final ExifHeader NONE = new ExifHeader(Orientation.NORMAL, Optional.empty());
    }

    /**
     * Czyta tylko segment APP1 z początku pliku (kilkadziesiąt KB), nie cały obraz.
     * Miniaturka leży wewnątrz tego segmentu; metadata-extractor podaje jej
     * położenie względem początku segmentu ({@code getAdjustedThumbnailOffset}).
     */
    static ExifHeader readExifHeader(Path file) throws IOException {
        Iterable<byte[]> segments;
        try {
            segments = JpegSegmentReader.readSegments(file.toFile(), List.of(JpegSegmentType.APP1))
                    .getSegments(JpegSegmentType.APP1);
        } catch (JpegProcessingException e) {
            return ExifHeader.NONE; // uszkodzony nagłówek: zdjęcie traktujemy jak bez EXIF
        }
        for (byte[] segment : segments) {
            if (ExifReader.startsWithJpegExifPreamble(segment)) {
                var metadata = new Metadata();
                new ExifReader().readJpegSegments(List.of(segment), metadata, JpegSegmentType.APP1);
                return new ExifHeader(orientation(metadata), thumbnail(metadata, segment));
            }
        }
        return ExifHeader.NONE;
    }

    private static Orientation orientation(Metadata metadata) {
        var ifd0 = metadata.getFirstDirectoryOfType(ExifIFD0Directory.class);
        if (ifd0 == null || !ifd0.containsTag(ExifIFD0Directory.TAG_ORIENTATION)) {
            return Orientation.NORMAL;
        }
        return Orientation.fromExif(ifd0.getInteger(ExifIFD0Directory.TAG_ORIENTATION));
    }

    private static Optional<byte[]> thumbnail(Metadata metadata, byte[] segment) {
        var directory = metadata.getFirstDirectoryOfType(ExifThumbnailDirectory.class);
        if (directory == null
                || directory.getAdjustedThumbnailOffset() == null
                || !directory.containsTag(ExifThumbnailDirectory.TAG_THUMBNAIL_LENGTH)) {
            return Optional.empty();
        }
        int start = directory.getAdjustedThumbnailOffset();
        int end = start + directory.getInteger(ExifThumbnailDirectory.TAG_THUMBNAIL_LENGTH);
        if (start < 0 || end > segment.length) {
            return Optional.empty();
        }
        byte[] bytes = Arrays.copyOfRange(segment, start, end);
        return isJpeg(bytes) ? Optional.of(bytes) : Optional.empty();
    }

    /** JPEG zaczyna się znacznikiem SOI: 0xFF 0xD8. */
    private static boolean isJpeg(byte[] bytes) {
        return bytes.length > 2 && (bytes[0] & 0xFF) == 0xFF && (bytes[1] & 0xFF) == 0xD8;
    }
}
