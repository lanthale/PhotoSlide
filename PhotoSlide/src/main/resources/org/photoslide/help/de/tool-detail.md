# Schärfe, Rauschen, Unschärfe
Keywords: schärfen, Unscharf maskieren, entrauschen, Bildrauschen, ISO, Weichzeichner, Blur, Glanz, Details, Hochpass

Beurteilen Sie Schärfe und Rauschen immer in der Ansicht 1:1.

## Schärfen {#sharpen}

| Regler in {ui:tool.sharpen} | Wirkung |
|---|---|
| {ui:tool.param.amount} | wie kräftig Kanten betont werden |
| {ui:tool.param.radius} | wie breit; für feine Details um 1, für mehr Klarheit 30 und mehr |
| {ui:tool.param.threshold} | schützt glatte Flächen wie Himmel und Haut |

Geschärft wird nur die Helligkeit, daher entstehen keine Farbsäume.

## Hochpass-Schärfen {#hi-pass}

{ui:tool.hiPass} betont sehr feine Strukturen wie Fell oder Stoff. Schon kleine Werte der {ui:tool.param.gain} genügen.

## Rauschreduzierung {#noise}

{ui:tool.noiseReduction} glättet Rauschen, wie es bei hohen ISO-Werten entsteht, und erhält die Kanten. {ui:tool.param.colorNoise} entfernt bunte Flecken und kostet kaum Details. {ui:tool.param.grainNoise} glättet auch die Helligkeit; setzen Sie es sparsam ein, sonst wirkt das Foto wächsern.

## Gaußscher Weichzeichner {#blur}

{ui:tool.gaussianBlur} macht das Foto unscharf. Sinnvoll ist das mit einem [Bereich](help:selections), etwa für einen ruhigen Hintergrund, oder mit wenig Deckkraft und dem Modus {ui:blend.SCREEN} für einen weichen Schimmer.

> **Tipp:** Reduzieren Sie zuerst das Rauschen und schärfen Sie danach. Sonst wird das Rauschen mitgeschärft.
