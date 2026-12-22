# Third-party notices

PhotoSlide is licensed under the GNU General Public License v3 (see LICENSE). It contains code
derived from the following projects, which are used under their own licenses. The libraries
PhotoSlide depends on (JavaFX, ControlsFX, LibRaw/LibRawFX, Jackson, ...) are not part of this
source tree; their licenses are included in their own packages.

## Face recognition models

The installation ships three unchanged ONNX models in the folder `models` next to the
application jar (licenses: `PhotoSlide/src/main/models/MODEL-LICENSES.txt`, copied into that
folder with `LICENSE-APACHE-2.0.txt`). They are run by OpenCV (Apache 2.0) and ONNX Runtime (MIT).

- YuNet face detector, OpenCV Zoo, MIT license, Copyright (c) 2020 Shiqi Yu:
  https://github.com/opencv/opencv_zoo/tree/main/models/face_detection_yunet
- SFace face recognizer, OpenCV Zoo, Apache License 2.0:
  https://github.com/opencv/opencv_zoo/tree/main/models/face_recognition_sface
- AuraFace v1 face recognizer (`glintr100.onnx`), fal.ai, Apache License 2.0:
  https://huggingface.co/fal/AuraFace-v1

## LightZone

The following parts are ports of algorithms and data from LightZone
(https://github.com/ktgw0316/LightZone). Each of these files names the LightZone classes it is
based on.

- the editing tools in `PhotoSlide/src/main/java/org/photoslide/imageops/lz/`
- the blend modes: `imageops/BlendMode.java`, `imageops/BlendedFilter16.java`
- the masks: `imageops/mask/ColorSelection.java`, `imageops/mask/Region.java`
- the styles: `imageops/Styles.java` (values of LightZone's style templates)

```
Copyright (c) 2005-2011, Fabio Riccardi
All rights reserved.

Redistribution and use in source and binary forms, with or without
modification, are permitted provided that the following conditions are met:
    * Redistributions of source code must retain the above copyright
      notice, this list of conditions and the following disclaimer.
    * Redistributions in binary form must reproduce the above copyright
      notice, this list of conditions and the following disclaimer in the
      documentation and/or other materials provided with the distribution.
    * Neither the name "LightZone" nor the names of its contributors may be
      used to endorse or promote products derived from this software without 
      specific prior written permission.

THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS" AND
ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE IMPLIED
WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE
DISCLAIMED. IN NO EVENT SHALL <COPYRIGHT HOLDER> BE LIABLE FOR ANY
DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES
(INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES;
LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND
ON ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT
(INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE OF THIS
SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
```

## JH Labs image filters

`PhotoSlide/src/main/java/org/photoslide/imageops/ImageMath.java` and
`imageops/PixelUtils.java` are from the JH Labs Java image filters by Jerry Huxtable
(http://www.jhlabs.com/ip/filters/).

```
Copyright 2006 Jerry Huxtable

Licensed under the Apache License, Version 2.0 (the "License");
you may not use this file except in compliance with the License.
You may obtain a copy of the License at

   http://www.apache.org/licenses/LICENSE-2.0

Unless required by applicable law or agreed to in writing, software
distributed under the License is distributed on an "AS IS" BASIS,
WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
See the License for the specific language governing permissions and
limitations under the License.
```

The full text of the Apache License 2.0 is in `LICENSE-APACHE-2.0.txt`.

## Geocalc

The GPS classes `BoundingArea`, `Coordinate`, `DMSCoordinate`, `DegreeCoordinate`, `EarthCalc`,
`GPSCoordinate`, `Point` and `RadianCoordinate` in
`PhotoSlide/src/main/java/org/photoslide/browsermetadata/` are from Geocalc
(https://github.com/grumlimited/geocalc).

```
BSD 3-Clause License

Copyright (c) 2018, Grum Ltd (Romain Gallet)
All rights reserved.

Redistribution and use in source and binary forms, with or without
modification, are permitted provided that the following conditions are met:

Redistributions of source code must retain the above copyright notice, this
list of conditions and the following disclaimer.

Redistributions in binary form must reproduce the above copyright notice,
this list of conditions and the following disclaimer in the documentation
and/or other materials provided with the distribution.

Neither the name of Geocalc nor the names of its
contributors may be used to endorse or promote products derived from
this software without specific prior written permission.

THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS"
AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE
IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE
DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT HOLDER OR CONTRIBUTORS BE LIABLE
FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL
DAMAGES (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR
SERVICES; LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER
CAUSED AND ON ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY,
OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE
OF THIS SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
```

## TwelveMonkeys

`GenericWritableRaster`, `MappedFileBuffer` and `MappedImageFactory` in
`PhotoSlide/src/main/java/org/photoslide/datamodel/customformats/tiffsupport/` and
`datamodel/customformats/webpsupport/` are from TwelveMonkeys ImageIO
(https://github.com/haraldk/TwelveMonkeys).

```
Copyright (c) 2010, Harald Kuhr
All rights reserved.

Redistribution and use in source and binary forms, with or without
modification, are permitted provided that the following conditions are met:
    * Redistributions of source code must retain the above copyright
      notice, this list of conditions and the following disclaimer.
    * Redistributions in binary form must reproduce the above copyright
      notice, this list of conditions and the following disclaimer in the
      documentation and/or other materials provided with the distribution.
    * Neither the name "TwelveMonkeys" nor the
      names of its contributors may be used to endorse or promote products
      derived from this software without specific prior written permission.

THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS
"AS IS" AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT
LIMITED TO, THE IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR
A PARTICULAR PURPOSE ARE DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT OWNER OR
CONTRIBUTORS BE LIABLE FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL,
EXEMPLARY, OR CONSEQUENTIAL DAMAGES (INCLUDING, BUT NOT LIMITED TO,
PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES; LOSS OF USE, DATA, OR
PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND ON ANY THEORY OF
LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT (INCLUDING
NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE OF THIS
SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
```

## OpenSimplex Noise

`PhotoSlide/src/main/java/org/photoslide/imageops/lz/OpenSimplexNoise.java` is OpenSimplex Noise in
Java by Kurt Spencer (https://gist.github.com/KdotJPG/b1270127455a94ac5d19), released into the
public domain under the Unlicense (full text in the file header).

## ColorChecker reference values

The reference colours of the 24 patches in `editpipeline/ColorCalibration.java` are the CIE Lab
values published by X-Rite for the ColorChecker Classic (November 2014). ColorChecker is a
trademark of X-Rite / Calibrite; PhotoSlide is not affiliated with them.

## lensfun lens database

The XML files in `PhotoSlide/src/main/resources/org/photoslide/lensfun/` are the lens database of
the lensfun project (https://github.com/lensfun/lensfun, `data/db`, database timestamp 1577948414,
downloaded December 2026), Copyright the lensfun contributors, licensed under the Creative Commons
Attribution-ShareAlike 3.0 licence (CC BY-SA 3.0, https://creativecommons.org/licenses/by-sa/3.0/).
The files are unchanged; `index.txt` lists them. Changes to the database files must be shared under
the same licence.

The correction formulas in `imageops/lens/LensProfile.java` (coordinate normalisation, rescaling of
the calibration terms, the ptlens/poly3/poly5 distortion, linear/poly3 TCA and pa vignetting models)
follow lensfun's `libs/lensfun/modifier.cpp`, `mod-coord.cpp`, `mod-subpix.cpp` and `mod-color.cpp`
(Copyright (C) 2007 Andrew Zabolotny and the lensfun contributors, LGPL 3); they were written anew in
Java, no lensfun code is included.

## FFmpeg

The installation contains unchanged native libraries of FFmpeg 8.1.2 (https://ffmpeg.org), used to
export slideshows as movies. They are the build of the JavaCPP Presets by Samuel Audet
(https://github.com/bytedeco/javacpp-presets, artifact `org.bytedeco:ffmpeg:8.1.2-1.5.14`)
configured with `--enable-version3` and without `--enable-gpl`, licensed under the GNU Lesser
General Public License v3 (https://www.gnu.org/licenses/lgpl-3.0.html). The source code is
available at https://ffmpeg.org/releases/ffmpeg-8.1.2.tar.xz, the build script in the JavaCPP
Presets. The build includes further libraries under their own licenses, among them Opus,
SVT-AV1, libaom, libvpx, OpenH264, LAME and OpenSSL.

The libraries are loaded dynamically from the folder `native/ffmpeg-8.1.2` of the application data
where they are unpacked from the jar in the application folder; a modified build of the same
version can be used by replacing them in that jar.
H.264, H.265 and AAC are encoded by the encoders of macOS and Windows, not by FFmpeg.
