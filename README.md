# PhotoSlide
This is application uses concepts from Lightzone and Lightroom and represents a simple Photo management application with a modern and reactive user interface written in JavaFX.

[![Donate](https://img.shields.io/badge/Donate-PayPal-green.svg)](https://www.paypal.com/donate/?hosted_button_id=CXWX6CAQ5MMV4)

starting with v 2.0 the application is now a full editing application with all features from Lightzone. 

The main focus is to create better managment support like Lightroom has and not to create another photo editor.

- Why create another photo management/editor ?
I was a happy Lightroom user before Adobe was changing to the Abo model for payments and additionally an update on Apples side (OSX 10.15 dropped support for 32bit) produces issues on Lightroom (could not find any more pictures on network drives, import only partly working, ...) which as read on the internet can only be fixed by a new version which means paying monthly to Adobe.

So I decided to search for an replacement for Lightroom and tried: darktable, ON1, LightZone, digicam and a few others.
All of the listed applications had the issue that they could not handle photo's stored on a NAS. They are working only good if the photos are stored on an external USB drive but cannot handle the delay from the network drive. Additionally all of them have not implemented the delay of a network so that you are getting on each photo a spinning beach ball on OSX for at least 15 to 20 secounds. With Lighroom I do not had such issues and then I tried how Javafx and Java can handle that. Suprisingly the speed was extremly well and much better than in all of the applications listed above including Lightroom.

During my vacation time in spring 2020 I could not travel and therefore I decided to start creating this software. It is far from perfect, but it could handle some of my workflow use cases already.

## System requirements
- Windows 11
- OSX with Apple M1 or later, Intel now discontinued
- Linux Debian 10 or later/Ubuntu 18.x or later
- 4 GB ram (16 GB for working with RAW files recommended)
- Diskspace: App around 600MB (LLM Model, OpenGL), Userdirectory: 200 MB (depending on the search DB, but only text is stored in it, no media files)

## Screenshot of the application
![PhotoSlide Screenshot](/PhotoSlide-Shot1.png)

Screenshot of the fulltext search feature:
![PhotoSlide Screenshot](/PhotoSlide-Shot2.png)

Screenshot of the editor feature:
![PhotoSlide Screenshot](/PhotoSlide-Shot3.png)

## Download of installers:
https://github.com/lanthale/PhotoSlide/releases/latest
The software is not notarized with developer accounts on OSX/Windows.

- Windows: Execute the installer. If defender is poping up please click on "more info" and then on "run anyway"
- OSX: Goto in the download folder in Finder and right click on the installer file and click "Open". 
On OSX 11.x open the app and afterwards goto system settings - general tab in the Security & Privacy pane to instruct macOS to ignore its lack of notarization - click on "open anyway" and you have to execute `sudo xattr -r -d com.apple.quarantine /Applications/Photoslide.app`
- Linux: 
  - Download the deb package
  - Run sudo dpkg -i photoslide_2.5.2-1_amd64.deb
  - Click on the icon or run /opt/photoslide/bin/PhotoSlide

## Features
- Viewing and editing of JPG/TIFF/PNG/PSD/WEBP/HEIF/DNG images
- Viewing and editing of RAW files for Canon/Nikon/Fuji/Leica/Sigma/Adobe DNG (All formats are supported that Libraw support)
- Viewing of movies with MP4/h264 codec
- Lossles editing: Rotated / Crop images / rate images / apply filters
- Apply filters only to a part of the image
- Add keywords and tags to images
- Read all metadata (IPTC, XMP, ...) from the image
- Write metadata directly to the media file, except raw files.
- Apply mass updates to metadata on images
- Export images including all edits to JPG/TIFF/PNG
- Drag and drop mediafiles to desktop (multi selection on OSX not possible)
- Copy/Paste images from one directory/collection to another
- Have as many places to store photos/videos as you want
- Usage of multi threads for reading image information / editing and metadata support
- Nicer icons with iKonli
- Cut/copy/paste in the collections module so that you can have your actully working collection locally and the rest on the NAS
- Stacking of photos
- Full text search using a H2 database (will be created automatically in the background)
- Implemented multithreading for media loading (depends on the operating system - try to create threads as much as possible from the os)
- Full raw workflow including profiles per camera
- Full color aware edit workflow in 16 bit ProPhoto color profile
- Viewing is in sRGB 8 bit
- All filters from Lightzone are now available starting with v2.0
- Support for GPS information in meta data of image files
- Printing support inclusive borderless printing (experimental)
- Bookmark files independend where found
- Export/clipboard bookmarked files
- Software update: Check for new version of photoslide and download/install it if user wants it
- View of GPS position information on a OSM map
- Fulltext search
- Usage of SIMD for filters to calculate faster
- Face recognition using local models (opensource model from Huggingface)
- 2D and 3D globe to view image location


## Missing features
- Implement a composition / photo collage modul
- Implement a slideshow with themes
- Implement an interface for printing services
- Distribute to package managers



## Steps to create your own build
- Install Eclipse Temurin JDK 25 or later (you can also use openjdk/Azul/coretto/...).
- Set env var JAVA_HOME
- Install maven
- On Windows install WiX 3.xx tools, On OSX install XCode including CMD tools
- Run maven with: mvn clean install -Ppackage -f PhotoSlide/pom.xml

The maven file is downloading every dependency automatically in the background.

[![JFXCentral](https://img.shields.io/badge/Find_me_on-JFXCentral-blue?logo=googlechrome&logoColor=white)](https://www.jfx-central.com/showcases/photoslide)
