# Farben einer Kamera kalibrieren
Keywords: ColorChecker, Farbtafel, Farbmatrix, Farbschattierung, Sigma, Foveon, Reproduktion, farbtreu

## Mit einer Farbtafel {#colorchecker}

Sie brauchen einen ColorChecker mit 24 Feldern, gleichmäßig beleuchtet und als RAW fotografiert.

1. Unter {ui:mainView.preferences} dieses Foto mit {ui:rawSettingsLab.loadSampleImage} öffnen.
2. Das Profil der Kamera auswählen oder anlegen.
3. Auf {ui:raw.calibrateCC} klicken.
4. Im **rechten** Bild die Mitten der vier Eckfelder anklicken. Die Reihenfolge ist egal.
5. Das Profil speichern.

PhotoSlide nennt den Farbfehler vorher und nachher. Ein Wert unter 5 ist sehr gut. {ui:raw.useColorMatrix} schaltet die Korrektur ein und aus.

Wird die Farbtafel nicht gefunden, treffen die Klicks die Mitten der Eckfelder nicht genau genug.

## Farbverlauf zu den Rändern {#shading}

Manche Sigma-Kameras zeigen zu den Bildrändern hin einen Farbstich. PhotoSlide kann ihn aus Ihren eigenen Fotos berechnen:

1. Mindestens 5 X3F-Dateien dieser Kamera in einen Ordner legen und eine davon als Beispielbild öffnen.
2. Auf {ui:raw.calibrateShading} klicken.
3. Das Ergebnis mit dem Regler für die Stärke anpassen und das Profil speichern.
