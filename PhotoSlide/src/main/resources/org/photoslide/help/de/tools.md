# Mit Werkzeugen arbeiten
Keywords: Ebenen, Reihenfolge, Deckkraft, Mischmodus, Voreinstellung, Preset, Sperren, umbenennen, Werkzeugliste, Regler zurücksetzen

Jede Änderung im Editor ist ein Werkzeug in der Liste rechts. Sie können es jederzeit anpassen, abschalten oder entfernen, ohne die anderen zu verlieren.

![Die Werkzeugliste](shot:tools)

1. {ui:tools.addTool}: Die 19 Werkzeuge stehen im Menü.
2. **Häkchen:** schaltet das Werkzeug ein und aus. Gut, um die Wirkung zu vergleichen.
3. **Symbole im Kopf:** Menü mit weiteren Funktionen und der Hilfe zum Werkzeug, früher oder später anwenden, zurücksetzen, entfernen.
4. **Regler:** Ein Doppelklick auf den Namen setzt den Regler zurück.
5. {ui:tools.opacityMode}: schwächt das Werkzeug ab oder mischt es anders mit dem Foto.

## Reihenfolge {#order}

Die Werkzeuge wirken nacheinander. {ui:tools.applyEarlier} und {ui:tools.applyLater} ändern die Reihenfolge. Korrigieren Sie zuerst Belichtung und Farbe und schärfen Sie am Ende.

## Das aktive Werkzeug {#active}

Das aktive Werkzeug hat einen orangefarbenen Namen. Auf dieses Werkzeug wirken die [Auswahlwerkzeuge](help:selections). Aktiv wird es durch einen Klick auf seinen Kopf.

## Deckkraft und Modus {#blend}

Mit weniger Deckkraft bleibt mehr vom Bild darunter sichtbar. Der Modus bestimmt, wie beide verrechnet werden:

| Modus | Wirkung |
|---|---|
| {ui:blend.NORMAL} | das Ergebnis des Werkzeugs, wie es ist |
| {ui:blend.MULTIPLY} | dunkelt ab |
| {ui:blend.SCREEN} | hellt auf |
| {ui:blend.OVERLAY}, {ui:blend.SOFT_LIGHT} | mehr Kontrast |
| {ui:blend.SHADOWS}, {ui:blend.MIDTONES} | wirkt vor allem auf diese Helligkeit |

## Voreinstellung, Name, Sperre {#menu}

Das Menü im Kopf des Werkzeugs bietet:

- {ui:tools.rename} Ein eigener Name hilft, wenn dasselbe Werkzeug mehrmals vorkommt. Schneller geht es mit einem Doppelklick auf den Namen.
- {ui:tools.rememberPreset} und {ui:tools.applyPreset}: merkt sich je Werkzeugart eine Einstellung für andere Fotos.
- {ui:tools.lock}: schützt Einstellungen, Bereich und Reihenfolge.

> **Tipp:** Eine ganze Werkzeugliste speichern Sie als eigenen [Stil](help:styles#own) oder [übertragen sie auf andere Fotos](help:copy-import#tools).
