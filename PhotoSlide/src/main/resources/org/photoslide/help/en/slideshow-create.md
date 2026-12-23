# Creating a slideshow
Keywords: presentation, projector, TV, monitor, screen, play, full screen, crossfade, pause

A slideshow shows the photos and videos of an event one after the other, with a title, a map and transitions if you like. Open the module with the **...** button next to {ui:mainView.edit}, then choose {ui:mainView.slideshow}.

![The slideshow module](shot:slideshow)

1. **Photo store:** a click on an event starts a new slideshow.
2. {ui:slideshowView.shows}: new slideshow, open, rename or delete saved ones.
3. **Settings:** transition, seconds per slide and format.
4. **Slides:** the photos and videos in the order of the show.
5. {ui:slideshowView.preview} and {ui:slideshowView.start}: watch it in a window or play it on a monitor.

## Step by step {#steps}

1. Click an event on the left.
2. Drag the slides into the order you want. The eye symbol on a slide takes it out of the show.
3. Set {ui:slideshowView.transition}, {ui:slideshowView.durationCaption} (1 to 60) and {ui:slideshowView.format}. The total time is shown next to them.
4. Watch it with {ui:slideshowView.preview} and keep it with {ui:slideshowView.save}.

Videos run in their full length. A transition takes one second and adds to the total time.

## Playing {#play}

{ui:slideshowView.start} asks which monitor to use. If a second one is connected, a projector for example, it is already chosen.

| Key | Effect |
|---|---|
| {key:Space} | pause and continue |
| {key:Right} or {key:PageDown} | next slide |
| {key:Left} or {key:PageUp} | previous slide |
| {key:Esc} | end |

> **Tip:** Presentation remotes that send {key:PageDown} and {key:PageUp} control the show as well.
