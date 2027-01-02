# map

The map on the screen: camera, gestures and drawing.

| | |
|---|---|
| Holds | `MapView` and `MapCamera` (spec 13.3), and what they need |
| May use | `session` (the interface), `core` contracts |
| Spec | [09-android](../../../../../../../../docs/spec/09-android.md) 9.4 to 9.6, [10-ui](../../../../../../../../docs/spec/10-ui.md) 10.9 |
| Built by | A5; C2 for speed |
| Test with | `./gradlew :app:testDebugUnitTest`; `MapViewTest` needs a phone or emulator |

| File | What it does |
|---|---|
| `MapView` | The composable. Joins the parts below |
| `MapCamera` | Place, zoom, easing and limits. No Android |
| `MapGestures` | Decides what the fingers mean. No Android |
| `MapInput` | Passes touches, mouse and arrow keys on to the two above; space, 1 to 4 and Ctrl+Z for the screen |
| `SafeColour` | The colour-blind safe palette, as the ground shader draws it |
| `StrokeTiles` | The tiles under a stroke of the brush |
| `FramePace` | When to draw, and whether a snapshot is new |
| `MapSurface` | The `GLSurfaceView`; asks for a picture when something changed |
| `MapRenderer`, `Shaders` | OpenGL ES 3.0 |
| `Crowd` | Animals and people in view, and their walk between two days |
| `AtlasLayout`, `PlaceholderAtlas` | Where each picture is, and plain pictures until there is art |

The camera limit is on the middle of the window: it stays on the map, so the edge of the map can be moved to the middle, out from
under a sheet, and "what is here" can reach every tile.

## The art (for C6)
Put the finished sheet in `assets/sprites/atlas.png`. It then replaces every placeholder; no code changes. A sheet of another size
stops the app with a message.

- 1024 × 1024 pixels, PNG with transparency: 64 × 64 cells of 16 × 16 pixels. One cell is drawn as big as one tile.
- Tiles of 8 pixels and less use copies at half, a quarter and an eighth of the size, made by the phone. Look at those too.
- Sprites need an outline or enough contrast for every ground. What a person is must show without colour (spec 10.11).

| Row | Columns | Picture |
|---|---|---|
| 0 | 0 | Leave empty |
| 0 | 1–16 | Sites in the order of `SiteType`: hut, house, stone house, concrete house, tower, field, store, well, channel, road, bridge, wall, workshop, power works, school, hospital |
| 1 | 0 | Flood, over ground and site; partly clear |
| 1 | 1 | Fire, over all of these |
| 1 | 2 | Pattern of the ground for tiles above 16 pixels: only the top left 8 × 8 pixels, grey, no transparency; 128 leaves the colour as it is, and the average should be 128 |
| 2 | 0–39 | Animals by species id (spec 3.4). From 14 on they are species made by the player: general pictures |
| 3 | 0–39 | The same animals as dots, for tiles of 3 to 6 pixels |
| 4 | 0–15 | People. The column is the sum of 1 Perpetual, 2 sick, 4 child, 8 followed |
| 5 | 0–15 | The same people as dots |
