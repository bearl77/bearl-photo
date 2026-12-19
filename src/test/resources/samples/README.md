# Test files

Synthetic images generated for tests (no real photos):

| File | Content |
| --- | --- |
| `with-exif-thumbnail.jpg` | 1800×1200 JPG with a 160×120 EXIF thumbnail (red rectangle with black stripes), Make=Canon |
| `expected-exif-thumbnail.jpg` | The same thumbnail as a separate file, for byte-by-byte comparison |
| `without-thumbnail.jpg` | The same 1800×1200 JPG without EXIF |
| `rotated-90cw.jpg` | 600×400 JPG with Orientation=6 (rotated 90° clockwise) and an EXIF thumbnail; white rectangle in the top-left corner of the pixels |

Generated with ImageMagick and exiftool:
`exiftool "-ThumbnailImage<=expected-exif-thumbnail.jpg" -Make=Canon with-exif-thumbnail.jpg`.
