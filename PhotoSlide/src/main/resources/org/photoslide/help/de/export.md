# Fotos exportieren
Keywords: speichern unter, JPG, PNG, TIFF, Qualität, Größe, verkleinern, Auflösung, PPI, Dateiname, umwandeln, konvertieren, Web

Beim Exportieren entstehen neue Dateien mit allen Bearbeitungen, dem Zuschnitt und der Drehung. Die Originale bleiben, wie sie sind.

![Der Export-Dialog](shot:export)

1. **Name und Ziel:** Benennung der Dateien und Zielordner.
2. **Format, Qualität und Größe.**
3. **Welche Fotos** und welche Metadaten.
4. **Ersetzen:** Stichwörter, Titel und Ort nur für die exportierten Dateien angeben.

## Schritt für Schritt {#steps}

1. Das Ereignis öffnen. Sollen nur bestimmte Fotos exportiert werden, diese auswählen.
2. Auf {ui:mainView.export} klicken.
3. Zielordner, Format und Größe wählen.
4. Für die ausgewählten Fotos {ui:exportDialog.exportOnlySelected} ankreuzen.
5. Den Export starten. Der Fortschritt steht unten im Hauptfenster.

## Dateinamen {#names}

| {ui:exportDialog.filesequence} | Ergebnis |
|---|---|
| {ui:export.seq.title} | Name des Ereignisses und laufende Nummer |
| {ui:export.seq.original} | bisheriger Name und laufende Nummer |
| {ui:export.seq.custom} | eigener Text und laufende Nummer |

Die Nummern folgen der {ui:exportDialog.sorting}: nach Aufnahmezeit oder wie auf dem Leuchttisch.

## Format und Qualität {#format}

- **JPG:** für Web, E-Mail und Fotolabor. Qualität 90 bis 95 ist ein guter Wert.
- **PNG:** ohne Verlust, größere Dateien. Der Regler bestimmt nur, wie stark komprimiert wird.
- **TIFF:** ohne Verlust, für die Weiterverarbeitung und den Druck.

## Größe {#size}

| {ui:exportDialog.size} | Ergebnis |
|---|---|
| {ui:export.size.original} | alle Bildpunkte |
| {ui:export.size.longEdge} | die längere Seite bekommt diese Länge, zum Beispiel 2048 für das Web |
| {ui:export.size.fit} | passt in dieses Rechteck |

Die Auflösung in PPI ändert nur die Angabe in der Datei, nicht die Anzahl der Bildpunkte. PhotoSlide merkt sich Größe und Auflösung.

## Metadaten {#metadata}

{ui:exportDialog.exportBasicMetadata} schreibt unter anderem Titel, Stichwörter und Ort in die Dateien, {ui:exportDialog.exportCompleteMetaData} auch alle Angaben der Kamera. Lassen Sie beides weg, wenn Sie Fotos veröffentlichen und den Aufnahmeort nicht verraten möchten.

> **Tipp:** Gibt es im Zielordner schon Dateien mit diesen Namen, kreuzen Sie {ui:exportDialog.overwriteExistingFiles} an oder wählen Sie einen leeren Ordner. Sonst fehlen Fotos.
