# Preferences
Keywords: options, settings, configuration, face recognition, model, diagnostics, logs, cache, disk space

{ui:mainView.edit}, {ui:mainView.preferences} or {key:Shortcut+P} opens the preferences. On the left you choose between {ui:raw.treeRaw} and {ui:rawSettingsLab.general}. The RAW settings have a [topic of their own](help:raw-profiles).

## Face recognition {#faces}

| Setting | Meaning |
|---|---|
| {ui:preferences.facesFastModel} | about 20 times faster, but recognises people less reliably. For slow computers. Names you gave are kept. |
| {ui:preferences.facesAutoScan} | goes through all photos bit by bit. Switch it off to spare a slow computer. |

## Diagnostics {#diagnostics}

{ui:preferences.uiWatchdog} records what PhotoSlide is busy with when the window does not respond. Switch it on only for troubleshooting.

{ui:preferences.mailLogs} opens an e-mail to the developer with the log files attached. You see it before it is sent and send it yourself.

## Media cache {#cache}

PhotoSlide remembers thumbnails so that events appear quickly. If they are outdated or wrong, {ui:mainView.edit}, {ui:mainView.resetMediaCache} and a restart help. Photos and edits are not touched.
