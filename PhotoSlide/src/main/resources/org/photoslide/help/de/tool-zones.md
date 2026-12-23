# Werkzeug Zonen
Keywords: Tonwerte, Helligkeit, Gradation, Gradationskurve, Kurve, Tiefen, Schatten, Lichter, Kontrast, Zonensystem

Das Werkzeug {ui:tool.zones} teilt die Helligkeit des Fotos in 16 Stufen, von Schwarz links bis Weiß rechts. Jede Stufe lässt sich einzeln heller oder dunkler machen. Damit hellen Sie zum Beispiel die Schatten auf, ohne den Himmel zu verändern.

![Das Werkzeug Zonen und der Reiter Zonen](shot:tool-zones)

1. **Zonen:** 16 Spalten in der Helligkeit, die sie im Ergebnis haben. Die orange Linie ist die Tonwertkurve.
2. **Große orange Punkte:** Zonen, die Sie verschoben haben. Sie halten die Kurve fest.
3. Reiter {ui:editorTools.zoneFinder}: zeigt, welche Stellen des Fotos zu welcher Zone gehören.

## Zonen verschieben {#move}

1. In der Leiste rechts {ui:tools.addTool} und dann {ui:tool.zones} wählen.
2. Eine Spalte nach oben ziehen, um diese Helligkeit aufzuhellen, nach unten, um sie abzudunkeln.
3. Die benachbarten Zonen folgen in einer weichen Kurve. Soll ein Bereich bleiben, wie er ist, halten Sie ihn mit einem Klick auf seine Linie fest.

Ein Doppelklick oder Rechtsklick gibt eine Zone wieder frei. Eine Zone kann nicht heller werden als die nächste festgehaltene Zone rechts von ihr und nicht dunkler als die links von ihr.

## Die richtige Zone finden {#find}

Öffnen Sie oben den Reiter {ui:editorTools.zoneFinder} und zeigen Sie mit der Maus auf eine Stelle im Foto oder auf eine Spalte des Werkzeugs. Alle Stellen dieser Zone erscheinen gelb.

## Luminanz oder RGB {#mode}

| {ui:tool.param.applyTo} | Wirkung |
|---|---|
| {ui:tool.param.luminosity} | ändert nur die Helligkeit, die Farben bleiben |
| RGB | wirkt auf Rot, Grün und Blau einzeln; mehr Kontrast macht auch die Farben kräftiger |

> **Tipp:** Das Werkzeug kann auch nur auf einen Teil des Fotos wirken. Zeichnen Sie dazu einen Bereich mit den Auswahlwerkzeugen der Editorleiste.
