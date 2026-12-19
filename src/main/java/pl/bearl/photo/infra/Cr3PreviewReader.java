package pl.bearl.photo.infra;

import com.drew.lang.ByteArrayReader;
import com.drew.metadata.Metadata;
import com.drew.metadata.exif.ExifIFD0Directory;
import com.drew.metadata.exif.ExifReader;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Optional;
import pl.bearl.photo.app.UserText;
import pl.bearl.photo.app.LocalizedIOException;
import pl.bearl.photo.app.port.PreviewImage;
import pl.bearl.photo.app.port.PreviewReader;
import pl.bearl.photo.domain.Orientation;
import pl.bearl.photo.infra.IsoBoxes.Box;

/**
 * Podglądy z plików CR3, bez dekodowania danych RAW.
 *
 * <p>Aparat zapisuje w nagłówku CR3 gotowe obrazy JPEG. Wszystko, czego
 * potrzebujemy, leży w pierwszych kilkuset KB pliku:
 *
 * <pre>
 * ftyp
 * moov
 *   uuid 85c0b687…  (pudełko Canon)
 *     CMT1          znaczniki TIFF IFD0, w tym Orientation
 *     THMB          miniaturka 160×120
 * uuid eaf42b5e…    (podgląd)
 *   PRVW            podgląd 1620×1080
 * mdat              dane RAW (nie czytamy)
 * </pre>
 *
 * <p>W THMB i PRVW obraz JPEG zaczyna się 16 bajtów za nagłówkiem pudełka,
 * a jego długość leży w ostatnich 4 bajtach przed obrazem (PRVW) lub w
 * bajtach 8–11 treści (THMB).
 */
public final class Cr3PreviewReader implements PreviewReader {

    static final String CANON_UUID = "85c0b687820f11e08111f4ce462b6a48";
    static final String PREVIEW_UUID = "eaf42b5e1c984b88b9fbb7dc406e4d16";

    /** Bajty przed obrazem w treści THMB i PRVW. */
    private static final int IMAGE_OFFSET = 16;
    /** W pudełku podglądu przed PRVW leży 8 bajtów nieznanego przeznaczenia. */
    private static final int PREVIEW_UUID_PREFIX = 8;

    @Override
    public PreviewImage thumbnail(Path file) throws IOException {
        try (FileChannel channel = FileChannel.open(file, StandardOpenOption.READ)) {
            var boxes = new IsoBoxes(channel);
            Box canon = canonBox(boxes, file);
            Box thmb = required(boxes.findChild(canon, "THMB"), "THMB", file);
            // treść THMB: wersja i flagi (4), szerokość (2), wysokość (2), długość JPEG (4), 4 bajty
            int length = ByteBuffer.wrap(boxes.read(thmb.contentStart() + 8, 4)).getInt();
            byte[] jpeg = image(boxes, thmb, length, file);
            return new PreviewImage(jpeg, orientation(boxes, canon));
        }
    }

    @Override
    public PreviewImage preview(Path file) throws IOException {
        try (FileChannel channel = FileChannel.open(file, StandardOpenOption.READ)) {
            var boxes = new IsoBoxes(channel);
            Orientation orientation = orientation(boxes, canonBox(boxes, file));
            Box uuid = required(boxes.findTopLevel("uuid", PREVIEW_UUID), "uuid PRVW", file);
            Box prvw = required(
                    boxes.find(uuid.contentStart() + PREVIEW_UUID_PREFIX, uuid.end(), "PRVW", ""), "PRVW", file);
            // treść PRVW: 4 bajty, 2 bajty, szerokość (2), wysokość (2), 2 bajty, długość JPEG (4)
            int length = ByteBuffer.wrap(boxes.read(prvw.contentStart() + 12, 4)).getInt();
            return new PreviewImage(image(boxes, prvw, length, file), orientation);
        }
    }

    private static Box canonBox(IsoBoxes boxes, Path file) throws IOException {
        Box moov = required(boxes.findTopLevel("moov", ""), "moov", file);
        return required(boxes.findChild(moov, "uuid", CANON_UUID), "uuid Canon", file);
    }

    private static byte[] image(IsoBoxes boxes, Box box, int length, Path file) throws IOException {
        long start = box.contentStart() + IMAGE_OFFSET;
        if (length < 2 || start + length > box.end()) {
            throw new LocalizedIOException(UserText.of("problem.preview.cr3Length", box.type(), file));
        }
        byte[] jpeg = boxes.read(start, length);
        if ((jpeg[0] & 0xFF) != 0xFF || (jpeg[1] & 0xFF) != 0xD8) {
            throw new LocalizedIOException(UserText.of("problem.preview.cr3NoJpeg", box.type(), file));
        }
        return jpeg;
    }

    /** Orientacja ze znacznika TIFF w CMT1. Brak CMT1 lub znacznika oznacza zdjęcie bez obrotu. */
    private static Orientation orientation(IsoBoxes boxes, Box canon) throws IOException {
        var cmt1 = boxes.findChild(canon, "CMT1");
        if (cmt1.isEmpty()) {
            return Orientation.NORMAL;
        }
        Box box = cmt1.get();
        byte[] tiff = boxes.read(box.contentStart(), box.end() - box.contentStart());
        var metadata = new Metadata();
        new ExifReader().extract(new ByteArrayReader(tiff), metadata);
        var ifd0 = metadata.getFirstDirectoryOfType(ExifIFD0Directory.class);
        if (ifd0 == null || !ifd0.containsTag(ExifIFD0Directory.TAG_ORIENTATION)) {
            return Orientation.NORMAL;
        }
        return Orientation.fromExif(ifd0.getInteger(ExifIFD0Directory.TAG_ORIENTATION));
    }

    private static Box required(Optional<Box> box, String what, Path file) throws IOException {
        return box.orElseThrow(() -> new LocalizedIOException(UserText.of("problem.preview.cr3Missing", what, file)));
    }
}
