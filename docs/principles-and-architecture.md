# Bearl Photo: code principles and architecture

This document describes the current architecture of the application and the rules the code follows.

## 1. Main principles

1. **Photo safety above all.** The code that deletes files from the card is in one place, is small and
   has the most tests. Deletion (`DeleteRun`) starts only after the complete set of copies has been
   confirmed, and before each file it checks again that the file on the card is the one from the plan
   and that the archive holds a kept copy of the original's size. The archive is never overwritten:
   copying does not use the replace option, and a file is first written under a temporary name
   (`IMG_0001.CR3.part`) and gets its final name only after it has been written completely.
2. **Logic separated from windows.** The archiving rules (RAW and JPG pairs, keep rules, plan
   building, conflicts, execution) are plain Java without JavaFX. They can be tested without opening a
   window and without a card in the reader.
3. **The window never freezes.** The JavaFX thread only draws and reacts to keys. Reading the card,
   previews, copying and checksums run in the background; only the result comes back to the window.
4. **Few dependencies.** Every library must justify its place. No Spring, no Lombok, no dependency
   injection framework: objects are wired by a single start-up class.
5. **Immutable data.** The model is mostly `record`s and unmodifiable collections. A state change
   (for example marking a photo) creates a new state or goes through one explicit place.
6. **Readability over cleverness.** Small classes with one responsibility, names that say what they do,
   no `null` in APIs (`Optional` or an empty collection instead), errors as exceptions with a clear
   message or as explicit results (for example a list of conflicts).
7. **Same code on every system.** Ubuntu is the main system; macOS is supported with the same code.
   Only small adapters differ per system (mount roots, cache folder, opening a folder, ejecting a card),
   each selected from `os.name` in one place.

## 2. Architecture: layers and packages

One Maven module (JPMS module `pl.bearl.photo`), packages arranged as layers. Dependencies go only
downwards: `ui` → `app` → `domain`, and `infra` implements interfaces defined in `app.port`
(a simplified ports and adapters pattern).

```
pl.bearl.photo
├── domain        model and rules, plain Java (Photo, PhotoFile, PhotoPairing, Mark, Marks)
│   ├── plan      Plan, PlanGroup, PlanItem (CopyFile / WriteThumbnail / DeleteFromCard)
│   └── archive   ArchiveLayout: folders minis/RAW/JPG in the archive
├── app           use cases
│   ├── port      interfaces to the outside world (CardScanner, PreviewReader, ArchiveStore, CardFiles,
│   │             CardEject, FolderOpener, PlanStore, Settings, ThumbnailMaker, BackgroundTasks)
│   ├── command   commands with undo/redo history (Command, CommandHistory)
│   ├── marking   SetMarks: marking photos (single, selection, bulk)
│   ├── archive   target folder check, duplicates and name conflicts
│   ├── execution CopyRun (copy with verification), DeleteRun (deletion from the card), RunReport
│   └── resume    saved plan (SavedRun), resume checks, restoring marks from a plan
├── infra         port implementations: file system, EXIF/CR3 reading, preview cache, JSON plan files,
│                 user preferences, system adapters (udisksctl/diskutil, xdg-open/open)
├── ui            JavaFX: views and view models of screens E1–E9, shared components, Navigator
├── tools         small console programs for manual checks (ScanCardDemo, PreviewDemo)
└── BearlPhotoApp start-up class: creates the objects and wires them together (composition root)
```

What this gives in practice:

- `domain` and `app` are tested quickly with fake port implementations (for example a "card" in a
  test's temporary folder).
- CR3 reading is tested separately from the rest of the application.
- Changes in the windows do not touch the archiving rules, and vice versa.

## 3. Design patterns

| Pattern | Where | Why |
| --- | --- | --- |
| Ports and adapters (interface + implementation) | `app.port` ↔ `infra` | The logic does not know whether it reads a real card or a test folder. |
| MVVM (view + view model) | `ui` | The view model holds the screen state in JavaFX properties (`ObjectProperty`, `ObservableList`); the view only binds to them. View models are tested without a window. |
| Command with history | E3: X, R, I, Shift+X, Shift+R | Every marking is an object with `execute()` and `undo()`. The command history gives Ctrl+Z and Ctrl+Y; a bulk action or an action on a selection is a single command. |
| Strategy | preview reading | Separate implementations for JPG and CR3 behind the common `PreviewReader` interface; `CachedPreviewReader` adds the disk cache. |
| Sealed type (`sealed interface`) | plan items | `PlanItem` = `CopyFile` / `WriteThumbnail` / `DeleteFromCard`. The compiler checks that every kind of item is handled. |
| State machine | screen flow and plan item state | Explicit transitions E1→E2→…→E8 (and E9 for resuming) and item states (pending, done, skipped, error). Deletion cannot be "jumped to". |
| Observer | background task progress | Built into JavaFX (`Task` with `progress` and `message`); the screen only observes. |
| Factory / manual wiring | `BearlPhotoApp` | One place that shows what the application is made of, including the per-system adapters. |

## 4. Libraries

| Library | Version | Purpose |
| --- | --- | --- |
| JDK 25 LTS | 25 | Language, `java.nio.file`, `MessageDigest` (SHA-256), `jlink`, `jpackage` |
| OpenJFX | 25.0.5 | Windows |
| metadata-extractor | 2.22.0 | EXIF from JPG and CR3: date, orientation, 160x120 thumbnail from JPG |
| Jackson | 3.3.1 (`tools.jackson`) | Writing and reading the plan file (JSON, tree API) |
| JUnit | 6.x | Tests |
| AssertJ | 3.x | Readable test assertions |

Deliberately without libraries:

- **CR3 previews (THMB 160x120 and PRVW 1620x1080).** CR3 is an ISO container (like MP4): boxes with a
  length + type header. A small reader of our own (`IsoBoxes`, `Cr3PreviewReader`) finds the THMB and
  PRVW boxes and cuts the ready JPG out of them. Only the beginning of the file is read, not the whole
  tens of MB.
- **Photo grid.** Our own grid of tiles in the E3 view, loaded in chunks in the background.
- **Checksums:** SHA-256 from the JDK. The bottleneck is reading from the card and writing to the
  network, not computing the checksum.
- **Logging:** `System.Logger` from the JDK.
- **Scaling JPG down to 1620 px:** `ImageIO` from the JDK (`JpegScaler`).

Build and distribution: Maven with the Maven Wrapper (`./mvnw`, Maven does not need to be installed),
`javafx-maven-plugin` for running (`./mvnw javafx:run`), `jlink` + `jpackage` for the tar.gz packages
(`packaging/build-ubuntu.sh` and `packaging/build-mac.sh`, see [distribution.md](distribution.md)),
GitHub Actions for tests and packages (`.github/workflows/build.yml`). The application runs from its
own Java runtime and does not need Java installed on the target computer.

## 5. How the application works

1. `BearlPhotoApp` starts JavaFX. In `start()` it creates the services (card scanner, preview readers,
   preview cache, plan store, per-system adapters), cleans old cache folders in the background (older
   than 7 days, 5 GB limit), sets the window icon and shows E1.
2. **Navigation.** One window with replaceable content. `Navigator` knows the allowed transitions
   between screens and passes state between them (card folder, photos, marks, plan exclusions, the
   "keep everything on the card" choice, target folder). E3, E4 and E5 stay in memory so that going back
   keeps their state.
3. **Screen = view + view model.** Views are built in Java code (no FXML), because it is easier to read
   and change in one place. View models call the use cases from `app`.
4. **Languages.** The interface is in Polish and English. Texts are in `ui/messages_pl.properties`
   and `ui/messages_en.properties` (the same keys and arguments in both, checked by a test).
   `Messages` holds the current `Language` as an observable property; the "PL | EN" switch in the
   header changes it while the program runs, and the choice is saved in the settings. On the first
   start the language follows the system (Polish for a Polish system, English otherwise).
   View models keep their texts in `LocalizedText` properties, which compose the text again when the
   language changes. `Navigator` rebuilds the current view (`Navigator.Screen`), while view models
   keep their state (marks, selection, progress). Errors shown to the user travel from `app` and
   `infra` as `UserText` (a text key with arguments, or plain text such as the output of a system
   command), and the view composes them in the current language. Messages that only go to the log
   stay in Polish.
5. **Background work.** `FxBackgroundTasks` runs work on virtual threads and returns results to the
   window thread through JavaFX `Task`. Thumbnails are read in chunks, the preview of the selected photo
   first, then its neighbours are prefetched.
6. **Preview cache.** Thumbnails and previews are stored in `/var/tmp/bearlphoto/<session>/` (on macOS
   `$TMPDIR/bearlphoto`). The key is the file name, size and modification time, so a changed file never
   gets an old preview. The same previews later become the thumbnails in the archive.
7. **Plan and execution.** `Plan` (plain logic) turns marks into a list of items; photos marked as
   ignored stay outside the plan. `CopyRun` copies with verification first, and only after the complete
   set of matching checksums does `DeleteRun` delete files from the card. A plan can be saved to a
   `.bearlplan` file (JSON) from E4, E7 or the report, and loaded from E1 or offered automatically
   when the chosen card folder contains exactly one plan file. If nothing has been done yet, loading
   returns to the E3 grid with the marks from the plan; otherwise it goes to E9 (resume).
8. **Card eject.** Only on the user's request (button in the report): `udisksctl unmount` on Ubuntu,
   `diskutil eject` on macOS.

## 6. Coding rules

- Code identifiers in English (classes, methods, packages), UI texts in Polish and English in the
  resource files `messages_pl.properties` and `messages_en.properties` (a new text gets a key in
  both), code comments in Polish, documentation (`*.md`) in English.
- The main package is `pl.bearl.photo`; the application name in code is "bearlphoto" (for example the
  `BearlPhotoApp` class, the `bearlphoto` cache folder), never "canonphoto".
- A class up to about 200 lines, a method up to about 30. Longer ones are split.
- `final` for fields, `record` for data, no public setters in `domain`.
- Comments explain "why", not "what". Every public class has a short description.
- Tests: every archiving rule has a test named as a sentence (for example
  `jpgWithoutRawCannotKeepRaw`). The deleting and verifying code also has tests for error cases
  (missing file, different checksum, interrupted copying).
- JavaFX pitfall: read-only wrappers (`FXCollections.unmodifiableObservableList/Set`) are kept in fields;
  a temporary wrapper's weak listener gets garbage-collected and the view stops updating.
- Formatting: default IntelliJ / Google Java Style.
- No test touches a real card or real photos. Automated tests use a "fake card" created in a temporary
  folder and synthetic images in `src/test/resources/samples`; real photos are never committed. Warnings
  that tests trigger on purpose are hidden from the build output
  (`src/test/resources/logging-test.properties`).
