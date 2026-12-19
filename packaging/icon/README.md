# Application icon

Source: `bearlphoto.svg` (the camera from the application header on the accent colour `#1d4ed8`).
`bearlphoto-mac.svg` is the same icon with the margin required by the macOS icon grid.

Derived files:

- `src/main/resources/pl/bearl/photo/ui/icons/bearlphoto-<size>.png`: the window icon; the 256 px
  version is also the Ubuntu package icon (`packaging/build-ubuntu.sh`),
- `bearlphoto.icns`: the macOS application icon (`packaging/build-mac.sh`).

Regenerating after changing the SVG (`rsvg-convert` is in the `librsvg2-bin` package):

```bash
for s in 16 24 32 48 64 128 256; do
    rsvg-convert -w $s -h $s packaging/icon/bearlphoto.svg \
        -o src/main/resources/pl/bearl/photo/ui/icons/bearlphoto-$s.png
done

mkdir -p /tmp/icns
for s in 16 32 64 128 256 512 1024; do
    rsvg-convert -w $s -h $s packaging/icon/bearlphoto-mac.svg -o /tmp/icns/icon-$s.png
done
packaging/icon/make-icns.py /tmp/icns packaging/icon/bearlphoto.icns
```
