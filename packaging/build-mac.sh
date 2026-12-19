#!/usr/bin/env bash
# Buduje paczkę dystrybucyjną Bearl Photo dla macOS:
#   target/dist/bearlphoto-<wersja>-mac-<arm64|x64>.tar.gz   (w środku „Bearl Photo.app”)
#   target/dist/Bearl Photo-<wersja>.dmg                     (tylko z opcją --dmg)
#
# Paczka zawiera własne środowisko Java (jlink) z JavaFX, więc na docelowym
# Macu nie trzeba instalować Javy ani Mavena. Paczka działa na Macach z takim
# procesorem jak ten, na którym ją zbudowano (Apple Silicon albo Intel).
#
# Wymagania do budowania: JDK 25 dla macOS z narzędziami jlink i jpackage.
# Użycie: packaging/build-mac.sh [--skip-tests] [--dmg]
# Odpowiednik dla Ubuntu: packaging/build-ubuntu.sh
#
# Skrypt działa w bashu 3.2 dostarczanym z macOS.
set -euo pipefail

cd "$(dirname "$0")/.."
ROOT=$(pwd)

SKIP_TESTS=false
MAKE_DMG=false
for arg in "$@"; do
    case "$arg" in
        --skip-tests) SKIP_TESTS=true ;;
        --dmg) MAKE_DMG=true ;;
        -h|--help) sed -n '2,15p' "$0"; exit 0 ;;
        *) echo "Nieznana opcja: $arg" >&2; exit 2 ;;
    esac
done

if [ "$(uname -s)" != "Darwin" ]; then
    echo "Ten skrypt buduje paczkę dla macOS i działa tylko na Macu. Na Ubuntu: packaging/build-ubuntu.sh" >&2
    exit 1
fi

if [ -n "${JAVA_HOME:-}" ]; then
    JDK="$JAVA_HOME"
else
    JDK=$(/usr/libexec/java_home -v 25 2>/dev/null || true)
fi
for tool in jlink jpackage; do
    if [ -z "$JDK" ] || [ ! -x "$JDK/bin/$tool" ]; then
        echo "Brak $tool w JDK 25 (${JDK:-nie znaleziono}). Zainstaluj JDK 25 albo ustaw JAVA_HOME." >&2
        exit 1
    fi
done
export JAVA_HOME="$JDK"

case "$(uname -m)" in
    arm64) ARCH=arm64 ;;
    x86_64) ARCH=x64 ;;
    *) ARCH=$(uname -m) ;;
esac

NAME=bearlphoto
APP_NAME="Bearl Photo"
# Wersja z pom.xml bez „-SNAPSHOT” (jpackage przyjmuje tylko liczby).
VERSION=$(sed -n 's:.*<version>\([0-9][0-9.]*\)\(-SNAPSHOT\)\{0,1\}</version>.*:\1:p' pom.xml | head -1)
MAIN=$(sed -n 's:.*<main.class>\(.*\)</main.class>.*:\1:p' pom.xml)
# Moduły JDK potrzebne aplikacji (sprawdzone narzędziem jdeps) i JavaFX.
MODULES=java.base,java.desktop,java.prefs,java.sql,java.logging,jdk.unsupported,javafx.controls

WORK=target/package
DIST=target/dist
rm -rf "$WORK" "$DIST"
mkdir -p "$WORK/fx" "$WORK/app" "$DIST"

echo "==> Budowanie aplikacji (Maven)"
if $SKIP_TESTS; then
    ./mvnw -B -q package -DskipTests
else
    ./mvnw -B -q package
fi
./mvnw -B -q dependency:copy-dependencies -DincludeScope=runtime -DoutputDirectory="$WORK/deps"

# JavaFX (moduły z kodem natywnym dla macOS: -mac.jar lub -mac-aarch64.jar) idzie
# do środowiska Java, reszta (aplikacja i biblioteki bez module-info) obok jako moduły aplikacji.
for jar in "$WORK"/deps/*.jar; do
    case "$(basename "$jar")" in
        javafx-*-mac.jar|javafx-*-mac-aarch64.jar) cp "$jar" "$WORK/fx/" ;;
        javafx-*) ;; # puste jary bez platformy
        *) cp "$jar" "$WORK/app/" ;;
    esac
done
cp target/"$NAME"-*.jar "$WORK/app/"

echo "==> Tworzenie środowiska Java (jlink)"
"$JDK/bin/jlink" --module-path "$WORK/fx" --add-modules "$MODULES" \
    --strip-debug --no-header-files --no-man-pages --strip-native-commands \
    --output "$WORK/runtime"

echo "==> Składanie aplikacji (jpackage)"
"$JDK/bin/jpackage" --type app-image --name "$APP_NAME" --app-version "$VERSION" \
    --vendor "Bearl" --description "Bearl Photo" \
    --icon packaging/icon/bearlphoto.icns \
    --mac-package-identifier pl.bearl.photo --mac-package-name "$APP_NAME" \
    --runtime-image "$WORK/runtime" --module-path "$WORK/app" --module "$MAIN" \
    --java-options "--enable-native-access=javafx.graphics" \
    --dest "$WORK/image"

APP="$WORK/image/$APP_NAME.app"
# Podpis ad hoc (bez konta Apple): Mac z procesorem Apple Silicon nie uruchomi
# aplikacji bez żadnego podpisu. Wystarcza do używania na komputerach, na które
# paczka nie trafia przez pobranie z internetu.
echo "==> Podpis ad hoc"
codesign --force --deep --sign - "$APP"
codesign --verify --deep --strict "$APP"

ARCHIVE="$DIST/$NAME-$VERSION-mac-$ARCH.tar.gz"
tar -C "$WORK/image" -czf "$ARCHIVE" "$APP_NAME.app"
echo "==> Gotowe: $ROOT/$ARCHIVE ($(du -h "$ARCHIVE" | cut -f1))"

if $MAKE_DMG; then
    echo "==> Obraz dysku (jpackage --type dmg)"
    "$JDK/bin/jpackage" --type dmg --app-image "$APP" --name "$APP_NAME" --app-version "$VERSION" \
        --dest "$DIST"
    echo "==> Gotowe: $ROOT/$DIST/$APP_NAME-$VERSION.dmg"
fi
