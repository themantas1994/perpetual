# save

The save format and its migrations.

| | |
|---|---|
| Holds | `SaveCodec` (write, read, read the header), the nine chunks, matching by id, `Migrations` |
| May use | `contracts` and kotlinx-serialization-json |
| Spec | [09-android](../../../../../../../../docs/spec/09-android.md) 9.7 |
| Built by | A2 |
| Test with | `./gradlew :core:test --tests 'game.perpetual.core.save.*'` |

`write` and `read` work on streams. Files, `.tmp` and `.bak`, slots and autosave belong to `app/session`.

**The layout is what the code writes**, in the order it writes it: `WorldChunks.kt` (`SEED`, `WRLD`, `LIFE`), `PeopleChunks.kt`
(`HUMN`, `MIND`, `SOUL`), `HistoryChunks.kt` (`SETL`, `CHRN`, `RAND`). Every chunk is deflated and has a CRC32 of its deflated
bytes. A text is written once in a chunk and named by number after that. `SEED` also holds a CRC32 of the header.

**To change the layout** (also when a contract type gets a field, or an enum or a per-person array grows): add a `migrateNtoN+1`
step to `Migrations`, and a sample `vN.ppw` of the new version to `core/src/test/resources/saves/`. Never write an old sample again.
