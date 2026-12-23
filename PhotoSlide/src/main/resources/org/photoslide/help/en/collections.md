# Collections and events
Keywords: photo store, folder, directory, tree, album, create, rename, move, delete, remove, hard disk, drive, network

The {ui:browserCollections.photoStore} on the left lists your collections. Click a title to unfold a collection, click an event to see its photos.

![The photo store](shot:collections)

1. **New event and refresh:** creates a folder or reads the folders again.
2. **Menu:** all functions for collections and events.
3. **Collection:** the symbol is green while the folder can be reached and red if, for example, the drive is missing. The number in brackets is the number of files in the search index.
4. **Events:** the folders of the collection.

## Creating an event {#new}

1. Select the place in the tree where the new folder should go.
2. Click the plus and enter the name.

## Moving or copying an event {#move}

1. Select the event and choose {ui:browserCollections.cutEvent} or {ui:browserCollections.copyEvent} in the menu.
2. Select the target. A click on the empty area below the tree selects the main folder of the collection.
3. Choose {ui:browserCollections.pasteEvent}.

## Deleting an event {#delete}

After a question, {ui:browserCollections.deleteEvent} deletes **the whole folder with all its photos from the disk**. This cannot be undone. For single photos, better mark them as deleted on the [lighttable](help:lighttable#delete): the file is kept then.

## Removing a collection {#remove}

{ui:browserCollections.removeCollection} only takes the unfolded collection out of PhotoSlide. Your photos stay on the disk.

## The collection is somewhere else now {#relocate}

If you moved the folder to another drive, show PhotoSlide the new place with {ui:browserCollections.relocateCollection}. The search index and the bookmarks move along. PhotoSlide does not move any files itself.

> **Note:** PhotoSlide hides folders whose name starts with a dot or with @.
