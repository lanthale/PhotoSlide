# Where your edits are stored
Keywords: XMP, sidecar, original, save, backup, lossless, non-destructive, companion file, move

PhotoSlide never changes the picture data of your photos. An edit is a list of steps that is applied to the original for viewing, printing and exporting. There is no save button: changes are saved by themselves.

| What | Where it is stored |
|---|---|
| tools, crop, rotation, stars, deletion mark, stacks | in a small file next to the photo (sidecar), for example IMG_0001.xmp |
| caption, keywords, GPS of JPEG, PNG and TIFF | in the photo itself (only the metadata) |
| caption, keywords, GPS of RAW, HEIF and videos | in the .xmp file next to the photo |
| names of faces | in the .xmp file next to the photo |
| collages, slideshows, your own styles, bookmarks, RAW profiles | in the data folder of PhotoSlide |

## Copying and backing up photos {#backup}

- If you copy photos outside PhotoSlide, take the .xmp files along. Without them the edits are missing.
- When you copy or drag photos in PhotoSlide, they go along by themselves.
- For a backup it is enough to back up the whole folder.

## Back to the original {#reset}

The menu item {ui:mainView.mediafile}, {ui:mainView.wipeAllEdits} removes all edits of the selected photo. Take single steps back with the [history](help:history).

> **Tip:** To pass on an edited photo, use [Export](help:export). Other programs show the original otherwise.
