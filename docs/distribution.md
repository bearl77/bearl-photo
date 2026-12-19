# Distribution: packages for Ubuntu and macOS

Bearl Photo is distributed as a single `tar.gz` archive per operating system. The archive contains the
ready-to-run application together with its own Java runtime and JavaFX, so nothing (Java, Maven or
anything else) needs to be installed on the computer where the application runs. Administrator rights
are not needed either.

| System | Script | Output |
|---|---|---|
| Ubuntu (x64) | `packaging/build-ubuntu.sh` | `target/dist/bearlphoto-<version>-linux-x64.tar.gz` |
| macOS (Apple Silicon or Intel) | `packaging/build-mac.sh` | `target/dist/bearlphoto-<version>-mac-<arm64\|x64>.tar.gz` |

A package is built on the system it is meant for (jpackage cannot build for other systems).
A macOS package runs on the same processor type as the Mac it was built on.

Both scripts do the same:

1. Build the application with Maven (`./mvnw`, including tests) and copy its libraries.
2. `jlink` creates a trimmed Java runtime with only the required modules (JDK and JavaFX).
3. `jpackage --type app-image` assembles the application with its launcher.
4. Pack the result into a `tar.gz`.

The `--skip-tests` option skips the tests (faster).

## Ubuntu

### Building

Requires JDK 25 with `jlink` and `jpackage`; on Ubuntu the `openjdk-25-jdk` package is enough.

```bash
packaging/build-ubuntu.sh
```

If several Java versions are installed, point to JDK 25 with `JAVA_HOME`, for example
`JAVA_HOME=/usr/lib/jvm/java-25-openjdk-amd64 packaging/build-ubuntu.sh`.

Size: about 37 MB for the archive, about 108 MB unpacked. The Java runtime comes from the JDK used for
the build, so the package is safest to run on the same or a newer Ubuntu version than the one it was
built on.

### Installation

Choose a location, for example `~/Programy`, and unpack:

```bash
mkdir -p ~/Programy
tar -C ~/Programy -xzf bearlphoto-0.1.0-linux-x64.tar.gz
```

Run:

```bash
~/Programy/bearlphoto/bin/bearlphoto
```

Application menu entry (optional, for the current user only):

```bash
~/Programy/bearlphoto/install-menu-entry.sh
```

The entry is written to `~/.local/share/applications/bearlphoto.desktop` and points to the folder the
script was run from. After moving the application folder, run the script again.

### Updating

Remove the old folder and unpack the new version in the same place:

```bash
rm -rf ~/Programy/bearlphoto
tar -C ~/Programy -xzf bearlphoto-0.2.0-linux-x64.tar.gz
```

The menu entry keeps working as long as the path stays the same.

### Removing

```bash
~/Programy/bearlphoto/uninstall-menu-entry.sh
rm -rf ~/Programy/bearlphoto
```

## macOS

### Building

Requires JDK 25 for macOS (for example Temurin from adoptium.net, or `brew install openjdk@25`) and the
Xcode Command Line Tools (`xcode-select --install`, they provide `codesign`). The script finds JDK 25 by
itself (`/usr/libexec/java_home -v 25`); it can also be set with `JAVA_HOME`.

```bash
packaging/build-mac.sh          # tar.gz package
packaging/build-mac.sh --dmg    # additionally a .dmg disk image
```

The script gives the application an ad hoc signature (no Apple Developer account). A Mac with an Apple
Silicon processor requires at least such a signature. It is enough when the package is built on the same
Mac or copied to another Mac without downloading it from the internet (for example from a USB drive).

### Installation

Unpack the archive (double-click it in Finder, or `tar -xzf bearlphoto-0.1.0-mac-arm64.tar.gz`) and drag
`Bearl Photo.app` to the Applications folder. The application starts from Launchpad or Finder like any
other application.

If the package reached the Mac by downloading it from the internet (browser, e-mail), macOS blocks the
first launch, because the application is not notarized by Apple. Open System Settings → Privacy &
Security and click "Open Anyway", or remove the quarantine flag:
`xattr -dr com.apple.quarantine "/Applications/Bearl Photo.app"`.

### Updating and removing

Updating: replace `Bearl Photo.app` in the Applications folder with the new version.
Removing: move `Bearl Photo.app` to the Trash.

## Application settings

Settings (recent folders, archive folder) are stored outside the application folder, in the user's
Java preferences, so they survive updates:

- Ubuntu: `~/.java/.userPrefs/pl/bearl/photo`,
- macOS: `~/Library/Preferences/com.apple.java.util.prefs.plist`.

Plan files (`.bearlplan`) stay wherever they were saved.
