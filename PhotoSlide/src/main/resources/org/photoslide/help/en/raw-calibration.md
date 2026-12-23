# Calibrating the colours of a camera
Keywords: ColorChecker, colour chart, color, colour matrix, colour shading, Sigma, Foveon, reproduction, accurate colours

## With a colour chart {#colorchecker}

You need a ColorChecker with 24 patches, evenly lit and photographed as RAW.

1. Open this photo under {ui:mainView.preferences} with {ui:rawSettingsLab.loadSampleImage}.
2. Select or create the profile of the camera.
3. Click {ui:raw.calibrateCC}.
4. In the **right** picture, click the centres of the four corner patches. The order does not matter.
5. Save the profile.

PhotoSlide shows the colour error before and after. A value below 5 is very good. {ui:raw.useColorMatrix} switches the correction on and off.

If the chart is not found, the clicks do not hit the centres of the corner patches closely enough.

## Colour shift towards the edges {#shading}

Some Sigma cameras show a colour cast towards the edges of the picture. PhotoSlide can calculate it from your own photos:

1. Put at least 5 X3F files of this camera into a folder and open one of them as the sample.
2. Click {ui:raw.calibrateShading}.
3. Adjust the result with the slider for the strength and save the profile.
