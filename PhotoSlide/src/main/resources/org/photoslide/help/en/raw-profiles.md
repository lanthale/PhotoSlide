# RAW profiles per camera
Keywords: RAW settings, decoder, camera profile, tone curve, base exposure, white balance, demosaicing, highlights, noise reduction, sample

A RAW profile sets how the photos of a camera are developed before you edit them. You find the profiles under {ui:mainView.edit}, {ui:mainView.preferences} ({key:Shortcut+P}). Choose {ui:raw.treeRaw} on the left.

![The RAW settings](shot:raw-settings)

1. {ui:rawSettingsLab.loadSampleImage}: opens a RAW file to try things out.
2. **The reference on the left,** the picture with your settings on the right.
3. **Settings:** changes show in the right picture after a moment.
4. {ui:rawSettingsLab.profiles}: one profile per camera. “Default” applies to all others.

## Creating a profile for your camera {#create}

1. Click {ui:rawSettingsLab.loadSampleImage} and open a typical photo.
2. Click {ui:rawSettingsLab.new} at the profiles. The name is taken from the photo; do not change it, or the profile does not match the camera.
3. Change settings and compare the two pictures.
4. Click {ui:rawSettingsLab.saveIntoSelectedProfile}.

From then on the profile applies to all RAW photos of this camera, including those already edited. {ui:browserLighttable.reload} refreshes the photo shown.

## The most important settings {#settings}

| Setting | Effect |
|---|---|
| Base exposure | the brightness every photo starts with |
| {ui:raw.toneCurve} | {ui:rawlook.linear}, {ui:rawlook.medium} or {ui:rawlook.strong} |
| {ui:raw.cameraWb} | uses the white balance of the camera; usually right |
| {ui:raw.quality} | the method for calculating the colours; AHD and DCB are good values |
| Highlight mode | how burnt-out bright areas are handled |

All other settings are for experts. The abbreviations in brackets are the names in the library LibRaw.

{ui:rawSettingsLab.reset} brings back the initial values.

> **Tip:** If colours have to be exact, [calibrate](help:raw-calibration) the profile with a colour chart.
