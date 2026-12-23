# Werkzeuge für Farbe
Keywords: Weißabgleich, Farbstich, Farbtemperatur, warm, kalt, Sättigung, Farbton, Dynamik, Tönung, Farbbalance, Pipette

## Weißabgleich {#white-balance}

{ui:tool.whiteBalance} nimmt den Farbstich des Lichts heraus.

1. Auf {ui:tools.pick} klicken.
2. Im Foto auf etwas klicken, das neutral grau oder weiß sein soll, zum Beispiel eine Hauswand oder ein Hemd.
3. Mit den Reglern nachstellen: {ui:browserMetadata.temperatureK} zwischen Blau und Gelb, {ui:browserMetadata.tint} zwischen Grün und Rosa.

Steht die Temperatur auf 5000 K, ändert sie nichts.

## Farbstich {#color-cast}

{ui:tool.colorCast} hat keine Regler. Nehmen Sie mit {ui:tools.pick} eine Stelle auf, die grau sein sollte. Ihr Farbstich wird abgezogen, am stärksten bei Stellen gleicher Helligkeit. Das hilft, wenn etwa nur die Schatten blau sind.

## Farbton / Sättigung {#hue-saturation}

| Regler in {ui:tool.hueSaturation} | Wirkung |
|---|---|
| {ui:tool.param.hue} | verschiebt alle Farben, zum Beispiel Grün nach Gelb |
| {ui:browserMetadata.saturation} | alle Farben kräftiger oder blasser; ganz links entsteht Grau |
| {ui:browserMetadata.vibrance} | verstärkt vor allem blasse Farben und schont Hauttöne |
| {ui:tool.param.luminosity} | Helligkeit |

## Farbbalance {#color-balance}

{ui:tool.colorBalance} verschiebt das Foto zu einer Farbe, die Sie im Farbkreis wählen. {ui:tool.param.midpoint} legt fest, bei welcher Helligkeit das am stärksten wirkt: niedrige Werte färben die Schatten, hohe die Lichter. So entsteht auch eine Tonung für Schwarzweißfotos.

> **Tipp:** Mit der [Auswahl nach Farbe](help:selections) ändern Sie nur eine Farbe, zum Beispiel das Blau des Himmels.
