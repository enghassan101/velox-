# Velox: plan for the UI and interaction upgrade

Source: `docs/spec.md` and `docs/design.md` (both approved, pictures in `docs/design/`). Logo is option A, shown in `docs/design/5-logo-final.png`.

`SRC/` below means `android/app/src/main/kotlin/com/hassanahmad/velox/`.

## Approach

Change the existing Compose foundation screens in place. Build the shared pieces (pressed state, switch, choose-one row, flat scale) before the screens that use them, put the trip analysis in pure functions in `TripMath.kt`, and delete replaced code in the task that stops using it. Two new files only: `SRC/Controls.kt` and `SRC/TripPage.kt`.

Rejected: adding Material 3 or a navigation library for switches, sheets and back gestures. It adds a dependency and APK size, and `activity-compose` (already installed) has `PredictiveBackHandler`.

## The work is two releases

The full scope does not fit 15 small tasks, so it is cut here:

- **Release 1 (5.2.0):** everything in this plan except T22. On 2027-01-01 the owner asked for more and better movement, so the motion tasks moved into it and T23 was added.
- **T22 (5.3.0)** is dropped: there is nothing left for it.

**Order of work: T1 to T8, T16, T17, T23, T18 to T21, T9 to T15.** The numbers stay as they are.

This changes the spec's slice order: navigation and motion (slice 5) move after the trip page and logo. If the owner wants the back gesture and sheets in release 1, T20 and T21 depend only on T2 and can move before T13.

**A9 (Orion Store) is left out.** It waits for the owner's word.

## Questions found while planning

Settled by the main session on 2027-01-01: 1 by a wording rule now in the spec, 2 to 5 as this plan proposes.

1. **"All crawling" cannot happen.** A7 says crawling is under half of the trip's own median moving speed. At least half of the moving time is then at or above the median, so a trip that is slow throughout reads "Flowing". So when nothing crawled, the first column and the spoken text say "Moving" in place of "Flowing" (spec A7).
2. **"Stretches under 20 s join their neighbour, except stops"** does not say what a short movement between two stops joins. This plan does not count movement as standing: a short moving stretch joins a moving neighbour only, and otherwise stays. The one exception is GPS drift inside a stop, as defined in T9.
3. **"No signal" and the 20 s rule.** This plan never merges a No signal stretch, because A7 says that time is called No signal.
4. **M4 against the "No signal 2 min" line.** The line is known only after loading. This plan reserves its height always, so trips without it have 24 dp of space there.
5. **Spoken labels.** Design names each scale by its title, so "Scale in percent" becomes "Everything". L2 asks to keep labels. This plan follows the design.

## Global constraints

- No new package, permission or internet permission. `AndroidManifest.xml` does not change.
- APK under 1.6 MB (about 1.4 MB today). minSdk 26. Newer APIs behind `SDK_INT` checks.
- Lint runs as an error (`abortOnError = true`, `android/build.sh`).
- Version stays `5.1.0` / `50100` until T15, the last task of release 1 (A6). T15 sets `5.2.0` / `50200`. T22 sets `5.3.0` / `50300`.
- Every build and test runs on GitHub Actions. Nothing builds locally.
- The builder edits files only. No commit, push or workflow run. Nothing goes to `main` without the owner's yes, because a push there publishes.
- The repo is public: no personal data, local paths or device names in files.
- Motion as in "Motion" of `design.md`: until T23 one easing, `EASE`, with 100 (press), 150 (choice), 250 (settle), 300 (page); from T23 the four named springs. All instant when `V.calm`. Finger-following drags still work.
- Changed screens: distances on a 4 dp grid (2 dp inside small controls). Text sizes only 14, 16, 18, 22, 26, 32, 40, 64 sp.
- Text is never in the accent. No new colours (`Palette` only). No cards on Settings, Customize or trip page. Hairline is `Rule()`.
- Page margin 24: `Ui.kt` pads pages by 20 and rows add 4. Keep that.
- Touch target at least `max(48, 4800 / prefs.scale)` app dp; only the hit area grows.
- Screen reader roles, states and labels stay. Largest text, 150% and 200% scale and landscape must not clip anything.
- L3: no check in `tests/android.py` or `TripMathTest.kt` is removed or loosened without an equal or stronger one in the same task.

**Do not touch in any task:** recording logic (`Trip`, `Fix`, `SpeedAlert` in `TripMath.kt`, `Engine.kt`, `TripService.kt`), `WebImport.kt`, the file formats in `TripStore.kt`, preference keys in `Prefs.kt`, signing and `applicationId` in `android/app/build.gradle.kts`, `.github/workflows/android.yml`, and the web version (`index.html`, `sw.js`, `manifest.json`, `tests/dashboard.py`). Drive, dials, HUD and trip list are not redesigned.

## Modules

| File | Responsibility | Interface |
| --- | --- | --- |
| `SRC/Controls.kt` (new) | Choose-one row and flat scale | `ChooseRow`, `FlatScale`, `TextAction` |
| `SRC/TripPage.kt` (new) | One saved trip: route, time figures, graph | `TripPage(meta, padding, export, back)` as today |
| `SRC/TripMath.kt` | Pure sums, now also the trip breakdown | `breakdown`, `shares`, `scaleValue` |
| `SRC/Parts.kt` | Text, press state, switch, row, mark | `pressed`, `press`, `SwitchLine`, `Line`, `Mark` |
| `SRC/Ui.kt` | Which screen is on top, nav, motion, sheets | `Ui`, `VeloxApp` |

## New packages

None.

## Actions runs, test builds and owner steps

Run command (main session only, after committing and pushing `velox-5`):

```
gh workflow run "Build Velox" --repo enghassan101/velox- --ref velox-5 -f release=false
```

"Green" means jobs `web`, `package` and the four `android-runtime` suites pass. A run takes 15 to 20 minutes. Pictures are the artifacts `velox-screens-<suite>`. The test APK is the artifact `velox-android-preview`. The `android-runtime` job stops a suite at 20 minutes: if new checks push a suite near that, report it, do not drop checks.

| Run | After | Expected |
| --- | --- | --- |
| A | T1 | `drive` red on the M1 message, all else green |
| B | T2, T3, T4 | green |
| C | T5 to T8 | green, then **test build 1** (Settings) |
| G | T16, T17 | green, then the owner approves Customize |
| H | T23, T18 to T21 | green, then **test build 2** (Customize and motion) |
| D | T9 to T12 | green |
| E | T13, T14 | green, then **test build 3** (all of release 1) |
| F | T15 | green, then publish only on the owner's yes |

The builder cannot compile, so a compile error shows at the next run. The main session may add a run after any task.

**P0, before test build 1 (owner or main session, not the builder), A5:** with 5.1 on the real phone run `adb shell dumpsys gfxinfo com.hassanahmad.velox.preview reset`, then switch tabs 10 times, open and close a trip 5 times, scroll Settings and a long trip list twice each, drag a sheet 5 times, then `adb shell dumpsys gfxinfo com.hassanahmad.velox.preview` and record "Janky frames". Also in 5.1, note whether the stop vibration is cut off when the trip page opens. Repeat the same actions on each test build: at most 5% and no more than 5.1 (if 5.1 is over 5%, no worse, and tell the owner). Without a computer link, the owner compares by eye.

**Each test build, A6:** install over the released app, check the [Ph] items, and on any "no" publish nothing. The released APK can be installed back over it (same version code).

**Size, L1:** at each run read the `ls -l` line in the `package` job log: under 1,677,721 bytes.

---

# Release 1

### [x] T1: Add a failing test that a covered screen takes no touch
Covers: M1, L3
Depends on: none
Files: `tests/android.py` (modify)
Change:
- Add `centre(box)` and `visible(*labels)` (the set of those exact labels present in `nodes()`).
- In `suite_drive`, after the first `wait_for("Settings")` and `time.sleep(3)`: `start = wait_for("Start", True)`; `tap("Trips", True)`; sleep 1; `press(*centre(start))`; sleep 2; swipe 60 px across that point; `assert not recording(), "A tap on the empty Trips page started a trip"`; `assert not visible("Start", "Hold to stop", "HUD mode", "Velox"), "Drive controls reachable under Trips"`; `back()`.
- After the first `record(0, 3)` and its `recording()` assert: `stop = wait_for("Hold to stop")`; `tap("Trips", True)`; hold that point with `swipe(x, y, x, y, 1500)`; sleep 1; `assert recording()`; run the same `visible` assert; `tap("Settings", True)`, run it again; `back()`.
- Run the `visible` assert once on the trip page `suite_drive` opens after `hold_to_stop()`.
Test first: this task is the test. Against the 5.1 code the `drive` suite must fail with "A tap on the empty Trips page started a trip".
Do not touch: app code, the other suites.
Verify:
- Builder: `python -m py_compile tests/android.py` exits 0.
- Main session (run A): `android-runtime (drive)` fails with that message. If it passes, stop: M1 was not reproduced, report it.

### [x] T2: Covered screens take no touch and leave the screen reader order
Covers: M1
Depends on: T1
Files: `SRC/Ui.kt` (modify)
Change:
- In `VeloxApp`, `val hidden = ui.tab != "drive" || ui.trip != null || ui.customize || ui.sheet.isNotEmpty() || ui.hud`. When true, add `Modifier.clearAndSetSemantics {}` to the `Box` that holds `Drive`.
- Add `.pointerInput(Unit) { detectTapGestures {} }` (the pattern `Nav` uses) to the background `Box` of the Trips tab and of the Settings tab.
Test first: T1.
Do not touch: `Drive.kt`, trip or recording logic.
Verify:
- Builder: `git diff --stat` shows only `SRC/Ui.kt` for this task.
- Main session (run B): `drive` and `safety` green. If `safety` now fails "HUD has no words above the speed limit", that check was being met by Drive underneath: fix the HUD's own semantics in `SRC/Drive.kt` (give `OverTag` its own node); never loosen the check.

### [x] T3: One pressed, focused and disabled state for shared controls
Covers: A1, L2
Depends on: T2
Files: `SRC/Parts.kt` (modify), `tests/android.py` (modify)
Change:
- `@Composable fun pressed(source: InteractionSource): State<Float>`: on `Press` go to 1 in 100 ms; on `Release` keep 1 until it has been fully shown 100 ms, then 0 in 150 ms; on `Cancel` go to 0 at once. All instant when `V.calm`.
- `fun Modifier.pressFill(amount: () -> Float, color: Color, shape: Shape, bleed: Dp = 0.dp, focused: () -> Boolean = { false })`: draws the fill behind, `bleed` wider on each side, and when focused a 2 dp `text` outline 2 dp outside, radius `V.inner`.
- `press()` uses `pressed()` instead of `collectIsPressedAsState` with `soft(220)`.
- `Button(enabled = false)` draws at 38% opacity.
- `RoundButton`: no card fill or border at rest; 48 dp `raised` circle while pressed, icon at 92%.
- Controls replaced later still need feedback in release 1: `Choice` items and `Preview` tiles use `pressed()` (94%); `Slider` draws its thumb 2 dp larger while held.
Test first, in `tests/android.py`:
- Add `held(label, name, exact)`: read the control's pixels at rest from a raw screencap, start `adb shell input swipe x y x y 1500` with `subprocess.Popen`, wait 0.8 s, read again, `shot(name)`, wait for the process, assert the pixels differ; return both.
- In `suite_looks`, on the trip page before it is scrolled: `held("Back", "held-back")` (releasing goes back), then `tap("Last trip")` to reopen. Also assert a pixel inside the button's box, clear of the icon, equals the page background at rest and not while held (fails before: the 5.1 button is filled at rest).
- In `suite_looks`, replace the first `tap("Trips", True)` with `held("Trips", "held-tab", True)` (passes only after T4).
- Never hold "Export GPX" or "Delete": releasing would act.
Do not touch: `StopButton` and `SlideStart` in `Drive.kt` (their fill and thumb already answer).
Verify:
- Builder: `python -m py_compile tests/android.py`; `grep -n "soft(220)" android/app/src/main/kotlin/com/hassanahmad/velox/Parts.kt` finds nothing.
- Main session (run B): `looks` green, held pictures show the fill.

### [x] T4: Trip rows and nav tabs answer the finger, and the stop vibration is not cut
Covers: A1, A2
Depends on: T3
Files: `SRC/Ui.kt`, `SRC/Trips.kt`, `SRC/MainActivity.kt` (modify)
Change:
- `TripRow`: no shrink; `raised` fill, radius `V.inner`, reaching 12 dp from the screen edges.
- `Nav`: one interaction source per tab. Unchosen and pressed: 48 dp circle of `text` at 12% behind the icon. Chosen and pressed: icon and word at 94%. Label size 17 to 16 sp (also in the width measurement).
- `Ui`: add `fun show(t: TripMeta)` (same as `open` without `haptics?.open()`). In `MainActivity.onCreate`, `engine.onSaved = { ui.show(it) }`.
Test first: the `held-tab` line added in T3. Without this task the unchosen tab's pixels do not differ while held.
Do not touch: `haptics.stop()` in `StopButton`, tab switching logic.
Verify:
- Builder: `grep -n "onSaved" android/app/src/main/kotlin/com/hassanahmad/velox/MainActivity.kt` shows `ui.show`.
- Main session (run B): all suites green. Owner [Ph] on test build 1: a held row and tab change at once; a scroll starting on a row does not open it; the stop vibration is felt in full; no vibration with Haptics off.

### [x] T5: Neutral switch, row style and the choose-one row
Covers: A1, A2, M6, M7, M10, M12
Depends on: T3
Files: `SRC/Parts.kt` (modify), `SRC/Controls.kt` (create)
Change:
- `SwitchLine` (same signature): 52 x 32. Off: 1.5 border `text3`, no fill, 16 thumb `text3`, left edge at 6. On: fill and border `text`, 20 thumb `bg`, right edge at 7. Pressed: row fill, thumb 24. 150 ms. Whole row is the target, `Role.Switch`, `haptics.toggle`.
- `Line`: at least 64 tall, 12 above and below, 16 between, title 18/600, helper 16 `text2` 4 below. `Section`: 16/600 `text2`, 32 above, 12 below.
- `ChooseRow(title: String, options: List<Pair<String, String>>, value: String, modifier: Modifier = Modifier, helper: (@Composable () -> Unit)? = null, spoken: List<String>? = null, sample: (@Composable (Int, Boolean) -> Unit)? = null, onPick: (String) -> Unit)` exactly as "Choose one row" in `design.md`: 16 sp words, chosen 600 `text`, width of the 600 weight reserved, targets 48 x 48 with 12 each side, last one overhanging 12, 4 x 8 accent mark sliding in 150, three measured layouts (one line, words under title, vertical list with a 4 x 16 mark), selectable group named by the title, `Role.RadioButton`, `haptics.select()` only on a new value.
- `TextAction(text, modifier, onClick)`: 16/600 `text` in a 48 tall target, pressed fill `raised`, word at 94%.
Test first: none alone (`ChooseRow` has no caller yet); T7 proves it. The switch change shows in the `looks` pictures.
Do not touch: `Choice`, `Card`, `Slider`, `Preview`.
Verify:
- Builder: `grep -c "Role.RadioButton" android/app/src/main/kotlin/com/hassanahmad/velox/Controls.kt` is at least 1.
- Main session (run C): `package` green including lint.

### [x] T6: The flat scale
Covers: A1, A2, M7, M9
Depends on: T5
Files: `SRC/Controls.kt`, `SRC/TripMath.kt`, `android/app/src/test/kotlin/com/hassanahmad/velox/TripMathTest.kt` (modify)
Change:
- In `TripMath.kt`: `fun scaleValue(raw: Float, min: Int, max: Int, step: Int): Int`, the nearest `min + n * step` inside `min..max`.
- `FlatScale(label: String, value: Int, min: Int, max: Int, step: Int, perStep: Dp, tickEvery: Float, majorEvery: Int, tickLabel: (Int) -> String?, state: String, modifier: Modifier = Modifier, actions: List<CustomAccessibilityAction> = emptyList(), onChange: (Int) -> Unit = {}, onDone: (Int) -> Unit = {})`, drawn and behaving exactly as "Flat scale" in `design.md`: widened 24 dp past the page column each side (at most 608) with `Modifier.layout`, fixed hand (5 wide while held), edge fade, labels hidden within 6 dp of the hand and every second one when too wide; starts after horizontal slop, no fling, snap in 250, `detent(.35f)` per step, `haptics.tap()` on reaching an end and on a tap, a finger during the snap stops it; one semantics node with `contentDescription = label`, `stateDescription = state`, adjustable (`progressBarRangeInfo`, `setProgress`), left and right keys, the given actions.
Test first: `scaleSnaps` in `TripMathTest`: `scaleValue(104f, 0, 240, 10) == 100`, `scaleValue(106f, 0, 240, 10) == 110`, `scaleValue(-9f, 0, 240, 10) == 0`, `scaleValue(999f, 50, 200, 5) == 200`, `scaleValue(52f, 50, 200, 5) == 50`. Does not compile before the function exists.
Do not touch: `Slider`, `Trip`, other functions in `TripMath.kt`.
Verify:
- Builder: `grep -n "fun scaleValue" android/app/src/main/kotlin/com/hassanahmad/velox/TripMath.kt` finds one line.
- Main session (run C): unit tests and lint green.

### [x] T7: Settings, daily settings on top
Covers: M6, M7, M8, X2
Depends on: T6
Files: `SRC/Settings.kt`, `tests/android.py` (modify)
Change, order and copy from "Screen: Settings" in `design.md` and `design/1-settings.png`, rows separated by `Rule()`:
- "Settings" heading.
- Speed alert: title and "Vibrates and warns above it" left, figure (64, own text nodes for number and unit, widest width reserved) right; under them `FlatScale("Speed alert", ...)` with min 0, max `unit.full.last()`, step `unit.step`, perStep 24; ticks and labels km/h 5 and 20, mph 2.5 and 10, m/s 1 and 4; 0 labelled "Off". Apply on release: `prefs.limit = (v / unit.perMs).toFloat()` and `phone.pinChanged()` once. When off the figure is "Off" in `text2` without unit; tapping it sets `unit.first`. Clear the title text's semantics so the scale is the one node named "Speed alert". Actions "Lower alert", "Raise alert" (from Off goes to `unit.first`), "Turn off".
- `ChooseRow("Units", ...)` calling `prefs.setUnit` and `phone.pinChanged()`.
- `SwitchLine("Auto pause", "Leaves stops out of time and average", ...)`.
- `ChooseRow("Speed in other apps", Off/Bar/Float)` with the logic of the current "Pin speed" card: Bar only when `pinState("chip") != "unsupported"`; helper "In the status bar", "Over other apps", "In a small window", none for Off; when `state == "ask"` helper in `text` "Allow live notifications" or "Allow display over apps" plus `TextAction("Allow")` calling `phone.askPin(prefs.pin)`. Row "Smaller pill", "Needs an extra permission", action "Set up" as today.
- Row "Customize" with value "Classic, Orange" (chosen dial and accent name, "Custom" for custom) and `Glyphs.next`.
- Delete `Step` and the speed `BoxWithConstraints` code. Leave `Display()` and the Phone card for T8.
Test first, in `tests/android.py`:
- `suite_safety`: replace `scroll_to("Raise alert")`, `tap("Raise alert")`, `tap("Lower alert")` with: `tap("Off", True)`; `box = wait_for("Speed alert", True)`; `press(centre x - 24, centre y)`; keep `wait_for("50", True)`. Then five more taps at x - 24 one by one, assert "Off" shows (M7), `tap("Off", True)`, tap x - 24, `wait_for("50", True)`.
- `suite_looks`: on opening Settings assert the bottom of each of "Speed alert", "Units", "Auto pause", "Speed in other apps", "Customize" is above y 745 (M8).
- `suite_drive` needs no label change: "Float", "In a small window", "Over other apps" stay.
Do not touch: `GpsSheet`, `PillSheet`, the `Phone` interface, `Prefs`.
Verify:
- Builder: `python -m py_compile tests/android.py`; `grep -nE "Pin speed|Step\(" android/app/src/main/kotlin/com/hassanahmad/velox/Settings.kt` finds nothing.
- Main session (run C): `safety`, `drive`, `looks` green.

### [x] T8: Settings, size and phone rows, and the look checks
Covers: M6, M7, M8, M9, M10, M12, X1, X2, A1
Depends on: T7
Files: `SRC/Settings.kt`, `SRC/Parts.kt`, `tests/android.py` (modify)
Change:
- Section "Size": `ChooseRow("Text", ...)` over `SIZES` with samples of the letter A at 14, 18, 22, 26 sp and `spoken` = "Small", "Normal", "Large", "Extra large". "Everything": figure "100%" (32, one text node) and `FlatScale("Everything", ...)` 50..200 step 5, perStep 12, labels every 25, state "115 percent", applied on release only. When `prefs.scale != 100`, `TextAction("Back to 100%")` between title and figure (under the title when narrow) setting 100 with `haptics.select()`.
- Section "Phone": Haptics ("Off also silences the speed alert"), Keep screen on ("While tracking"), Start animation, Reduce motion, Reset settings ("Trips are kept"; "Tap again to reset" in `bad` for 3 s; during a trip title and row at 38%, helper "Stop the trip first" at full strength).
- Footnote 14 `text3`: "Version {versionName}. Trips are stored only on this phone.", name from `packageManager.getPackageInfo(packageName, 0).versionName` through `LocalContext`.
- Delete the popup menu, the four scale chips, the scale paragraph, all `Card` use in `Settings.kt`, and `WideLine` in `Parts.kt`.
- Bring the sheet code in `Settings.kt` onto the allowed sizes and the 4 dp grid (no change of content).
Test first, in `tests/android.py`:
- `suite_looks` size block: replace the menu steps with `tap("Extra large", True)`, `shot("text-larger")`, `tap("Normal", True)`. Replace the chips with taps on the box of `wait_for("Everything", True)`: x = centre + 36 for 115 (assert "115%"), then `tap("Back to 100%")` (assert "100%" and no "Back to 100%"). For 150 tap centre + 120; for 200 then tap centre + 180 (a step is 18 px at 150%). Keep all the `scale-*` pictures and return with "Back to 100%".
- After the two swipes from the top assert "Version" is visible (M8, no longer than 5.1).
- M10: at default settings, in dark before any change and once in light, count pixels within 12 of the accent (`255,106,43` dark, `224,74,10` light) above y 740 on the first Settings screenful; assert under 1% of that area.
- M12: add `suite_rules()` (reads sources, no adb; skip `prepare()` and the screenshot on failure for it) and call it from `suite_looks`. For `Settings.kt` and `Controls.kt`: literal `N.sp` and size arguments of `T(`, `Bold(`, `Num(`, `numberStyle(` are in {14,16,18,22,26,32,40,64}; literals in `soft(`, `tween(`, `animate(` are in {100,150,250,300}; numbers inside `padding(`, `PaddingValues(`, `spacedBy(`, `Gap(` are 2 or multiples of 4.
Do not touch: `Prefs` keys and ranges (a saved 115 must still apply), `Choice` (Customize uses it).
Verify:
- Builder: `python tests/android.py rules` exits 0; `grep -rnE "Popup|WideLine|listOf\(85, 100|Version 5\.1" android/app/src/main/kotlin` finds nothing.
- Main session (run C): all green. Compare the `velox-screens-looks` settings pictures with `design/1-settings.png` in dark and light. **Test build 1.** Owner [Ph]: confirms it no longer looks generic (M6); scale drag ticks and snaps; page does not resize under the finger; TalkBack adjusts both scales; largest text and 200% clip nothing. If the owner says no, release 1 stops here.

### [x] T9: Work out where the time of a trip went
Covers: A7
Depends on: none
Files: `SRC/TripMath.kt`, `android/app/src/test/kotlin/com/hassanahmad/velox/TripMathTest.kt` (modify)
Change:
```kotlin
enum class Kind { FLOWING, CRAWLING, STOPPED, NO_SIGNAL }
data class Stretch(val kind: Kind, val from: Double, val to: Double)   // seconds from the start
data class Breakdown(val stretches: List<Stretch>) {
    fun seconds(kind: Kind): Double
    val stops: List<Stretch>
}
fun breakdown(points: List<Pt>, totalSeconds: Double): Breakdown        // callers pass meta.total / 1000
fun shares(parts: List<Double>, unit: Int): List<Int>
fun timeFigure(count: Int, inSeconds: Boolean): String                  // "1:40", "19", "<1", "3 h 12"
fun timeHeading(totalSeconds: Double): String
```
How points are stored (same in `Trip.add` and in 4.2's `index.html`): a point is added when the position moved more than `max(3 m, accuracy)` (or speed over 0.8 m/s and over 3 m), and once with speed 0 when movement ends. Nothing is stored while standing still. Fixes worse than 35 m are dropped. So a long time between points is either a stop (zero speed, little movement) or missing GPS (large movement). 4.x trips follow the same rule; the browser paused location in the background, so they can hold long gaps.

Constants: stop minimum 5 s, merge under 20 s, gap 10 s, moved 50 m, still below 0.5 m/s (the app's own zero threshold).

Algorithm (three rules corrected on 2027-01-02, after trying it on recorded and made-up trips). Fewer than two points: no stretches. `end = totalSeconds`, and point times past it count as `end`, so the parts always add up to the "Total" shown. For each pair a, b with `dt = b.t - a.t` and `d` = `haversine` in metres, the first match wins:
1. `dt > 10 && d > 50`: NO_SIGNAL.
2. `a.v == 0`: still. But with poor accuracy `Trip.add` stores slow movement as speed 0. So split each run of such pairs where rule 3 would call a pair still. A part in which any point gets more than 50 m from where the part began has moved: its pairs go on to rule 4 with `s = d / dt`. The rest is still.
3. `dt > 10 && d / dt < 0.5`: still.
4. Otherwise moving, speed `s = if (dt > 10) d / dt else (a.v + b.v) / 2`.

Head (0 to first.t): if over 10 s, NO_SIGNAL; else it belongs to the first pair's stretch. Tail (last.t to end): if `last.v == 0`, still; else if over 10 s, NO_SIGNAL; else it extends the last stretch. Then:
1. Join neighbouring pieces of the same type. A moving piece under 5 s is GPS drift, and counts as still, if all of this holds: the still pieces on both sides last 5 s or more each, it ends within 5 m of the last still point before it, and the stop it joins stays within 15 m of where that stop began. Still runs of 5 s or more are STOPPED; shorter ones are moving at speed 0.
2. Median moving speed, weighted by time over the pairs from rule 4: the lowest s at which the time at or below it reaches half.
3. Moving pieces: CRAWLING if `s < median / 2`, else FLOWING. Join equal neighbours.
4. While a FLOWING or CRAWLING stretch under 20 s has a FLOWING or CRAWLING neighbour, take the shortest one, give it the kind of its longer such neighbour, and join. STOPPED and NO_SIGNAL never change.

Stretches are in order, touch each other, start at 0 and end at `end`. A stop's place on the route is `nearest(points, stretch.from)`.

Rounding (`shares`): `parts` are seconds in the order flowing, crawling, stopped, no signal; `unit` is 1 when the total is under 600 s, else 60. Total count = floor(sum / unit). Floor each part, give the leftover units one at a time to the largest remainders, ties in list order. The result sums to the total count, which matches the floor that `clock()` uses for "Total".

Text: under 600 s, `timeFigure` is "m:ss" and the heading "Where 2:10 went". Else minutes: "<1" for a present part of 0, "19", and from 60 up "3 h 12"; heading "Where 28 minutes went" or "Where 5 h 06 min went". The page appends " min".

Test first, new tests in `TripMathTest` (they do not compile before the change):
`stopIsAZeroPointThenSilence`, `underFiveSecondsIsNoStop`, `driftWhileStandingIsOneStop`, `gapThatMovedIsNoSignalNeverAStop` (with speed above 0 and equal to 0 before the gap), `gapAtTheSamePlaceIsAStop`, `slowCreepWithFewPointsIsMoving`, `shortMovingStretchesJoinMovingNeighbours`, `movementBetweenStopsIsNotStopped`, `crawlingIsUnderHalfTheMedian`, `startAndEndAreCounted`, `longBackgroundGapLikeAnImportedTrip`, `sharesAddUp` (ties included), `figuresAndHeadings`, and `recordedDrivesAddUp` (replay the drives in `trips.txt` as `matchesVelox4` does; for each, stretches are contiguous and sum to `end`, and `shares` sums to the floor).
Do not touch: `Trip`, `Pt`, `Fix`, `trips.txt`, `TripStore.kt`. Nothing new is stored.
Verify:
- Builder: `grep -nE "fun (breakdown|shares)" android/app/src/main/kotlin/com/hassanahmad/velox/TripMath.kt` finds both; `git diff --stat` shows only these two files for this task.
- Main session (run D): unit tests green in `package`.

### [x] T10: New trip page layout in its own file, steady while loading
Covers: M4, M12, A7
Depends on: T5
Files: `SRC/TripPage.kt` (create), `SRC/Trips.kt` (modify), `tests/android.py` (modify)
Change:
- Move `TripPage`, `Route` and `Graph` from `Trips.kt` to `TripPage.kt`; make `dated` and `hour` `internal`. `Heading` subtitle 17 to 16.
- Order as "Screen: Trip page" in `design.md`: back left and pencil right (48); name 32; date line 16 `text2`; route 160 tall with 16 padding (`Projection` fitted to the real width, old drawing kept until T11, no card, no legend); hairline; graph (old drawing, 132 tall); hairline; Distance, Average, Top speed; hairline; Highest point, Moving, Total (label 14, figure 32, own composable; three columns, wrapping to two then one at large sizes); rows "Export GPX" and "Delete trip" in `bad` ("Tap again to delete" for 3 s). Rename keeps the 5.1 logic.
- Loading: name, date and stats at once; route and graph areas held empty at their final height; Highest point "--"; Export disabled. Content fades in over 150.
- Fewer than two points (from `meta.mini`) or an unreadable route: no route or graph areas, one line "No route was recorded for this trip". Delete and rename work.
Test first, in `tests/android.py`: `suite_drive` and `suite_upgrade` use `tap("Delete trip", True)` and `scroll_to("Delete trip", low=815)` instead of "Delete" (fails before: no such label). In the new app, replace `wait_for("Total")` as the "page is open" signal with `wait_for("Distance")`, followed by `scroll_to("Total", low=815)` where "Total" is below the screen. Calls made in the old web app stay. In `suite_upgrade`, assert "Distance" has the same top before and after `wait_for("Route coloured by speed")`.
Do not touch: `TripRow`, the trip list, `Engine.route`, GPX.
Verify:
- Builder: `python -m py_compile tests/android.py`; `grep -nE "fun (TripPage|Graph|Route)\b" android/app/src/main/kotlin/com/hassanahmad/velox/Trips.kt` finds nothing.
- Main session (run D): `drive`, `upgrade`, `looks` green.

### [x] T11: Route with stops, and "Where N minutes went"
Covers: A7, X4
Depends on: T9, T10
Files: `SRC/TripPage.kt`, `SRC/Theme.kt`, `tests/android.py` (modify)
Change:
- Route drawing as the "Route" table in `design.md`: flowing 4 solid `text`; crawling 4 `text3` dashed 6/4; no signal 2 dotted 2/6 straight between the ends; stop ring 2.5 `accent`, fill `bg`, radius `clamp(4 + sqrt(seconds) / 2.1, 5, 14)`, large ones first; selected stop (the longest by default) outer ring at radius + 5 and dot at radius - 1; start ring 5; end dot 6; scale bar kept. Content description "Route of the trip".
- Time figures as "Time figures" in `design.md`: heading from `timeHeading`; columns Flowing ("Moving" when nothing crawled), Crawling, "1 stop" or "N stops", each figure 40 with "min" and a swatch (line, three vertical lines, ring); a kind with no time has no column; a line "No signal 2 min" under them when present (its height always reserved). While loading, the same three columns are laid out invisible. Numbers keep one width. No wording praises speed.
- Delete `Palette.ramp` in `Theme.kt`.
Test first, in `tests/android.py`:
- Add `stand(step, seconds)`: repeats the `geo fix` of that step with speed 0 every 1.2 s for that long. In `suite_looks` make the first recording `record(0, 8)`, `stand(8, 14)`, `drive(9, 17)`; on the trip page assert "Where ", "Flowing" and "1 stop" are shown.
- `suite_upgrade`: wait for "Route of the trip"; replace the "more than one colour" check with a stronger one on one screencap of that box: over 300 pixels differ from the corner pixel, and each of five equal vertical slices of the middle 80% holds some.
Do not touch: `breakdown` (a wrong figure is fixed in `TripMath.kt` together with a new unit test), trip files.
Verify:
- Builder: `python -m py_compile tests/android.py`; `grep -rn "ramp(" android/app/src/main/kotlin` finds nothing.
- Main session (run D): `looks` and `upgrade` green; trip pictures match `design/3-trip.png` in dark and light.

### [x] T12: The graph shows stops and crawling, and scrubbing shows where
Covers: A7, A2, M5, M12
Depends on: T11
Files: `SRC/TripPage.kt`, `tests/android.py` (modify)
Change, as "Graph" and "Graph gestures" in `design.md`:
- x is time over `end`, y speed up to `meta.max`; line 2 `text`, baseline 1 `line`; stop band `accent` 20% (selected 55%) plus 3 dp bar, at least 2 wide; crawling hatch `text2` 80% every 5 dp, at least one line; no signal: no curve, dotted `text3` baseline; 2 dp kept between close bands. Start and end clock times (14) under it. Keep the zero holding of the current code so the line is 0 through a stop.
- Readout line 24 tall, 18/600: default "Longest stop 0:45" centred over it inside the margins, or "Drag to explore" in `text3`. A touch within 24 dp of a stop's centre (nearest wins) selects it on graph and route and it stays. Drag after horizontal slop: line, dot, dot on the route; readout "8:14 AM · 52 km/h", "Crawling · ...", "Stopped 0:45 · 8:14 AM", "No signal · 8:14 AM"; on lift or cancel everything returns to how it was before.
- Haptics: `detent(.6f)` on entering a stop, else `detent(.3f)` each 4 dp of marker movement, nothing while still.
- M5: in portrait, while dragging, if the route is scrolled out of view, pin a copy 120 tall on `bg` with a hairline at the top until the finger lifts. No scroll or layout shift. No copy in landscape.
- Screen reader: one node "Speed over time, up to 97 km/h. 19 minutes flowing, 6 crawling, 3 stopped in 5 stops", actions "Next stop" and "Previous stop" announcing "Stop 3 of 5, 0:45, at 8:14 AM".
- Add `TripPage.kt` to `suite_rules()` for sizes, durations and the 4 dp grid.
Test first, in `tests/android.py` `suite_looks`: assert "Longest stop" shows on the trip page (fails before). Scroll the graph into view. Start a slow swipe with `Popen` from 10% to 30% of the graph width over 3000 ms (clear of the stop); midway take `graph-held` and assert a readout containing " · " is present; after it ends assert "Longest stop" is back.
Do not touch: `breakdown`, the route's look from T11.
Verify:
- Builder: `python -m py_compile tests/android.py`; `python tests/android.py rules` exits 0.
- Main session (run D): all green; `graph-held` shows the dot on the route. Owner, on test build 3, [Ph]: ticks while dragging, none while still, none with Haptics off; a tap on a stop marks both; real trips (also an imported one) read truthfully; TalkBack steps through stops.

### [x] T13: The needle logo in the app and on the launcher
Covers: A8
Depends on: none
Files: `SRC/Parts.kt`, `android/app/src/main/res/drawable/mark.xml`, `android/app/src/main/res/drawable/mark_mono.xml` (modify)
Change, paths from "Logo A" in `design.md`:
- `mark.xml` and `mark_mono.xml`: remove the `group`; paths `M28.8 34.05H42.1L52.32 63.45L48.68 73.95H47Z` and `M77.6 34.05H79.2L59.25 73.95H51.55Z`. Colours `#F4F3F0` and `#FF6A2B`; mono both `#FFFFFF`.
- `Mark`: left `M14 22H33L47.6 64L42.4 79H40Z` in `text`, needle `M83.7 22H86L57.5 79H46.5Z` in `accent`, on a field where x 14..86 fills the width (scale `width / 72`, translate -14, -14.5).
- `launcher.xml` and `@color/icon` (`#0C0C0B`) already fit; leave them.
Test first: no behaviour to assert. The check is the `looks` pictures `app-list`, the header and `pill-light`, which show the old mark before.
Do not touch: `ic_trip.xml`, `blank.xml`, themes, manifest.
Verify:
- Builder: `grep -rnE "M30 38H40\.8|M69\.2 30H80" android/app/src/main` finds nothing.
- Main session (run E): pictures match `design/5-logo-final.png` in the header, on the launcher and with Pill start.

### [x] T14: Same mark for stores and README
Covers: A8
Depends on: T13
Files: `fastlane/metadata/android/en-US/images/icon.png` (replace), `README.md` (modify)
Change: render a 512 x 512 PNG of the central 72 x 72 of the 108 canvas (background `#0C0C0B`, the two paths and colours of T13), anti-aliased, with a temporary script outside the repo using only Python's standard library. Add the image at the top of `README.md`, 96 wide.
Test first: the current file shows the old mark.
Do not touch: screenshots (T15), other store texts.
Verify:
- Builder: `python -c "import struct;d=open('fastlane/metadata/android/en-US/images/icon.png','rb').read();assert d[:8]==b'\x89PNG\r\n\x1a\n' and struct.unpack('>II',d[16:24])==(512,512)"` exits 0; open the image and compare with `docs/design/5-logo-final.png`; `grep -n "images/icon.png" README.md` finds one line.
- Main session (run E): green. **Test build 3.** Owner [Ph]: launcher and themed icon recognisable; airplane mode with location on, nothing missing; 150%, 200%, largest text, landscape; the P0 actions repeated (A5).

### [x] T15: Version 5.2.0 and release texts
Covers: A6, L1
Depends on: T14, T21, owner's yes on test build 3
Files: `android/app/build.gradle.kts`, `README.md` (modify), `fastlane/metadata/android/en-US/changelogs/50200.txt` (create), pictures in `fastlane/metadata/android/en-US/images/phoneScreenshots/` and `screenshots/app-*.png` (replace from run E artifacts)
Change: `versionCode = 50200`, `versionName = "5.2.0"`. README and any text under `fastlane/metadata` that says "route coloured by speed", "Settings > Driving", "Settings > Text and display", or uses old Settings names: describe the new trip page, Settings and Customize, without its search field. No claim to be the only app with such a graph. No mention of Orion.
Test first: `grep -rni "coloured by speed" README.md fastlane` finds lines before.
Do not touch: `applicationId`, the signing block.
Verify:
- Builder: that grep finds nothing; `grep -n "versionCode = 50200" android/app/build.gradle.kts` finds one line.
- Main session (run F): green, APK under 1.6 MB, signing check passes. Publish only after the owner says so.

---

# Customize (release 1, done after T8 and before T9)

### [x] T16: Customize opens on a live dial, four styles and the accents
Covers: M11, M12, M6, X3, A1, L2
Depends on: T8
Files: `SRC/Customize.kt`, `tests/android.py` (modify)
Change, as "Screen: Customize" in `design.md` and `design/2-customize.png`: fixed header (back 48, "Customize" 32); large dial 286 wide that scrolls, with a 56 dp live dial fading into the header once under half is visible (hidden from screen readers); four named thumbnails (only the chosen one uses the accent, others drawn with a palette whose accent is `text`; two per line below 340 dp; pressed 94%; Minimal shows number and unit and the helper "Tap the speed while driving to switch back"); hairline; "Accent" with its name, nine 28 dp dots in 48 dp targets, 5 + 4 (one line only if nine fit), sliding mark, pressed 86%, radio buttons named as today ("Custom colour"); Hue and Strength sliders when Custom. Both dials use `dial()` at 41% of the range. Glow uses `glow()`, 60% as strong on light. Delete the search field, `Option.words`, `DialCard` and `AccentCard`. The other cards stay for T17.
Test first, in `suite_looks`: replace `wait_for("Search options")` with `wait_for("Customize")` and `wait_for("Classic", True)`; assert "Search options" is absent (fails before). Replace the search block with `scroll_to` for each of "Accent", "Theme", "Background", "Font", "Corner rounding", "Glow", "Dial range", "Start control", "Trip stats"; keep `tap("Lime")`, its picture and `tap("Custom colour")`.
Do not touch: `Dial.kt` drawing, `Prefs`.
Verify:
- Builder: `python -m py_compile tests/android.py`; `grep -n "Search options" android/app/src/main/kotlin/com/hassanahmad/velox/Customize.kt` finds nothing.
- Main session (run G): green.

### [x] T17: Customize rows, and the old controls go
Covers: M11, M6, M7, M12, A1
Depends on: T16
Files: `SRC/Customize.kt`, `SRC/Parts.kt`, `tests/android.py` (modify)
Change: rows after the accent: `ChooseRow` Theme, Background (`backgroundName`), Font; "Corners" with its word (0 "Square", 1 to 14 "Soft", 15 to 29 "Rounded", 30 to 40 "Round"), `FlatScale` 0..40 step 1, perStep 6, ticks 2, major 10, live, and the two-shape sample ("Export GPX" filled `text`, "HUD" filled `raised`, not tappable, hidden from screen readers); `SwitchLine` "Glow" ("Soft light behind the dial") and, when on, a "Glow strength" scale 0..100 step 5, perStep 12, live; section "Drive screen": "Dial up to", "Start", "Trip stats", "Compass", "Last trip". The `Slider` thumb becomes the 4 x 28 `text` hand with a 1.5 `bg` outline. Delete `Card`, `Choice`, `Preview` from `Parts.kt` and the old cards and `screen()` from `Customize.kt`. Add `Customize.kt` to `suite_rules()`.
Test first, in `suite_looks`: from the top, after exactly two `swipe(206, 760, 206, 160, 1200)`, assert "Last trip" is visible (fails before: the page is about 3 screens). In T16's label list use "Corners", "Dial up to", "Start". Use `scroll_to("Slide", low=815)` and `scroll_to("Pill", low=815)` if they sit near the end. Keep the dark theme assert at `pixel(8, 700)`.
Do not touch: saved values (every option still applies unchanged). If two swipes do not reach the end, report it: spec X3 then keeps the search field.
Verify:
- Builder: `python tests/android.py rules` exits 0; `grep -rnE "\b(Card|Choice|Preview)\(" android/app/src/main/kotlin` finds nothing.
- Main session (run G): green; pictures match `design/2-customize.png`; owner approves (M11).

---

# Motion (release 1, done after T17 and before T9)

### [x] T23: Springs in place of fixed lengths
Covers: M3, M12, A1, L2
Depends on: T17
Files: `SRC/Parts.kt`, `SRC/Controls.kt`, `SRC/Ui.kt`, `SRC/Drive.kt`, `tests/android.py` (modify)
Change, as "Motion" in `design.md`:
- In `Parts.kt` the four springs as named functions beside `soft()`, each a `snap()` when `V.calm`: `pressSpring`, `choiceSpring`, `settleSpring`, `pageSpring`, generic so that they serve Float, Dp and IntOffset with a fitting visibility threshold.
- `pressed()`: goes down and comes back on the press spring, a quick tap still shows for 100 ms, and values may pass 0 and 1 slightly: every reader of it must accept that (no negative size, alpha or radius).
- Mark in `ChooseRow` and switch thumb on the choice spring, `FlatScale` snap on the settle spring. The value reported never depends on the overshoot.
- Nav fill: two edges with their own springs. The name and icons stay readable while it stretches, also in the landscape rail.
- Slide to start: a tap moves the handle by 24 dp and lets it spring back, with one `haptics.tap()`. It never starts a trip.
Test first: in `suite_rules`, literals in `spring(` outside `Parts.kt` are an offence, except the nav's two edges.
Do not touch: dial needle movement, the opening animation, the ring opening into the dial, `StopButton`.
Verify:
- Builder: `python tests/android.py rules` exits 0.
- Main session (run H): all green. Owner [Ph]: controls give way and settle, nothing wobbles while being read; the frame figures stay within A5.

### [x] T18: Tabs change cleanly and keep their place
Covers: M2, M3
Depends on: T23
Files: `SRC/Ui.kt`, `SRC/Trips.kt`, `tests/android.py` (modify)
Change: create the Settings `ScrollState` and the trip list `LazyListState` in `VeloxApp` above the early returns, and pass the list state to `Trips`. Tabs slide by their place in the nav on the page spring, as "Tabs" under "Motion" in `design.md` says: full width in, a quarter out with a fade, each page on its own `bg`, up and down in landscape. Drive stays composed, and its dial keeps running only while it can be seen.
Test first, in `suite_looks`: swipe Settings up once, note the top of "Reduce motion" (swipe once more if it is not visible), `back()`, `tap("Settings", True)`, assert the same top within 4 px (fails before).
Do not touch: nav drawing, side pages.
Verify:
- Builder: `python -m py_compile tests/android.py`.
- Main session (run H): green. Owner [Ph]: no dial between tabs; the list keeps its place after a delete and after turning the phone.

### [x] T19: Motion can be interrupted and never hides a working control
Covers: M3
Depends on: T18
Files: `SRC/Ui.kt`, `SRC/Drive.kt`, `tests/android.py` (modify)
Change: pages and sheets on the page spring, the page below moving a quarter of the width along; tab, page and sheet transitions continue from the current position when reversed; a second tap while a trip page opens opens nothing more. A touch while `motion.intro < 1` sets it to 1 and is consumed, so no invisible Start reacts. Remaining `Ui.kt` durations become springs, or 100 and 150 for fades; the dial timings in `Drive.kt` stay.
Test first, in `suite_drive`: force-stop, launch, press where "Start" lies at once and assert not recording. On a trip row send `input tap x y; input tap x y` in one `adb shell`, then one `back()` must show the trip list. These may already pass before the change, depending on timing; say in the report whether they could be made to fail.
Do not touch: `StopButton`, dial movement.
Verify:
- Builder: `python -m py_compile tests/android.py`.
- Main session (run H): `drive` green. Owner [Ph]: movement starts at once, settles fast, reverses without a jump.

### [x] T20: Pages and sheets follow the back gesture
Covers: A3
Depends on: T2
Files: `SRC/Ui.kt` (modify)
Change: add `PredictiveBackHandler(enabled = !ui.hud && (ui.trip != null || ui.customize || ui.sheet.isNotEmpty()))` after the existing `BackHandler`. Page: offset right by progress x half its width for either edge, black scrim behind at 32% x (1 - progress). Sheet: down by progress x half its height, scrim fading with it. Completed: finish closing on the page spring, then `ui.back()`. Cancelled (`CancellationException`): return on the settle spring, page stays. Without progress events the page closes as in 5.1.
Test first: gesture progress cannot be driven on the emulator; the existing `back()` checks are the guard.
Do not touch: back on Drive (`activity.leave()`, B13), HUD.
Verify:
- Builder: `grep -n "PredictiveBackHandler" android/app/src/main/kotlin/com/hassanahmad/velox/Ui.kt` finds the use.
- Main session (run H): `drive` green. Owner [Ph]: the page follows, cancel returns, button navigation unchanged.

### [x] T21: Sheets follow the finger
Covers: A4, A1
Depends on: T20
Files: `SRC/Ui.kt`, `tests/android.py` (modify)
Change: in `Sheet`, a `NestedScrollConnection` so a downward drag anywhere moves the sheet once its content is at the top, otherwise the content scrolls first; release closes beyond a third of the height or faster than 800 dp/s, else returns on the settle spring from where it is; the scrim follows; a new finger takes over. Handle pressed: `track` to `text3`.
Test first, in `suite_drive` on the GPS sheet, before its existing `back()`: a 500 ms downward swipe of 60 px from the middle leaves "Update rate" shown; a 200 ms swipe of 400 px from the middle removes it (fails before: only the handle drags). Then reopen with `tap("GPS ±")` so the existing `back()` still closes a sheet and does not leave the app.
Do not touch: sheet contents.
Verify:
- Builder: `python -m py_compile tests/android.py`.
- Main session (run H): green. **Test build 2.** Owner [Ph]: sheet feel, the P0 actions repeated, every control answers a touch.

### [-] T22 (dropped): Version 5.3.0 and release texts
Covers: A6, L1
Depends on: T19, T21, owner's yes on test build 4
Files: `android/app/build.gradle.kts`, `README.md` (modify), `fastlane/metadata/android/en-US/changelogs/50300.txt` (create), screenshots replaced from run H
Change: `versionCode = 50300`, `versionName = "5.3.0"`; README and changelog describe the back gesture and sheets in plain words.
Test first: `grep -n "versionCode = 50200" android/app/build.gradle.kts` finds a line before.
Do not touch: `applicationId`, the signing block.
Verify:
- Builder: `grep -n "versionCode = 50300" android/app/build.gradle.kts` finds one line.
- Main session (run I): green, APK under 1.6 MB. Publish only after the owner says so.

## Coverage

| Requirement | Tasks |
| --- | --- |
| A1 | T3, T4, T5, T6, T8, T16, T17, T21 |
| A2 | T4, T5, T6, T12 |
| A3 | T20 |
| A4 | T21 |
| A5 | P0, test builds |
| A6 | test builds, T15 |
| A7 | T9, T10, T11, T12 |
| A8 | T13, T14 |
| A9 | left out on purpose |
| M1 | T1, T2 |
| M2 | T18 |
| M3 | T19, T23 |
| M4 | T10, T11 |
| M5 | T12 |
| M6 | T5, T7, T8, T16, T17 |
| M7 | T5, T6, T7, T8, T17 |
| M8 | T7, T8 |
| M9 | T6, T8 |
| M10 | T5, T8 |
| M11 | T16, T17 |
| M12 | T5, T8, T10, T12, T16, T17 |
| X1 | T8 |
| X2 | T7, T8 |
| X3 | T16, T17 |
| X4 | T11 |
| L1 | size check at every run, T15, T22 |
| L2 | T3, T5, T6, T8, T12, T16, test builds |
| L3 | T1 and every task that edits `tests/android.py` |
| B1 to B15 | the four suites at every run, owner checks at test builds |
