# How RAW photos are developed
Keywords: RAW, raw data, NEF, CR2, RAF, DNG, X3F, demosaicing, base look, colour space, color, 16 bit, LibRaw

A RAW file holds the raw data of the sensor. It has to be developed before there is a picture to see. PhotoSlide does this in these steps:

1. **Decoding:** the sensor data become colours. The camera supplies the white balance.
2. **Base look:** exposure, tone curve and colour correction from the profile of your camera.
3. **Your edits:** tools, straightening and cropping.
4. **Output:** conversion for screen, print or export.

Everything is calculated with 16 bits in a very large colour space. That is why shadows and highlights can be corrected much further than in a JPEG.

## Why does the photo look different from the camera? {#different}

The screen of the camera shows a JPEG that the camera developed to its own taste. PhotoSlide starts more neutrally. If this is too flat or too dark for you, change it once for all photos of this camera: [RAW profiles](help:raw-profiles).

## JPEG and other formats {#jpeg}

They are already developed. The RAW settings do not affect them, but all tools of the editor do.
