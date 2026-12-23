# Lens correction
Keywords: distortion, barrel, pincushion, vignetting, dark corners, colour fringe, chromatic aberration, lensfun, lens profile, wide angle

{ui:tool.lensCorrection} fixes errors of the lens: bent lines, dark corners and coloured fringes at edges.

![The lens correction](shot:tool-lens)

## Automatic {#auto}

When it is added, the tool reads camera and lens from the photo and looks for the matching profile. It comes from the lensfun database, which is part of PhotoSlide.

- If nothing is found, choose the lens in the list. {ui:lens.auto} starts the search again.
- {ui:lens.distortion}, {ui:lens.tca} and {ui:lens.vignetting} can be switched off one by one. If the profile has no value for one, the entry is grey.

## By hand {#manual}

| Slider | Effect |
|---|---|
| {ui:tool.param.distortionMain} | straightens lines that bend outwards or inwards |
| {ui:tool.param.distortionEdge} | fine correction at the edge of the picture |
| {ui:tool.param.fringeRed}, {ui:tool.param.fringeBlue} | reduces coloured fringes; check it in the 1:1 view at an edge near the border |

> **Note:** Photos from smartphones are usually corrected already. They do not need this tool.
