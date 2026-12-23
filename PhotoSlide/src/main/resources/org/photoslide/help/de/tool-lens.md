# Objektivkorrektur
Keywords: Verzeichnung, Tonne, Kissen, Vignettierung, dunkle Ecken, Farbsaum, chromatische Aberration, lensfun, Objektivprofil, Weitwinkel

{ui:tool.lensCorrection} behebt Fehler des Objektivs: gebogene Linien, dunkle Ecken und farbige Säume an Kanten.

![Die Objektivkorrektur](shot:tool-lens)

## Automatisch {#auto}

Beim Hinzufügen liest das Werkzeug Kamera und Objektiv aus dem Foto und sucht das passende Profil. Es stammt aus der Datenbank lensfun und ist Teil von PhotoSlide.

- Wird nichts gefunden, wählen Sie das Objektiv in der Liste. {ui:lens.auto} startet die Suche neu.
- {ui:lens.distortion}, {ui:lens.tca} und {ui:lens.vignetting} lassen sich einzeln abschalten. Fehlt ein Wert im Profil, ist der Eintrag grau.

## Von Hand {#manual}

| Regler | Wirkung |
|---|---|
| {ui:tool.param.distortionMain} | richtet nach außen oder innen gebogene Linien gerade |
| {ui:tool.param.distortionEdge} | Feinkorrektur am Bildrand |
| {ui:tool.param.fringeRed}, {ui:tool.param.fringeBlue} | verringert farbige Säume; in der Ansicht 1:1 an einer Kante am Rand prüfen |

> **Hinweis:** Fotos von Smartphones sind meist schon korrigiert. Dort ist das Werkzeug nicht nötig.
