package pl.bearl.photo.infra;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import pl.bearl.photo.infra.IsoBoxes.Box;

class IsoBoxesTest {

    @TempDir
    Path dir;

    @Test
    void findsNestedBoxAndItsContent() throws Exception {
        byte[] file = concat(
                Cr3Builder.box("ftyp", new byte[8]),
                Cr3Builder.box("moov", Cr3Builder.box("ABCD", new byte[] {1, 2, 3})));

        try (FileChannel channel = open(file)) {
            var boxes = new IsoBoxes(channel);
            Box moov = boxes.findTopLevel("moov", "").orElseThrow();
            Box abcd = boxes.findChild(moov, "ABCD").orElseThrow();

            assertThat(boxes.read(abcd.contentStart(), abcd.end() - abcd.contentStart())).containsExactly(1, 2, 3);
        }
    }

    @Test
    void readsBoxWith64BitSize() throws Exception {
        byte[] file = concat(
                ByteBuffer.allocate(16).putInt(1).put("big ".getBytes()).putLong(20).array(),
                new byte[] {9, 9, 9, 9},
                Cr3Builder.box("next", new byte[0]));

        try (FileChannel channel = open(file)) {
            var boxes = new IsoBoxes(channel);
            Box big = boxes.findTopLevel("big ", "").orElseThrow();

            assertThat(big.contentStart()).isEqualTo(16);
            assertThat(big.end()).isEqualTo(20);
            assertThat(boxes.findTopLevel("next", "")).isPresent();
        }
    }

    @Test
    void stopsAtFoundBoxEvenIfLaterBoxIsDamaged() throws Exception {
        byte[] file = concat(
                Cr3Builder.box("moov", new byte[4]),
                ByteBuffer.allocate(8).putInt(1_000_000).put("mdat".getBytes()).array());

        try (FileChannel channel = open(file)) {
            var boxes = new IsoBoxes(channel);

            assertThat(boxes.findTopLevel("moov", "")).isPresent();
            assertThatThrownBy(() -> boxes.findTopLevel("none", "")).isInstanceOf(IOException.class);
        }
    }

    private FileChannel open(byte[] content) throws IOException {
        return FileChannel.open(Files.write(dir.resolve("test.bin"), content));
    }

    private static byte[] concat(byte[]... parts) {
        var out = new ByteArrayOutputStream();
        for (byte[] part : parts) {
            out.writeBytes(part);
        }
        return out.toByteArray();
    }
}
