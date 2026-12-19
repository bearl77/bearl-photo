#!/usr/bin/env bash
# Dodaje Bearl Photo do menu aplikacji bieżącego użytkownika.
# Skrót wskazuje na ten katalog, więc po przeniesieniu katalogu uruchom skrypt ponownie.
set -euo pipefail

HERE=$(dirname "$(readlink -f "$0")")
APP_DIR=$HERE
while [[ ! -x "$APP_DIR/bin/bearlphoto" && "$APP_DIR" != "/" ]]; do
    APP_DIR=$(dirname "$APP_DIR")
done
if [[ ! -x "$APP_DIR/bin/bearlphoto" ]]; then
    echo "Nie znaleziono bin/bearlphoto obok skryptu." >&2
    exit 1
fi

APPS="${XDG_DATA_HOME:-$HOME/.local/share}/applications"
mkdir -p "$APPS"
DESKTOP="$APPS/bearlphoto.desktop"
cat > "$DESKTOP" <<DESKTOP_ENTRY
[Desktop Entry]
Type=Application
Name=Bearl Photo
Comment=Zgrywanie zdjęć z kart aparatów do archiwum
Exec="$APP_DIR/bin/bearlphoto"
Icon=$APP_DIR/lib/bearlphoto.png
Terminal=false
Categories=Graphics;Photography;
StartupWMClass=pl.bearl.photo.BearlPhotoApp
DESKTOP_ENTRY
chmod 644 "$DESKTOP"
command -v update-desktop-database >/dev/null && update-desktop-database "$APPS" >/dev/null 2>&1 || true
echo "Dodano skrót: $DESKTOP"
