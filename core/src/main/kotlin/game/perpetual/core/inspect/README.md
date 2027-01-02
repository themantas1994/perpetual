# inspect

Descriptions shown by the inspector.

| | |
|---|---|
| Holds | `describe` |
| May use | `contracts`, `world` rules, `humans` (appearance) |
| Spec | [10-ui](../../../../../../../../docs/spec/10-ui.md), [08-god-powers](../../../../../../../../docs/spec/08-god-powers.md) |
| Built by | A9, then B14 |
| Test with | `./gradlew :core:test` |

**Status:** every kind of `Ref` is described; `tapped` says what a tap on a tile opens.

A row carries string keys and values, never a sentence. The app turns them into words in `screens/inspector/InspectorText.kt`,
so a new key goes there and into `strings.xml` too.
