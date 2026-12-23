# RAW-Profile je Kamera
Keywords: RAW-Einstellungen, Decoder, Kameraprofil, Tonkurve, Grundbelichtung, Weißabgleich, Demosaicing, Lichter, Rauschreduzierung, Beispielbild

Ein RAW-Profil legt fest, wie Fotos einer Kamera entwickelt werden, bevor Sie sie bearbeiten. Sie finden die Profile unter {ui:mainView.edit}, {ui:mainView.preferences} ({key:Shortcut+P}). Wählen Sie links {ui:raw.treeRaw}.

![Die RAW-Einstellungen](shot:raw-settings)

1. {ui:rawSettingsLab.loadSampleImage}: öffnet eine RAW-Datei zum Ausprobieren.
2. **Links die Referenz,** rechts das Bild mit Ihren Einstellungen.
3. **Einstellungen:** Änderungen erscheinen nach einem Moment im rechten Bild.
4. {ui:rawSettingsLab.profiles}: ein Profil je Kamera. „Default“ gilt für alle übrigen.

## Profil für Ihre Kamera anlegen {#create}

1. {ui:rawSettingsLab.loadSampleImage} anklicken und ein typisches Foto öffnen.
2. Bei den Profilen auf {ui:rawSettingsLab.new} klicken. Der Name wird aus dem Foto übernommen; ändern Sie ihn nicht, sonst passt das Profil nicht zur Kamera.
3. Einstellungen ändern und die beiden Bilder vergleichen.
4. {ui:rawSettingsLab.saveIntoSelectedProfile} anklicken.

Das Profil gilt ab dann für alle RAW-Fotos dieser Kamera, auch für schon bearbeitete. Mit {ui:browserLighttable.reload} frischen Sie das angezeigte Foto auf.

## Die wichtigsten Einstellungen {#settings}

| Einstellung | Wirkung |
|---|---|
| Grundbelichtung | Helligkeit, mit der jedes Foto beginnt |
| {ui:raw.toneCurve} | {ui:rawlook.linear}, {ui:rawlook.medium} oder {ui:rawlook.strong} |
| {ui:raw.cameraWb} | übernimmt den Weißabgleich der Aufnahme; meist richtig |
| {ui:raw.quality} | Verfahren, mit dem Farben berechnet werden; AHD und DCB sind gute Werte |
| Lichter-Modus | wie ausgefressene helle Stellen behandelt werden |

Alle weiteren Einstellungen richten sich an Fachleute. Die Kürzel in Klammern sind die Namen in der Bibliothek LibRaw.

{ui:rawSettingsLab.reset} stellt die Ausgangswerte wieder her.

> **Tipp:** Für Farben, die genau stimmen sollen, [kalibrieren](help:raw-calibration) Sie das Profil mit einer Farbtafel.
