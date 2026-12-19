#!/usr/bin/env bash
# Usuwa skrót Bearl Photo z menu aplikacji bieżącego użytkownika.
# Katalogu programu ani ustawień nie rusza.
set -euo pipefail

APPS="${XDG_DATA_HOME:-$HOME/.local/share}/applications"
DESKTOP="$APPS/bearlphoto.desktop"
if [[ -f "$DESKTOP" ]]; then
    rm -f "$DESKTOP"
    command -v update-desktop-database >/dev/null && update-desktop-database "$APPS" >/dev/null 2>&1 || true
    echo "Usunięto skrót: $DESKTOP"
else
    echo "Skrótu nie było: $DESKTOP"
fi
