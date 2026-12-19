package pl.bearl.photo.infra;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;
import pl.bearl.photo.app.UserText;
import pl.bearl.photo.app.LocalizedIOException;
import pl.bearl.photo.app.port.PlanStore;
import pl.bearl.photo.app.resume.SavedRun;
import pl.bearl.photo.domain.Photo;
import pl.bearl.photo.domain.PhotoFile;
import pl.bearl.photo.domain.plan.PlanItem;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * Plik planu w formacie JSON (biblioteka Jackson), czytelny w zwykłym edytorze.
 * Ścieżki plików są zapisane jako nazwy w folderze na karcie, więc plan da się
 * wznowić, gdy karta jest zamontowana pod inną ścieżką.
 *
 * <pre>{@code
 * {
 *   "format": "bearlphoto-plan", "version": 1, "saved": "2026-12-16T18:07:00Z",
 *   "cardFolder": "/media/bearl/EOS_DIGITAL/DCIM/100EOSR5",
 *   "target": "smb://nas/zdjecia/Grudzień2026", "keepCard": false,
 *   "photos": [{"name": "IMG_0001", "skipped": false,        // "ignored": true tylko dla zdjęć ignorowanych
 *               "jpg": {"file": "IMG_0001.JPG", "size": 1024, "modified": "…"},
 *               "raw": {"file": "IMG_0001.CR3", "size": 4096, "modified": "…"}}],
 *   "items": [{"action": "copy", "photo": "IMG_0001", "file": "IMG_0001.CR3", "folder": "RAW", "done": true},
 *             {"action": "thumbnail", "photo": "IMG_0001", "source": "IMG_0001.CR3", "done": true},
 *             {"action": "delete", "photo": "IMG_0001", "file": "IMG_0001.JPG", "reason": "UNKEPT_VERSION", "done": false}]
 * }
 * }</pre>
 */
public final class JsonPlanStore implements PlanStore {

    static final String FORMAT = "bearlphoto-plan";
    static final int VERSION = 1;

    private final JsonMapper mapper = JsonMapper.builder().build();

    @Override
    public void save(SavedRun run, Path file) throws IOException {
        ObjectNode root = mapper.createObjectNode();
        root.put("format", FORMAT);
        root.put("version", VERSION);
        root.put("saved", run.saved().toString());
        root.put("cardFolder", run.folder().toString());
        root.put("target", run.target());
        root.put("keepCard", run.keepCard());
        ArrayNode photos = root.putArray("photos");
        for (Photo photo : run.photos()) {
            writePhoto(photos.addObject(), photo).put("skipped", run.skipped().contains(photo));
        }
        for (Photo photo : run.ignored()) {
            writePhoto(photos.addObject(), photo).put("ignored", true);
        }
        ArrayNode items = root.putArray("items");
        for (PlanItem item : run.items()) {
            ObjectNode node = items.addObject();
            switch (item) {
                case PlanItem.CopyFile copy -> {
                    node.put("action", "copy");
                    node.put("photo", copy.photo().name());
                    node.put("file", name(copy.file()));
                    node.put("folder", copy.folder().name());
                }
                case PlanItem.WriteThumbnail thumbnail -> {
                    node.put("action", "thumbnail");
                    node.put("photo", thumbnail.photo().name());
                    node.put("source", name(thumbnail.source()));
                }
                case PlanItem.DeleteFromCard delete -> {
                    node.put("action", "delete");
                    node.put("photo", delete.photo().name());
                    node.put("file", name(delete.file()));
                    node.put("reason", delete.reason().name());
                }
            }
            node.put("done", run.done().contains(item));
        }
        // Najpierw plik tymczasowy obok docelowego: przerwany zapis nie zniszczy poprzedniego planu.
        Path temporary = file.resolveSibling("." + file.getFileName() + ".tmp");
        try (OutputStream out = Files.newOutputStream(temporary)) {
            mapper.writerWithDefaultPrettyPrinter().writeValue(out, root);
        } catch (JacksonException e) {
            throw new LocalizedIOException(UserText.of("problem.plan.saveFailed", e.getOriginalMessage()), e);
        }
        Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }

    @Override
    public List<Path> findIn(Path folder) throws IOException {
        try (Stream<Path> files = Files.list(folder)) {
            return files.filter(file -> {
                String name = file.getFileName().toString();
                return !name.startsWith(".") && name.toLowerCase(Locale.ROOT).endsWith(EXTENSION)
                        && Files.isRegularFile(file);
            }).sorted().toList();
        }
    }

    @Override
    public SavedRun load(Path file) throws IOException {
        JsonNode root;
        try (InputStream in = Files.newInputStream(file)) {
            root = mapper.readTree(in);
        } catch (JacksonException e) {
            throw new LocalizedIOException(UserText.of("problem.plan.badJson", e.getOriginalMessage()), e);
        }
        if (root == null || !FORMAT.equals(root.path("format").asString(""))) {
            throw new LocalizedIOException(UserText.of("problem.plan.notPlan"));
        }
        int version = root.path("version").asInt(0);
        if (version != VERSION) {
            throw new LocalizedIOException(UserText.of("problem.plan.version", version));
        }
        try {
            Path folder = Path.of(text(root, "cardFolder"));
            Map<String, Photo> photos = new LinkedHashMap<>();
            Set<Photo> skipped = new HashSet<>();
            List<Photo> ignored = new ArrayList<>();
            for (JsonNode node : root.path("photos")) {
                PhotoFile jpg = readFile(node.path("jpg"), folder);
                Optional<PhotoFile> raw = node.has("raw") ? Optional.of(readFile(node.path("raw"), folder)) : Optional.empty();
                Photo photo = new Photo(jpg, raw);
                if (!photo.name().equals(text(node, "name"))) {
                    throw new LocalizedIOException(UserText.of("problem.plan.nameMismatch", text(node, "name")));
                }
                photos.put(photo.name(), photo);
                if (node.path("skipped").asBoolean(false)) {
                    skipped.add(photo);
                }
                if (node.path("ignored").asBoolean(false)) {
                    ignored.add(photo);
                }
            }
            List<PlanItem> items = new ArrayList<>();
            Set<PlanItem> done = new HashSet<>();
            for (JsonNode node : root.path("items")) {
                PlanItem item = readItem(node, photos);
                items.add(item);
                if (node.path("done").asBoolean(false)) {
                    done.add(item);
                }
            }
            return new SavedRun(folder, text(root, "target"), root.path("keepCard").asBoolean(false), items, done,
                    skipped, Instant.parse(text(root, "saved")), ignored);
        } catch (DateTimeParseException | IllegalArgumentException e) {
            throw new LocalizedIOException(UserText.of("problem.plan.damaged", e.getMessage()), e);
        }
    }

    private static ObjectNode writePhoto(ObjectNode node, Photo photo) {
        node.put("name", photo.name());
        writeFile(node.putObject("jpg"), photo.jpg());
        photo.raw().ifPresent(raw -> writeFile(node.putObject("raw"), raw));
        return node;
    }

    private static PlanItem readItem(JsonNode node, Map<String, Photo> photos) throws IOException {
        Photo photo = photos.get(text(node, "photo"));
        if (photo == null) {
            throw new LocalizedIOException(UserText.of("problem.plan.unknownPhoto", text(node, "photo")));
        }
        String action = text(node, "action");
        return switch (action) {
            case "copy" -> new PlanItem.CopyFile(photo, fileOf(photo, text(node, "file")),
                    PlanItem.ArchiveFolder.valueOf(text(node, "folder")));
            case "thumbnail" -> new PlanItem.WriteThumbnail(photo, fileOf(photo, text(node, "source")));
            case "delete" -> new PlanItem.DeleteFromCard(photo, fileOf(photo, text(node, "file")),
                    PlanItem.DeleteReason.valueOf(text(node, "reason")));
            default -> throw new LocalizedIOException(UserText.of("problem.plan.unknownAction", action));
        };
    }

    /** Plik zdjęcia o podanej nazwie: jego JPG albo RAW. */
    private static PhotoFile fileOf(Photo photo, String name) throws IOException {
        if (name(photo.jpg()).equals(name)) {
            return photo.jpg();
        }
        if (photo.raw().isPresent() && name(photo.raw().get()).equals(name)) {
            return photo.raw().get();
        }
        throw new LocalizedIOException(UserText.of("problem.plan.foreignFile", name, photo.name()));
    }

    private static void writeFile(ObjectNode node, PhotoFile file) {
        node.put("file", name(file));
        node.put("size", file.size());
        node.put("modified", file.lastModified().toString());
    }

    private static PhotoFile readFile(JsonNode node, Path folder) throws IOException {
        String name = text(node, "file");
        if (name.contains("/") || name.contains("\\") || name.startsWith(".")) {
            throw new LocalizedIOException(UserText.of("problem.plan.badFileName", name));
        }
        return PhotoFile.of(folder.resolve(name), node.path("size").asLong(-1), Instant.parse(text(node, "modified")))
                .orElseThrow(() -> new LocalizedIOException(UserText.of("problem.plan.notPhotoFile", name)));
    }

    private static String name(PhotoFile file) {
        return file.path().getFileName().toString();
    }

    private static String text(JsonNode node, String field) throws IOException {
        JsonNode value = node.path(field);
        if (!value.isString()) {
            throw new LocalizedIOException(UserText.of("problem.plan.missingField", field));
        }
        return value.asString();
    }
}
