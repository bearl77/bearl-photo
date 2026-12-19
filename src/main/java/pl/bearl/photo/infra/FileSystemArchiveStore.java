package pl.bearl.photo.infra;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Optional;
import java.util.function.LongConsumer;
import java.util.OptionalLong;
import java.util.stream.Stream;
import pl.bearl.photo.app.archive.FolderState;
import pl.bearl.photo.app.archive.StoredFile;
import pl.bearl.photo.app.port.ArchiveStore;

/**
 * Folder docelowy w systemie plików: dysk lokalny, udział zamontowany na stałe
 * (np. {@code /mnt/zdjecia}) albo udział SMB zamontowany przez menedżer plików
 * Ubuntu (GVFS, {@code /run/user/<uid>/gvfs/smb-share:server=nas,share=zdjecia}).
 */
public final class FileSystemArchiveStore implements ArchiveStore {

    private static final String SMB_PREFIX = "smb://";
    private static final String GVFS_SMB = "smb-share:";
    private static final int BUFFER = 1 << 20;

    private final Path gvfsRoot;
    private final Path home;

    /**
     * @param gvfsRoot folder, w którym GVFS montuje udziały sieciowe
     * @param home     folder domowy, do rozwinięcia „~/” w ścieżce
     */
    public FileSystemArchiveStore(Path gvfsRoot, Path home) {
        this.gvfsRoot = gvfsRoot;
        this.home = home;
    }

    /** Ustawienia bieżącego użytkownika: GVFS w {@code $XDG_RUNTIME_DIR/gvfs}. */
    public static FileSystemArchiveStore forCurrentSystem() {
        String runtime = System.getenv("XDG_RUNTIME_DIR");
        Path home = Path.of(System.getProperty("user.home"));
        Path runtimeDir = runtime != null && !runtime.isBlank() ? Path.of(runtime) : Path.of("/run/user", uidOf(home));
        return new FileSystemArchiveStore(runtimeDir.resolve("gvfs"), home);
    }

    @Override
    public Path resolve(String text) throws InvalidTargetException {
        if (text.regionMatches(true, 0, SMB_PREFIX, 0, SMB_PREFIX.length())) {
            return resolveSmb(text.substring(SMB_PREFIX.length()));
        }
        try {
            Path path = text.equals("~") ? home
                    : text.startsWith("~/") ? home.resolve(text.substring(2)) : Path.of(text);
            if (!path.isAbsolute()) {
                throw new InvalidTargetException("INVALID_PATH", "Ścieżka musi być bezwzględna: " + text);
            }
            return path.normalize();
        } catch (InvalidPathException e) {
            throw new InvalidTargetException("INVALID_PATH", e.getMessage());
        }
    }

    /** {@code serwer/udział/reszta} → folder montowania GVFS + reszta. */
    private Path resolveSmb(String address) throws InvalidTargetException {
        String[] parts = address.split("/", 3);
        if (parts.length < 2 || parts[0].isBlank() || parts[1].isBlank()) {
            throw new InvalidTargetException("INVALID_PATH", "Adres musi mieć postać smb://serwer/udział");
        }
        String server = parts[0];
        String share = parts[1];
        String rest = parts.length == 3 ? parts[2] : "";
        if (Files.isDirectory(gvfsRoot)) {
            try (Stream<Path> mounts = Files.list(gvfsRoot)) {
                Optional<Path> mount = mounts.filter(path -> isMountOf(path.getFileName().toString(), server, share))
                        .findFirst();
                if (mount.isPresent()) {
                    return rest.isEmpty() ? mount.get() : mount.get().resolve(rest).normalize();
                }
            } catch (IOException | InvalidPathException e) {
                throw new InvalidTargetException("INVALID_PATH", e.getMessage());
            }
        }
        throw new InvalidTargetException("NOT_MOUNTED", "Udział nie jest zamontowany: smb://" + server + "/" + share);
    }

    @Override
    public String display(Path path) {
        Path normalized = path.toAbsolutePath().normalize();
        if (!normalized.startsWith(gvfsRoot) || normalized.getNameCount() <= gvfsRoot.getNameCount()) {
            return normalized.toString();
        }
        Path mount = normalized.subpath(gvfsRoot.getNameCount(), gvfsRoot.getNameCount() + 1);
        String server = null;
        String share = null;
        String name = mount.toString();
        if (name.startsWith(GVFS_SMB)) {
            for (String pair : name.substring(GVFS_SMB.length()).split(",")) {
                if (pair.startsWith("server=")) {
                    server = pair.substring("server=".length());
                } else if (pair.startsWith("share=")) {
                    share = pair.substring("share=".length());
                }
            }
        }
        if (server == null || share == null) {
            return normalized.toString();
        }
        Path rest = gvfsRoot.resolve(mount).relativize(normalized);
        return SMB_PREFIX + server + "/" + share + (rest.toString().isEmpty() ? "" : "/" + rest);
    }

    /** Nazwa w stylu {@code smb-share:domain=X,server=nas,share=zdjecia,user=bearl}. */
    static boolean isMountOf(String name, String server, String share) {
        if (!name.startsWith(GVFS_SMB)) {
            return false;
        }
        String foundServer = null;
        String foundShare = null;
        for (String pair : name.substring(GVFS_SMB.length()).split(",")) {
            int eq = pair.indexOf('=');
            if (eq > 0) {
                String key = pair.substring(0, eq);
                String value = pair.substring(eq + 1);
                if (key.equals("server")) {
                    foundServer = value;
                } else if (key.equals("share")) {
                    foundShare = value;
                }
            }
        }
        return server.equalsIgnoreCase(foundServer) && share.equalsIgnoreCase(foundShare);
    }

    @Override
    public FolderState inspect(Path folder) {
        boolean exists = Files.exists(folder);
        Path existing = folder;
        while (existing != null && !Files.exists(existing)) {
            existing = existing.getParent();
        }
        if (existing == null) {
            return new FolderState(false, false, false, OptionalLong.empty());
        }
        boolean directory = Files.isDirectory(folder);
        boolean writable = Files.isDirectory(existing) && Files.isWritable(existing);
        return new FolderState(exists, directory, writable, usableSpace(existing));
    }

    private static OptionalLong usableSpace(Path path) {
        try {
            var store = Files.getFileStore(path);
            // Część udziałów sieciowych nie podaje pojemności (zwraca zera): wtedy miejsce jest nieznane.
            return store.getTotalSpace() > 0 ? OptionalLong.of(store.getUsableSpace()) : OptionalLong.empty();
        } catch (IOException e) {
            return OptionalLong.empty();
        }
    }

    @Override
    public Optional<StoredFile> find(Path file) throws IOException {
        if (!Files.exists(file)) {
            return Optional.empty();
        }
        var attributes = Files.readAttributes(file, BasicFileAttributes.class);
        return Optional.of(new StoredFile(file, attributes.size(), attributes.lastModifiedTime().toInstant()));
    }

    @Override
    public String checksum(Path file) throws IOException {
        MessageDigest digest = sha256();
        try (InputStream in = new DigestInputStream(Files.newInputStream(file), digest)) {
            byte[] buffer = new byte[BUFFER];
            while (in.read(buffer) >= 0) {
                // czytamy do końca; skrót liczy DigestInputStream
            }
        }
        return HexFormat.of().formatHex(digest.digest());
    }

    @Override
    public void createFolders(Path folder) throws IOException {
        Files.createDirectories(folder);
    }

    @Override
    public String copyVerified(Path source, Path target, LongConsumer progress) throws IOException {
        requireAbsent(target);
        Path part = partOf(target);
        MessageDigest digest = sha256();
        try (InputStream in = Files.newInputStream(source);
             FileChannel out = FileChannel.open(part, StandardOpenOption.CREATE, StandardOpenOption.WRITE,
                     StandardOpenOption.TRUNCATE_EXISTING)) {
            byte[] buffer = new byte[BUFFER];
            int read;
            while ((read = in.read(buffer)) >= 0) {
                digest.update(buffer, 0, read);
                var chunk = ByteBuffer.wrap(buffer, 0, read);
                while (chunk.hasRemaining()) {
                    out.write(chunk);
                }
                progress.accept(read);
            }
            out.force(true); // dane na dysku (albo na serwerze), zanim je sprawdzimy
        } catch (IOException e) {
            Files.deleteIfExists(part);
            throw e;
        }
        return finish(part, target, HexFormat.of().formatHex(digest.digest()));
    }

    @Override
    public String writeVerified(byte[] data, Path target) throws IOException {
        requireAbsent(target);
        Path part = partOf(target);
        try (FileChannel out = FileChannel.open(part, StandardOpenOption.CREATE, StandardOpenOption.WRITE,
                StandardOpenOption.TRUNCATE_EXISTING)) {
            var buffer = ByteBuffer.wrap(data);
            while (buffer.hasRemaining()) {
                out.write(buffer);
            }
            out.force(true);
        } catch (IOException e) {
            Files.deleteIfExists(part);
            throw e;
        }
        return finish(part, target, HexFormat.of().formatHex(sha256().digest(data)));
    }

    /** Sprawdza zapisaną kopię i nadaje jej docelową nazwę; przy niezgodności usuwa kopię. */
    private String finish(Path part, Path target, String expected) throws IOException {
        String actual = checksum(part);
        if (!actual.equals(expected)) {
            Files.deleteIfExists(part);
            throw new VerificationException("Suma kontrolna kopii nie zgadza się z oryginałem: " + target);
        }
        try {
            // Bez REPLACE_EXISTING: gdyby w międzyczasie ktoś zapisał plik o tej nazwie, nie nadpiszemy go.
            Files.move(part, target);
        } catch (IOException e) {
            Files.deleteIfExists(part);
            throw e;
        }
        return actual;
    }

    private static void requireAbsent(Path target) throws FileAlreadyExistsException {
        if (Files.exists(target)) {
            throw new FileAlreadyExistsException(target.toString());
        }
    }

    /** Nazwa tymczasowa w tym samym folderze, np. {@code .IMG_0001.CR3.part}. */
    private static Path partOf(Path target) {
        return target.resolveSibling("." + target.getFileName() + ".part");
    }

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String uidOf(Path home) {
        try {
            return String.valueOf(Files.getAttribute(home, "unix:uid"));
        } catch (IOException | UnsupportedOperationException | IllegalArgumentException e) {
            return "1000";
        }
    }
}
