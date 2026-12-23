# The search index
Keywords: index, database, search finds nothing, reset, rebuild, background

The search index is the directory the search and the map look things up in. It is built in the background and compared at every start: new and changed photos are added, deleted ones are dropped.

## Adding or removing a collection {#add}

Unfold the collection in the photo store and use the menu. The number in brackets after its name tells you that a collection is included.

Without the search index everything works except:

- the [search](help:search)
- the [map](help:map-2d)
- the [face recognition](help:faces#scan) in the background

## The search does not find a photo {#missing}

1. Check whether the collection is in the search index.
2. Click the symbol for background tasks at the bottom left: is the comparison still running?
3. Check whether the drive with the photos is connected.

## Rebuilding it {#reset}

If the search shows wrong results, choose {ui:mainView.edit}, {ui:mainView.resetFullTextSearchIndex} and restart PhotoSlide. The index is then built again. Your photos, keywords and edits are not affected.
