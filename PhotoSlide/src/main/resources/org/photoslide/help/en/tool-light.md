# Tools for light and contrast
Keywords: exposure, brighter, darker, brighten, darken, contrast, brightness, shadows, backlight, HDR, tone mapping, relight

## Exposure {#exposure}

{ui:tool.exposure} makes the photo brighter or darker like another aperture of the camera: +1 doubles the light, −1 halves it. The slider goes from −5 to +5.

{ui:tool.param.protectHighlights} lets bright areas fade out softly instead of turning white.

## Contrast / brightness {#contrast}

{ui:tool.gain} changes the difference between bright and dark areas and the overall brightness. The [tool Zones](help:tool-zones) lets you work more precisely.

## Relight {#relight}

{ui:tool.relight} brightens dark areas and holds back bright ones without making the photo look flat. It helps with backlight and dark rooms.

![The tool Relight](shot:tool-relight)

| Slider | Effect |
|---|---|
| {ui:browserMetadata.shadows} | how much dark areas are brightened |
| {ui:browserMetadata.highlights} | how much bright areas are held back |
| {ui:tool.param.detail} | emphasises fine structures |
| {ui:tool.param.depth} | how large the areas of bright and dark are that are told apart |
| {ui:tool.param.fuzz} | how softly this happens at edges |

## Contrast mask {#contrast-mask}

{ui:tool.contrastMask} lays a blurred, inverted copy over the photo, as it was done in the darkroom. Shadows get brighter, highlights darker. {ui:tool.param.radius} sets how blurred the copy is, {ui:tool.param.gamma} how bright.

> **Tip:** Start with the exposure. If only the shadows are still too dark, Relight is the right tool.
