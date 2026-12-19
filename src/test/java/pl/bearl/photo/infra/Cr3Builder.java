package pl.bearl.photo.infra;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;

/**
 * Buduje w teście sztuczny plik CR3 o takiej budowie nagłówka jak plik z
 * EOS R5 Mark II, z podanymi obrazami. Dzięki temu w repozytorium nie ma
 * prawdziwych zdjęć.
 */
final class Cr3Builder {

    private byte[] thumbnail;
    private byte[] preview;
    private Integer orientation;

    Cr3Builder thumbnail(byte[] jpeg) {
        this.thumbnail = jpeg;
        return this;
    }

    Cr3Builder preview(byte[] jpeg) {
        this.preview = jpeg;
        return this;
    }

    /** Wartość znacznika Orientation w CMT1; bez wywołania CMT1 nie powstaje. */
    Cr3Builder orientation(int exifValue) {
        this.orientation = exifValue;
        return this;
    }

    byte[] build() {
        var canon = new ByteArrayOutputStream();
        canon.writeBytes(box("CNCV", "CanonCR3_001/00.10.00/00.00.00".getBytes(StandardCharsets.US_ASCII)));
        if (orientation != null) {
            canon.writeBytes(box("CMT1", tiffWithOrientation(orientation)));
        }
        canon.writeBytes(box("CMT2", tiffWithOrientation(1)));
        if (thumbnail != null) {
            canon.writeBytes(box("THMB", concat(
                    ByteBuffer.allocate(16).putInt(0).putShort((short) 160).putShort((short) 120)
                            .putInt(thumbnail.length).putInt(0x00010000).array(),
                    thumbnail)));
        }
        byte[] moov = box("moov", concat(
                uuidBox(Cr3PreviewReader.CANON_UUID, canon.toByteArray()),
                box("mvhd", new byte[100])));

        var file = new ByteArrayOutputStream();
        file.writeBytes(box("ftyp", "crx \0\0\0\1crx isom".getBytes(StandardCharsets.US_ASCII)));
        file.writeBytes(moov);
        if (preview != null) {
            byte[] prvw = box("PRVW", concat(
                    ByteBuffer.allocate(16).putInt(0).putShort((short) 1).putShort((short) 1620)
                            .putShort((short) 1080).putShort((short) 1).putInt(preview.length).array(),
                    preview));
            file.writeBytes(uuidBox(Cr3PreviewReader.PREVIEW_UUID,
                    concat(new byte[] {0, 0, 0, 0, 0, 0, 0, 1}, prvw)));
        }
        file.writeBytes(box("mdat", new byte[64]));
        return file.toByteArray();
    }

    static byte[] box(String type, byte[] content) {
        return concat(
                ByteBuffer.allocate(8).putInt(8 + content.length)
                        .put(type.getBytes(StandardCharsets.ISO_8859_1)).array(),
                content);
    }

    private static byte[] uuidBox(String uuid, byte[] content) {
        return box("uuid", concat(HexFormat.of().parseHex(uuid), content));
    }

    /** Najmniejszy TIFF (little endian) z jednym znacznikiem: Orientation (0x0112). */
    private static byte[] tiffWithOrientation(int value) {
        return ByteBuffer.allocate(26).order(ByteOrder.LITTLE_ENDIAN)
                .put((byte) 'I').put((byte) 'I').putShort((short) 42).putInt(8)
                .putShort((short) 1)
                .putShort((short) 0x0112).putShort((short) 3).putInt(1).putShort((short) value).putShort((short) 0)
                .putInt(0)
                .array();
    }

    private static byte[] concat(byte[]... parts) {
        var out = new ByteArrayOutputStream();
        for (byte[] part : parts) {
            out.writeBytes(part);
        }
        return out.toByteArray();
    }
}
