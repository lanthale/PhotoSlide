# Werkzeuge für Licht und Kontrast
Keywords: Belichtung, heller, dunkler, aufhellen, abdunkeln, Kontrast, Helligkeit, Schatten, Gegenlicht, HDR, Tonemapping, Relight

## Belichtung {#exposure}

{ui:tool.exposure} macht das Foto heller oder dunkler wie eine andere Blende an der Kamera: +1 verdoppelt das Licht, −1 halbiert es. Der Regler reicht von −5 bis +5.

{ui:tool.param.protectHighlights} lässt helle Stellen weich auslaufen, statt sie weiß werden zu lassen.

## Kontrast / Helligkeit {#contrast}

{ui:tool.gain} ändert den Unterschied zwischen hellen und dunklen Stellen und die Grundhelligkeit. Gezielter arbeiten Sie mit dem [Werkzeug Zonen](help:tool-zones).

## Neu ausleuchten {#relight}

{ui:tool.relight} hellt dunkle Stellen auf und hält helle zurück, ohne dass das Foto flach wirkt. Es hilft bei Gegenlicht und dunklen Innenräumen.

![Das Werkzeug Neu ausleuchten](shot:tool-relight)

| Regler | Wirkung |
|---|---|
| {ui:browserMetadata.shadows} | wie stark dunkle Stellen heller werden |
| {ui:browserMetadata.highlights} | wie stark helle Stellen zurückgenommen werden |
| {ui:tool.param.detail} | betont feine Strukturen |
| {ui:tool.param.depth} | wie großräumig Hell und Dunkel unterschieden werden |
| {ui:tool.param.fuzz} | wie weich das an Kanten geschieht |

## Kontrastmaske {#contrast-mask}

{ui:tool.contrastMask} legt eine unscharfe, umgekehrte Kopie über das Foto, wie früher in der Dunkelkammer. Schatten werden heller, Lichter dunkler. {ui:tool.param.radius} bestimmt die Unschärfe der Kopie, {ui:tool.param.gamma} ihre Helligkeit.

> **Tipp:** Beginnen Sie mit der Belichtung. Bleiben danach nur Schatten zu dunkel, ist Neu ausleuchten das richtige Werkzeug.
