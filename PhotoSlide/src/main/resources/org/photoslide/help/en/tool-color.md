# Tools for colour
Keywords: color, white balance, colour cast, colour temperature, warm, cold, saturation, hue, vibrance, tint, colour balance, dropper

## White balance {#white-balance}

{ui:tool.whiteBalance} removes the colour cast of the light.

1. Click {ui:tools.pick}.
2. Click something in the photo that should be neutral grey or white, for example a wall or a shirt.
3. Fine-tune with the sliders: {ui:browserMetadata.temperatureK} between blue and yellow, {ui:browserMetadata.tint} between green and pink.

At a temperature of 5000 K nothing changes.

## Colour cast {#color-cast}

{ui:tool.colorCast} has no sliders. Use {ui:tools.pick} on a spot that should be grey. Its cast is subtracted, most strongly in areas of the same brightness. This helps if, for example, only the shadows are blue.

## Hue / saturation {#hue-saturation}

| Slider in {ui:tool.hueSaturation} | Effect |
|---|---|
| {ui:tool.param.hue} | shifts all colours, for example green to yellow |
| {ui:browserMetadata.saturation} | all colours stronger or paler; at the far left the photo is grey |
| {ui:browserMetadata.vibrance} | mainly boosts muted colours and protects skin tones |
| {ui:tool.param.luminosity} | brightness |

## Colour balance {#color-balance}

{ui:tool.colorBalance} shifts the photo towards a colour you choose in the colour wheel. {ui:tool.param.midpoint} sets the brightness at which this is strongest: low values colour the shadows, high ones the highlights. This is also how you tone black and white photos.

> **Tip:** With the [selection by colour](help:selections) you change just one colour, for example the blue of the sky.
