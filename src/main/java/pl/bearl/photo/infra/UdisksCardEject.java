package pl.bearl.photo.infra;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import pl.bearl.photo.app.UserText;
import pl.bearl.photo.app.LocalizedIOException;
import pl.bearl.photo.app.port.CardEject;

/**
 * Odłączenie karty na Linuksie przez {@code udisksctl unmount}, tak jak robi to
 * menedżer plików. Urządzenie (np. {@code /dev/sdb1}) wynika z listy zamontowanych
 * systemów plików w {@code /proc/self/mounts}.
 */
public final class UdisksCardEject implements CardEject {

    private static final Pattern OCTAL = Pattern.compile("\\\\([0-7]{3})");
    private final Path mounts;
    private final SystemCommand.Runner runner;

    public UdisksCardEject() {
        this(Path.of("/proc/self/mounts"), SystemCommand::run);
    }

    UdisksCardEject(Path mounts, SystemCommand.Runner runner) {
        this.mounts = mounts;
        this.runner = runner;
    }

    @Override
    public void eject(Path onCard) throws IOException {
        Mount mount = mountOf(onCard.toAbsolutePath().normalize(), Files.readAllLines(mounts, StandardCharsets.UTF_8))
                .orElseThrow(() -> new LocalizedIOException(UserText.of("problem.eject.noMedium", onCard)));
        runner.run(List.of("udisksctl", "unmount", "--no-user-interaction", "-b", mount.device()));
    }

    /** Zamontowany nośnik z urządzeniem w /dev, w którym leży ścieżka (najdłuższy pasujący punkt montowania). */
    static Optional<Mount> mountOf(Path path, List<String> lines) {
        Mount best = null;
        for (String line : lines) {
            String[] fields = line.split(" ");
            if (fields.length < 2 || !fields[0].startsWith("/dev/")) {
                continue;
            }
            Path point = Path.of(unescape(fields[1]));
            if (point.getNameCount() == 0 || !path.startsWith(point)) {
                continue; // główny system plików „/” nigdy nie jest kartą
            }
            if (best == null || point.getNameCount() > best.point().getNameCount()) {
                best = new Mount(unescape(fields[0]), point);
            }
        }
        return Optional.ofNullable(best);
    }

    /** W /proc/self/mounts spacja to {@code \040}, tabulator {@code \011} itd. */
    static String unescape(String field) {
        Matcher matcher = OCTAL.matcher(field);
        var result = new StringBuilder();
        while (matcher.find()) {
            matcher.appendReplacement(result, Matcher.quoteReplacement(
                    String.valueOf((char) Integer.parseInt(matcher.group(1), 8))));
        }
        matcher.appendTail(result);
        return result.toString();
    }

    /** Zamontowany nośnik: urządzenie i punkt montowania. */
    record Mount(String device, Path point) {
    }
}
