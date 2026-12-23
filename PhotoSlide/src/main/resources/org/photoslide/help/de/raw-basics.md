# Wie RAW-Fotos entwickelt werden
Keywords: RAW, Rohdaten, NEF, CR2, RAF, DNG, X3F, Demosaicing, Grundlook, Farbraum, 16 Bit, LibRaw

Eine RAW-Datei enthält die Rohdaten des Sensors. Bevor ein Bild zu sehen ist, muss sie entwickelt werden. Das erledigt PhotoSlide in diesen Schritten:

1. **Dekodieren:** Aus den Sensordaten entstehen Farben. Den Weißabgleich liefert die Kamera.
2. **Grundeinstellung:** Belichtung, Tonkurve und Farbkorrektur aus dem Profil Ihrer Kamera.
3. **Ihre Bearbeitung:** Werkzeuge, Ausrichten und Zuschneiden.
4. **Ausgabe:** Umrechnung für Bildschirm, Druck oder Export.

Gerechnet wird durchgehend mit 16 Bit in einem sehr großen Farbraum. Deshalb lassen sich Schatten und Lichter viel weiter korrigieren als bei einem JPEG.

## Warum sieht das Foto anders aus als an der Kamera? {#different}

Der Bildschirm der Kamera zeigt ein JPEG, das die Kamera nach ihrem eigenen Geschmack entwickelt hat. PhotoSlide beginnt neutraler. Ist Ihnen der Start zu flau oder zu dunkel, ändern Sie ihn einmal für alle Fotos dieser Kamera: [RAW-Profile](help:raw-profiles).

## JPEG und andere Formate {#jpeg}

Sie sind schon entwickelt. Die RAW-Einstellungen wirken nicht auf sie, alle Werkzeuge des Editors aber schon.
