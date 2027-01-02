# assets/sprites

The art of the map. It is all drawn by the scripts in `source/`, from shapes written there: nothing is copied and no image
generator is used. Do not edit `atlas.png` by hand; change a script and run it.

| Command (Python 3, standard library only) | What it does |
|---|---|
| `python3 assets/sprites/source/make_art.py` | Draws `atlas.png` and the launcher icon in `app/src/main/res/drawable/` |
| `python3 assets/sprites/source/test_art.py` | Checks the art against `AtlasLayout.kt` and against the scripts. CI does not run it |
| `python3 assets/sprites/source/preview.py out.png` | The sheet and the icon enlarged, to look at |

Where each picture sits is in [the map's README](../../app/src/main/java/game/perpetual/app/map/README.md#the-art-for-c6).
Only `atlas.png` goes into the app.

## What a person is, without colour
| | Picture | Dot |
|---|---|---|
| Perpetual | Crown and long robe | Spike on top |
| Sick | Cross at the side | Arm at the side |
| Child | Small | Small square |
| Followed | Corners around | Corners around |

Below 5 pixels a tile the dots are too small on a phone to be read by shape. Zoom in, or tap the tile.

Plants have no picture: the map shows them by the colour of the ground (spec 9.5). Species made by the player get one of 26
creatures that look like no animal of the game.
