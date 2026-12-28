# benchmark

Speed tests on a real phone.

| | |
|---|---|
| Holds | Benchmarks; results go to `docs/benchmarks/` |
| May use | `core`, `app` |
| Spec | [12-testing](../docs/spec/12-testing.md), [09-android](../docs/spec/09-android.md) |
| Built by | A1, C2 |
| Test with | a connected phone |

Run with `./gradlew :benchmark:connectedSpeedAndroidTest`. The tests start the app's `speed` build, or time `:core` directly.

**Status:** `StartBenchmark`, `RandomBenchmark` and `TickBenchmark` (one tick of the first speed gate). Nothing has been measured on a
phone.
