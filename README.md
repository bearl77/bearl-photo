# Bearl Photo

A desktop application for safely moving photos (CR3 and JPG) from camera memory cards into a
structured archive. It lets you review the photos on the card, mark the failed ones for deletion,
decide which photos keep their RAW file, and prepare an archiving plan. Files are copied into
`minis` (small previews), `RAW` and `JPG` subfolders, and they are removed from the card only after
the checksums of the copies have been verified.

The application was built for the Canon R5 Mark II and R7 cameras (CR3+JPG pairs), but it works
with any card that uses the `DCIM/…` layout.

The user interface is in Polish and English, switchable while the program runs ("PL | EN" in the
header). Code identifiers are in English; code comments are in Polish.

## Features

- detection of memory cards and `DCIM` folders, a thumbnail grid with previews read from CR3 files,
- marking photos (delete, keep RAW, ignore), multi-selection, filters, undo and redo,
- a large preview with 100% zoom,
- an archiving plan with a preview, saved to a `.bearlplan` file so interrupted work can be resumed,
- copying with SHA-256 verification, a report, and deletion from the card of verified files only.

## Download

Ready-to-use packages for Ubuntu and macOS are available under [Releases](../../releases). They include
their own Java runtime, so nothing else needs to be installed. Installation guide:
[docs/distribution.md](docs/distribution.md).

## Running from source

Requires Java 25 (JDK). Maven does not need to be installed: the `mvnw` script downloads it.

```bash
./mvnw test          # tests
./mvnw javafx:run    # run the application
```

Building packages: `packaging/build-ubuntu.sh` (Ubuntu) and `packaging/build-mac.sh` (macOS), see
[docs/distribution.md](docs/distribution.md). Architecture and project rules:
[docs/principles-and-architecture.md](docs/principles-and-architecture.md).

## License

Code: MIT License, see [LICENSE](LICENSE).

Libraries and resources bundled with the application have their own licenses:

| Component | License |
|---|---|
| OpenJDK (runtime in the packages) | GPL v2 with Classpath Exception |
| OpenJFX (JavaFX) | GPL v2 with Classpath Exception |
| metadata-extractor | Apache 2.0 |
| XMPCore (Adobe) | BSD |
| Jackson | Apache 2.0 |
| Inter font | SIL Open Font License 1.1 (`src/main/resources/pl/bearl/photo/ui/fonts/Inter-LICENSE.txt`) |

## Disclaimer

This project is not affiliated with or endorsed by Canon Inc. Canon, EOS and camera model names are
trademarks of Canon Inc., used here only to describe the supported files.

The application deletes files from memory cards. Although it does so only after verifying the copies,
you use it at your own risk (see [LICENSE](LICENSE)).
