# Eine Diashow erstellen
Keywords: Slideshow, Präsentation, Beamer, Fernseher, Monitor, abspielen, Vollbild, Überblendung, Pause

Eine Diashow zeigt die Fotos und Videos eines Ereignisses nacheinander, auf Wunsch mit Titel, Karte und Übergängen. Sie öffnen das Modul über die Schaltfläche **...** neben {ui:mainView.edit} und dann {ui:mainView.slideshow}.

![Das Modul Diashow](shot:slideshow)

1. **Fotoablage:** Ein Klick auf ein Ereignis beginnt eine neue Diashow.
2. {ui:slideshowView.shows}: neue Diashow, gespeicherte öffnen, umbenennen oder löschen.
3. **Einstellungen:** Übergang, Sekunden je Dia und Format.
4. **Dias:** die Fotos und Videos in der Reihenfolge der Show.
5. {ui:slideshowView.preview} und {ui:slideshowView.start}: im Fenster ansehen oder auf einem Monitor abspielen.

## Schritt für Schritt {#steps}

1. Links ein Ereignis anklicken.
2. Dias in die gewünschte Reihenfolge ziehen. Das Augensymbol auf einem Dia nimmt es aus der Show.
3. {ui:slideshowView.transition}, {ui:slideshowView.durationCaption} (1 bis 60) und {ui:slideshowView.format} einstellen. Daneben steht die Gesamtzeit.
4. Mit {ui:slideshowView.preview} ansehen und mit {ui:slideshowView.save} sichern.

Videos laufen in ihrer ganzen Länge. Ein Übergang dauert eine Sekunde und zählt zur Gesamtzeit dazu.

## Abspielen {#play}

{ui:slideshowView.start} fragt, auf welchem Monitor die Show laufen soll. Ist ein zweiter angeschlossen, etwa ein Beamer, ist er schon ausgewählt.

| Taste | Wirkung |
|---|---|
| {key:Space} | Pause und weiter |
| {key:Right} oder {key:PageDown} | nächstes Dia |
| {key:Left} oder {key:PageUp} | voriges Dia |
| {key:Esc} | beenden |

> **Tipp:** Presenter-Fernbedienungen, die {key:PageDown} und {key:PageUp} senden, steuern die Show ebenfalls.
