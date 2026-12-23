# Sharpness, noise, blur
Keywords: sharpen, unsharp mask, denoise, noise reduction, ISO, blur, glow, detail, high pass

Always judge sharpness and noise in the 1:1 view.

## Sharpen {#sharpen}

| Slider in {ui:tool.sharpen} | Effect |
|---|---|
| {ui:tool.param.amount} | how strongly edges are emphasised |
| {ui:tool.param.radius} | how wide; about 1 for fine detail, 30 and more for clarity |
| {ui:tool.param.threshold} | protects smooth areas such as sky and skin |

Only the brightness is sharpened, so there are no colour fringes.

## High pass sharpening {#hi-pass}

{ui:tool.hiPass} emphasises very fine structures such as fur or fabric. Small values of {ui:tool.param.gain} are enough.

## Noise reduction {#noise}

{ui:tool.noiseReduction} smooths noise as it occurs at high ISO values and keeps the edges. {ui:tool.param.colorNoise} removes coloured blotches and costs hardly any detail. {ui:tool.param.grainNoise} smooths the brightness as well; use it sparingly, or the photo looks waxy.

## Gaussian blur {#blur}

{ui:tool.gaussianBlur} blurs the photo. This makes sense with an [area](help:selections), for example for a calm background, or with little opacity and the mode {ui:blend.SCREEN} for a soft glow.

> **Tip:** Reduce the noise first and sharpen afterwards. Otherwise the noise is sharpened too.
