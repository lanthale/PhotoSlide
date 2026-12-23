# Exporting photos
Keywords: save as, JPG, PNG, TIFF, quality, size, resize, reduce, resolution, PPI, file name, convert, web

Exporting creates new files with all edits, the crop and the rotation. The originals stay as they are.

![The export dialog](shot:export)

1. **Name and target:** how the files are named and where they go.
2. **Format, quality and size.**
3. **Which photos** and which metadata.
4. **Replace:** set keywords, title and place for the exported files only.

## Step by step {#steps}

1. Open the event. If only certain photos should be exported, select them.
2. Click {ui:mainView.export}.
3. Choose target folder, format and size.
4. For the selected photos, tick {ui:exportDialog.exportOnlySelected}.
5. Start the export. The progress is shown at the bottom of the main window.

## File names {#names}

| {ui:exportDialog.filesequence} | Result |
|---|---|
| {ui:export.seq.title} | name of the event and a running number |
| {ui:export.seq.original} | the present name and a running number |
| {ui:export.seq.custom} | your own text and a running number |

The numbers follow the {ui:exportDialog.sorting}: by record time or as on the lighttable.

## Format and quality {#format}

- **JPG:** for web, e-mail and photo lab. A quality of 90 to 95 is a good value.
- **PNG:** lossless, larger files. The slider only sets how strongly the file is compressed.
- **TIFF:** lossless, for further editing and printing.

## Size {#size}

| {ui:exportDialog.size} | Result |
|---|---|
| {ui:export.size.original} | all pixels |
| {ui:export.size.longEdge} | the longer side gets this length, for example 2048 for the web |
| {ui:export.size.fit} | fits into this rectangle |

The resolution in PPI only changes the entry in the file, not the number of pixels. PhotoSlide remembers size and resolution.

## Metadata {#metadata}

{ui:exportDialog.exportBasicMetadata} writes title, keywords and place, among others, into the files, {ui:exportDialog.exportCompleteMetaData} also everything the camera recorded. Leave out both if you publish photos and do not want to reveal where they were taken.

> **Tip:** If the target folder already has files with these names, tick {ui:exportDialog.overwriteExistingFiles} or choose an empty folder. Otherwise photos will be missing.
