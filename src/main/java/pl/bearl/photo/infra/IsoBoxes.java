package pl.bearl.photo.infra;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import java.util.Optional;
import pl.bearl.photo.app.UserText;
import pl.bearl.photo.app.LocalizedIOException;

/**
 * Minimalny czytnik pudełek (ang. box) formatu ISO BMFF, na którym opiera się CR3.
 *
 * <p>Plik to ciąg pudełek: 4 bajty rozmiaru, 4 znaki typu, treść. Pudełko może
 * zawierać kolejne pudełka. Typ {@code uuid} ma po nagłówku jeszcze 16 bajtów
 * identyfikatora. Czytamy tylko nagłówki i wskazane fragmenty, nigdy cały plik.
 */
final class IsoBoxes {

    /** Górna granica pojedynczego odczytu, chroni przed uszkodzonym plikiem. */
    static final int MAX_READ = 16 * 1024 * 1024;

    private final FileChannel channel;
    private final long fileSize;

    IsoBoxes(FileChannel channel) throws IOException {
        this.channel = channel;
        this.fileSize = channel.size();
    }

    /**
     * Pudełko w pliku.
     *
     * @param type  typ, np. {@code moov}
     * @param uuid  identyfikator szesnastkowo dla typu {@code uuid}, w innych przypadkach pusty napis
     * @param start położenie pierwszego bajtu nagłówka
     * @param contentStart położenie pierwszego bajtu treści (za nagłówkiem i uuid)
     * @param end   położenie pierwszego bajtu za pudełkiem
     */
    record Box(String type, String uuid, long start, long contentStart, long end) {

        boolean is(String type, String uuid) {
            return this.type.equals(type) && this.uuid.equals(uuid);
        }
    }

    /** Pierwsze pudełko danego typu na najwyższym poziomie pliku. */
    Optional<Box> findTopLevel(String type, String uuid) throws IOException {
        return find(0, fileSize, type, uuid);
    }

    /** Pierwsze pudełko danego typu wewnątrz pudełka {@code parent}. */
    Optional<Box> findChild(Box parent, String type) throws IOException {
        return find(parent.contentStart(), parent.end(), type, "");
    }

    /** Pierwsze pudełko danego typu wewnątrz pudełka {@code parent}. */
    Optional<Box> findChild(Box parent, String type, String uuid) throws IOException {
        return find(parent.contentStart(), parent.end(), type, uuid);
    }

    /**
     * Przegląda pudełka leżące jedno za drugim od {@code from} do {@code to}
     * i zatrzymuje się na pierwszym pasującym. Dalszych pudełek nie czyta,
     * więc uszkodzenie za szukanym pudełkiem nie przeszkadza.
     */
    Optional<Box> find(long from, long to, String type, String uuid) throws IOException {
        long end = Math.min(to, fileSize);
        long position = from;
        while (position + 8 <= end) {
            Box box = readHeader(position, end);
            if (box.is(type, uuid)) {
                return Optional.of(box);
            }
            position = box.end();
        }
        return Optional.empty();
    }

    /** Czyta {@code length} bajtów od położenia {@code position}. */
    byte[] read(long position, long length) throws IOException {
        if (length < 0 || length > MAX_READ || position < 0 || position + length > fileSize) {
            throw new LocalizedIOException(UserText.of("problem.preview.outside", position, length));
        }
        ByteBuffer buffer = ByteBuffer.allocate((int) length);
        while (buffer.hasRemaining()) {
            if (channel.read(buffer, position + buffer.position()) < 0) {
                throw new LocalizedIOException(UserText.of("problem.preview.truncated"));
            }
        }
        return buffer.array();
    }

    private Box readHeader(long position, long limit) throws IOException {
        ByteBuffer header = ByteBuffer.wrap(read(position, Math.min(32, limit - position)));
        long size = Integer.toUnsignedLong(header.getInt());
        String type = new String(header.array(), 4, 4, StandardCharsets.ISO_8859_1);
        header.position(8);
        int headerSize = 8;
        if (size == 1) { // rozmiar 64-bitowy zaraz za typem
            requireRemaining(header, 8);
            size = header.getLong();
            headerSize = 16;
        } else if (size == 0) { // pudełko sięga do końca pliku
            size = limit - position;
        }
        String uuid = "";
        if (type.equals("uuid")) {
            requireRemaining(header, 16);
            uuid = HexFormat.of().formatHex(header.array(), headerSize, headerSize + 16);
            headerSize += 16;
        }
        if (size < headerSize || position + size > limit) {
            throw new LocalizedIOException(UserText.of("problem.preview.badBox", type, position));
        }
        return new Box(type, uuid, position, position + headerSize, position + size);
    }

    private static void requireRemaining(ByteBuffer header, int bytes) throws IOException {
        if (header.remaining() < bytes) {
            throw new LocalizedIOException(UserText.of("problem.preview.shortHeader"));
        }
    }
}
