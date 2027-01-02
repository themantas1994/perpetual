# Chronicle

The chronicle of spec 10.8. `ChronicleScreen` is the full screen; `ChroniclePanel` is the list alone, for docking from 840 dp.
`ChronicleData` copies the world and does the filtering without Compose. `WorldRead.readWorld` is how this screen, the people
lists and the tree read the world: on the simulation thread, at most once a second, and only when a day has passed or a command
has changed something.
