# assets

Game data and art, kept outside the code.

- `data/`: tech tree, materials, species and names (JSON). `:core` packs these files, so there is one copy.
- `sprites/`: original art and its source files. No copied art. `:app` packs this folder; read a file with
  `context.assets.open("atlas.png")`. Markdown files and the subfolder `source/` stay out of the app.

The launcher icon is in `app/src/main/res/`: `mipmap-anydpi/ic_launcher.xml`, `drawable/ic_launcher_background.xml` and
`drawable/ic_launcher_foreground.xml`.
