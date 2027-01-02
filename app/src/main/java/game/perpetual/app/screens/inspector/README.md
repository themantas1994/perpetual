# Inspector

`InspectorSheet` shows what the session has selected, with its edit forms and its actions (spec 10.6).

| File | Holds |
|---|---|
| `InspectorSheet`, `RowList` | The sheet: title, tabs of a person, rows, actions, questions |
| `Forms`, `FormView` | What can be edited of each thing, and the form on the screen. Apply sends one command with what was changed. A form whose command carries every value is read anew from the world when it is sent |
| `Facts`, `TreeNames`, `InspectorText`, `InspectorKeys` | What the screen asks the world for besides `describe`, and words for its keys |
| `Follow` | `Follower` and `FollowCamera`: the camera that stays with a person, and what ends that. What a tap and a long press on the map open |
| `Hooks` | What the host connects: settings, the follower, the tech tree and the chronicle |

`AppScreens` and `WorldScreen` provide the hooks. Without one of them its control is not shown.
