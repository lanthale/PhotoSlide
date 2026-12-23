# Printing and colour profiles
Keywords: printer, paper, paper size, ICC, colour management, color, borderless, size, PPI, printout, several photos

![The print dialog](shot:print)

1. **Printer and paper.**
2. **Size and position** of the photo on the sheet.
3. {ui:printDialog.resolution}: red if the photo has too few pixels for this size.
4. {ui:printDialog.colorProfile}
5. **Preview** of the sheet.

## One photo per page {#single}

1. Select the photos on the lighttable and click {ui:mainView.print}.
2. Choose printer, paper and orientation.
3. Enter width or height; the other side is adapted. {ui:printDialog.fitPage} fills the sheet, a second click brings back the previous size.
4. If the photo should not be in the middle, switch off {ui:printDialog.centered} and enter the position.

Every selected photo is printed on a sheet of its own.

## Several on one page {#multi}

{ui:printDialog.copiesPerPage} puts up to 6 pictures on one sheet. Size and position cannot be set then. To arrange photos freely, create a [collage](help:collage-create).

## Resolution {#resolution}

From 200 PPI on a print looks sharp, 300 PPI is very good. Below that, better print smaller. Large posters are viewed from further away, less is enough there.

## Printer profile {#profile}

With an ICC profile for your printer and paper the colours are more accurate:

1. Click {ui:printDialog.chooseProfile} and select the file.
2. **Switch off the colour management in the printer driver.** Otherwise the colours are converted twice.
3. Choose {ui:printDialog.intentPerceptual} for photos with strong colours, {ui:printDialog.intentRelative} if colours should stay as exact as possible.

The profile applies to one photo per page. In the editor, the [soft proof](help:softproof) shows the result in advance.
