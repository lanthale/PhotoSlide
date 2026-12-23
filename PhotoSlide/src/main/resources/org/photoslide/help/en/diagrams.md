# Histogram, colour mask, sampler, zones
Keywords: tonal distribution, diagram, RGB values, overexposure, colour value, color, measure, show mask

Four tabs at the top right of the editor help you judge the photo.

![The histogram](shot:diagrams)

| Tab | What it shows |
|---|---|
| {ui:editorTools.histogramm} | how many pixels have which brightness, black on the left, white on the right |
| {ui:editorTools.colorMask} | where the selected tool acts |
| {ui:editorTools.sampler} | colour, brightness and zone of the spot under the mouse |
| {ui:editorTools.zoneFinder} | the photo in 16 steps of brightness |

## Reading the histogram {#histogram}

- If everything is on the left, the photo is dark; if everything is on the right, it is bright.
- A high bar at the very right means: there is white without detail.
- A narrow distribution in the middle means low contrast.

## Colour mask {#mask}

White means: the tool acts fully. Black means: it does not act at all. If it acts on the whole photo, you see the photo itself. The mask is handy when you [select by colour](help:selections).

## Sampler {#sampler}

Move the mouse over the photo. If red, green and blue have different values on a grey area, the photo has a colour cast. The tool [White balance](help:tool-color#white-balance) removes it.

## Zones {#zones}

This tab belongs to the [tool Zones](help:tool-zones#find).
