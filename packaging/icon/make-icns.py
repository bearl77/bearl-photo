#!/usr/bin/env python3
"""Składa plik .icns (ikona macOS) z gotowych plików PNG, bez narzędzi Apple.

Użycie: make-icns.py <katalog z icon-<rozmiar>.png> <wynik.icns>
Potrzebne rozmiary: 16, 32, 64, 128, 256, 512, 1024.
"""
import struct
import sys
from pathlib import Path

# Typ bloku .icns -> rozmiar PNG w pikselach (warianty @2x dla ekranów Retina).
TYPES = [
    ("icp4", 16), ("icp5", 32), ("icp6", 64), ("ic07", 128), ("ic08", 256),
    ("ic09", 512), ("ic10", 1024), ("ic11", 32), ("ic12", 64), ("ic13", 256), ("ic14", 512),
]


def main(source: Path, target: Path) -> None:
    blocks = b""
    for kind, size in TYPES:
        data = (source / f"icon-{size}.png").read_bytes()
        blocks += kind.encode("ascii") + struct.pack(">I", len(data) + 8) + data
    target.write_bytes(b"icns" + struct.pack(">I", len(blocks) + 8) + blocks)


if __name__ == "__main__":
    if len(sys.argv) != 3:
        sys.exit(__doc__)
    main(Path(sys.argv[1]), Path(sys.argv[2]))
