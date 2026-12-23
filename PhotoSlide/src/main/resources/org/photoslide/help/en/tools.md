# Working with tools
Keywords: layers, order, opacity, blend mode, preset, lock, rename, tool list, tool stack, reset slider

Every change in the editor is a tool in the list on the right. You can adjust it, switch it off or remove it at any time without losing the others.

![The list of tools](shot:tools)

1. {ui:tools.addTool}: the menu has the 19 tools.
2. **Check box:** switches the tool on and off. Good for comparing its effect.
3. **Symbols in the header:** menu with more functions and the help about the tool, apply earlier or later, reset, remove.
4. **Sliders:** a double click on the name resets the slider.
5. {ui:tools.opacityMode}: weakens the tool or mixes it with the photo in another way.

## Order {#order}

The tools work one after the other. {ui:tools.applyEarlier} and {ui:tools.applyLater} change the order. Correct exposure and colour first and sharpen at the end.

## The active tool {#active}

The active tool has an orange name. The [selection tools](help:selections) act on this tool. Click the header of a tool to make it active.

## Opacity and mode {#blend}

With less opacity, more of the picture below stays visible. The mode sets how the two are combined:

| Mode | Effect |
|---|---|
| {ui:blend.NORMAL} | the result of the tool as it is |
| {ui:blend.MULTIPLY} | darkens |
| {ui:blend.SCREEN} | brightens |
| {ui:blend.OVERLAY}, {ui:blend.SOFT_LIGHT} | more contrast |
| {ui:blend.SHADOWS}, {ui:blend.MIDTONES} | acts mainly on this brightness |

## Preset, name, lock {#menu}

The menu in the header of the tool offers:

- {ui:tools.rename} A name of your own helps if the same tool is used several times. A double click on the name is faster.
- {ui:tools.rememberPreset} and {ui:tools.applyPreset}: remembers one setting per kind of tool for other photos.
- {ui:tools.lock}: protects settings, area and order.

> **Tip:** Save a whole list of tools as your own [style](help:styles#own) or [transfer it to other photos](help:copy-import#tools).
