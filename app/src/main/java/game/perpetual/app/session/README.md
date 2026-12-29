# session

The running world: the thread `sim`, speed, snapshots, saving, autosave, heat and leaving the app.

| | |
|---|---|
| Holds | `SimSession` and `ThreadedSimSession`, `Pacer`, `HeatRules`, `AndroidHeatSensor`, `SaveStore`, `SessionLifecycle` |
| May use | `:core`, `app/settings` |
| Spec | [09-android](../../../../../../../../../docs/spec/09-android.md) 9.4, 9.6, 9.7, 9.9; [13](../../../../../../../../../docs/spec/13-contracts.md) 13.3 |
| Built by | A6 |
| Test with | `./gradlew :app:testDebugUnitTest` |

**How it is wired** (`AppContainer`, `GameModel`, `MainActivity`): one `ThreadedSimSession` with `::newSimulation`, `filesDir/worlds`, the tech tree, the settings store and
an `AndroidHeatSensor`, kept in a `ViewModel`. The activity has a `SessionLifecycle` and passes `onTrimMemory` to `trimMemory`;
`onCleared` closes the session.

**What the screens need to know**
- Only the thread `sim` touches the world. A screen reads `latest`, `inspect` and `status`, or asks with `query`.
- After `stop` nothing runs until `resume` or a call that changes what is shown. The game is then paused.
- `inspect` of a thing that cannot be described has one section, `inspect_error`, with no rows. A thing that is gone keeps the
  title and the sections that were last read.
- `status.heat` is `SEVERE` when the screen must say that the phone is too hot. `status.frameCap` is what the map may draw.
- `status.crashedAt` is the day of a failed tick. Nothing more of that world is saved; `load` another or `start` anew.
- `status.saveFailed` is a failed autosave or save on leaving. `save` and `export` answer for themselves.
- `start`, `load` and `import` autosave the open world first. If there is no room or memory for that, the open world stays:
  `load` and `import` answer with the failure, and after `start` it is in `status.saveFailed`.
