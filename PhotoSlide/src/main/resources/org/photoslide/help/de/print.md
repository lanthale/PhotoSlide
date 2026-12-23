# Drucken und Farbprofile
Keywords: Drucker, Papier, Papierformat, ICC, Farbmanagement, randlos, Größe, PPI, Ausdruck, mehrere Fotos

![Der Druckdialog](shot:print)

1. **Drucker und Papier.**
2. **Größe und Position** des Fotos auf dem Blatt.
3. {ui:printDialog.resolution}: rot, wenn das Foto für diese Größe zu wenig Bildpunkte hat.
4. {ui:printDialog.colorProfile}
5. **Vorschau** des Blatts.

## Ein Foto je Seite {#single}

1. Die Fotos auf dem Leuchttisch auswählen und auf {ui:mainView.print} klicken.
2. Drucker, Papier und Ausrichtung wählen.
3. Breite oder Höhe eingeben; die andere Seite wird angepasst. {ui:printDialog.fitPage} füllt das Blatt, ein zweiter Klick stellt die vorige Größe wieder her.
4. Soll das Foto nicht in der Mitte sitzen, {ui:printDialog.centered} ausschalten und die Position eingeben.

Jedes ausgewählte Foto wird auf ein eigenes Blatt gedruckt.

## Mehrere auf einer Seite {#multi}

{ui:printDialog.copiesPerPage} setzt bis zu 6 Bilder auf ein Blatt. Größe und Position lassen sich dann nicht einstellen. Für eine freie Anordnung erstellen Sie eine [Collage](help:collage-create).

## Auflösung {#resolution}

Ab 200 PPI wirkt ein Druck scharf, 300 PPI sind sehr gut. Darunter drucken Sie besser kleiner. Große Poster betrachtet man von weiter weg, dort genügt weniger.

## Druckerprofil {#profile}

Mit einem ICC-Profil für Ihren Drucker und Ihr Papier stimmen die Farben genauer:

1. {ui:printDialog.chooseProfile} anklicken und die Datei auswählen.
2. **Im Druckertreiber das Farbmanagement ausschalten.** Sonst werden die Farben zweimal umgerechnet.
3. {ui:printDialog.intentPerceptual} für Fotos mit kräftigen Farben wählen, {ui:printDialog.intentRelative}, wenn Farben möglichst genau bleiben sollen.

Das Profil gilt für ein Foto je Seite. Im Editor zeigt der [Softproof](help:softproof) das Ergebnis vorab.
