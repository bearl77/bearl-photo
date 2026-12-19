#!/usr/bin/env bash
# Buduje paczkę dystrybucyjną Bearl Photo dla Ubuntu (Linux x64):
#   target/dist/bearlphoto-<wersja>-linux-x64.tar.gz
#
# Paczka zawiera własne środowisko Java (jlink) z JavaFX, więc na docelowym
# komputerze nie trzeba instalować Javy ani Mavena.
#
# Wymagania do budowania: JDK 25 z narzędziami jlink i jpackage (oraz katalogiem jmods).
# Użycie: packaging/build-ubuntu.sh [--skip-tests]
# Odpowiednik dla macOS: packaging/build-mac.sh
set -euo pipefail

cd "$(dirname "$0")/.."
ROOT=$(pwd)

SKIP_TESTS=false
for arg in "$@"; do
    case "$arg" in
        --skip-tests) SKIP_TESTS=true ;;
        -h|--help) sed -n '2,10p' "$0"; exit 0 ;;
        *) echo "Nieznana opcja: $arg" >&2; exit 2 ;;
    esac
done

if [[ -n "${JAVA_HOME:-}" ]]; then
    JDK="$JAVA_HOME"
else
    JDK=$(dirname "$(dirname "$(readlink -f "$(command -v javac)")")")
fi
for tool in jlink jpackage; do
    if [[ ! -x "$JDK/bin/$tool" ]]; then
        echo "Brak $tool w $JDK. Ustaw JAVA_HOME na JDK 25." >&2
        exit 1
    fi
done
export JAVA_HOME="$JDK"

NAME=bearlphoto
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

# JavaFX (moduły z modułem natywnym dla Linuksa) idzie do środowiska Java,
# reszta (aplikacja i biblioteki bez module-info) obok jako moduły aplikacji.
for jar in "$WORK"/deps/*.jar; do
    case "$(basename "$jar")" in
        javafx-*-linux.jar) cp "$jar" "$WORK/fx/" ;;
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
"$JDK/bin/jpackage" --type app-image --name "$NAME" --app-version "$VERSION" \
    --vendor "Bearl" --description "Bearl Photo" \
    --icon src/main/resources/pl/bearl/photo/ui/icons/bearlphoto-256.png \
    --runtime-image "$WORK/runtime" --module-path "$WORK/app" --module "$MAIN" \
    --java-options "--enable-native-access=javafx.graphics" \
    --dest "$WORK/image"

# Skrypty skrótu i instrukcja w głównym katalogu programu, obok bin/ i lib/.
cp packaging/linux/install-menu-entry.sh packaging/linux/uninstall-menu-entry.sh \
   packaging/linux/README.txt "$WORK/image/$NAME/"

ARCHIVE="$DIST/$NAME-$VERSION-linux-x64.tar.gz"
tar -C "$WORK/image" -czf "$ARCHIVE" "$NAME"
echo "==> Gotowe: $ROOT/$ARCHIVE ($(du -h "$ARCHIVE" | cut -f1))"
