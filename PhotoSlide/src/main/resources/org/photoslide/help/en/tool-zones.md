# The Zones tool
Keywords: tones, brightness, tone curve, curves, levels, shadows, highlights, contrast, zone system, zone mapper

The {ui:tool.zones} tool divides the brightness of the photo into 16 steps, from black on the left to white on the right. Each step can be made brighter or darker on its own. This way you can brighten the shadows, for example, without changing the sky.

![The Zones tool and the Zones tab](shot:tool-zones)

1. **Zones:** 16 columns, as bright as they are in the result. The orange line is the tone curve.
2. **Large orange dots:** zones you have moved. They hold the curve in place.
3. {ui:editorTools.zoneFinder} tab: shows which parts of the photo belong to which zone.

## Moving zones {#move}

1. Choose {ui:tools.addTool} in the bar on the right, then {ui:tool.zones}.
2. Drag a column up to brighten these tones, down to darken them.
3. The zones next to it follow in a smooth curve. To keep a range as it is, hold it with a click on its line.

A double click or right click releases a zone. A zone cannot become brighter than the next held zone to its right, nor darker than the one to its left.

## Finding the right zone {#find}

Open the {ui:editorTools.zoneFinder} tab at the top and point at a spot in the photo or at a column of the tool. All parts in this zone are shown in yellow.

## Luminosity or RGB {#mode}

| {ui:tool.param.applyTo} | Effect |
|---|---|
| {ui:tool.param.luminosity} | changes only the brightness, the colours stay |
| RGB | works on red, green and blue separately; more contrast also makes the colours stronger |

> **Tip:** The tool can also work on only a part of the photo. To do so, draw an area with the selection tools of the editor bar.
