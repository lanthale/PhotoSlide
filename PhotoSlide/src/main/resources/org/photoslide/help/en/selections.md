# Editing only a part of the photo
Keywords: selection, mask, area, region, lasso, Bezier, path, ellipse, rectangle, colour selection, color, local, sky, soft edge, invert, feather

Every tool can act on the whole photo or only on an area. This way you brighten a face without changing the background.

![An area with a soft edge](shot:selection)

1. **Selection:** the menu with the selection tools.
2. **Outline:** the area the tool acts on.
3. {ui:tools.actsOn} shows the area. {ui:tools.wholeImage} removes it.

## Drawing an area {#draw}

1. Click the tool on the right that should act only partly.
2. Choose a shape in the selection menu and draw it in the photo.
3. Set the soft edge so that the transition does not show.

| Shape | How to do it |
|---|---|
| {ui:sel.lasso} | hold the mouse button and trace the area, or click points and close with a double click |
| {ui:sel.bezier} | a click sets a corner, click and drag a round point; a click on the first point or {key:Enter} closes it |
| {ui:sel.rectangle}, {ui:sel.ellipse} | drag |
| {ui:sel.color} | click a colour in the photo: the tool acts on everything of this colour |
| {ui:sel.invert} | swaps inside and outside |
| {ui:sel.clear} | the tool acts on the whole photo again |

Several outlines can be combined, and so can outline and colour. If no tool is active, the next new tool takes over the selection.

## Changing an outline {#edit}

| Action | How to do it |
|---|---|
| Move | drag the outline or use the arrow keys; with {key:Shift} ten times as far |
| Resize | drag the corners |
| Move a point | drag the point |
| Insert a point | double click the line |
| Delete a point | right click the point |
| Shape a curve | drag the handles; with {key:Alt} only one side |
| Remove the outline | click it and press {key:Delete} or {key:Backspace} |

The eye next to the selection hides all outlines and shows them again.

> **Tip:** The tab {ui:editorTools.colorMask} shows exactly where the tool acts: white fully, black not at all.
