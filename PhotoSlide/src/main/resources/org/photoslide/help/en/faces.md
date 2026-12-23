# Recognising and naming faces
Keywords: people, persons, face recognition, name, portrait, family, suggestion, unknown

PhotoSlide finds faces, suggests names and makes people searchable. Everything happens on your computer; no photo is transmitted.

![A recognised face](shot:faces)

1. {ui:browserLighttable.faces}: switches on frames and names over the preview.
2. **Frame with a name:** click into it, enter the name, press {key:Enter}.
3. **Bar:** add a face, show only unknown ones, finish.

## Giving names {#name}

1. Select a photo and click {ui:browserLighttable.faces}.
2. Enter the name at the face. Names you used before are suggested.
3. Press {key:Enter}. {key:Esc} brings back the previous name.

| Frame | Meaning |
|---|---|
| solid | confirmed by you |
| dashed | a suggestion; the check mark accepts it |
| without a name | unknown |

The cross means: this is not a face. The more faces you confirm, the better the suggestions become.

## A face is missing {#add}

Click {ui:faces.add} and drag a frame around the face.

## Searching all photos {#scan}

In collections with a search index, PhotoSlide looks for faces in the background. The [search](help:search) then finds a person even in photos you never opened. You can switch this off in the [preferences](help:preferences#faces).

> **Note:** After the first start, PhotoSlide downloads the models for the recognition once, about 300 MB.
