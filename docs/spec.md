# Velox: UI and interaction upgrade

Baseline: release 5.1.0 (version code 50100). Kotlin file names below are in the app's source under `android/app/src/main/kotlin/`.

Proof tags: **[E]** emulator test, **[P]** picture reviewed by eye, **[Ph]** release build on a real phone. The emulator renders in software, so it cannot prove smoothness, touch feel or haptics.

## Problem

The owner of Velox, an offline GPS speedometer, has used 5.1 on a phone and finds that the app does not answer the finger well and looks generic and template-built, most of all in Settings. There is no workaround: the app is used as it is. The code agrees in part. Several controls have no pressed state, sheets and the back gesture barely follow the finger, and Settings mixes many kinds of boxes and controls. No stutter, crash or wrong reading has been reported.

## Verdict

**GO**, with one condition. The touch and navigation gaps are visible in the code and can be fixed and tested. The main risk is that "looks generic" is a matter of taste: every rule below can pass and the owner may still dislike the result. So no Settings or Customize code is written before the owner has approved a picture of the new design. The owner approved the pictures in `docs/design/` on 2027-01-01.

## Scope

Interaction across the whole app, the look and structure of Settings and Customize, a trip graph that explains the drive, and a new logo. Delivered in slices, each shippable and testable alone:

| Slice | Content | Items |
| --- | --- | --- |
| 1 | Covered screens take no touch | M1 |
| 2 | Every control answers the finger | A1, A2 |
| 3 | Settings (main piece; design approved first) | M6 to M10, M12, X1, X2 |
| 4 | Customize | M11, X3 |
| 5 | Navigation and motion | A3, A4, M2, M3 |
| 6 | Trip page and its graph | M4, M5, A7, X4 |
| 7 | Logo | A8 |
| 8 | Store listing, later and only when the owner says so | A9 |

A5, A6 and L1 to L3 apply to every slice. A published slice also updates the README and screenshots.

## Non-goals

- Anything that needs a network: internet permission, map tiles, web fonts, accounts, sync, analytics.
- New features other than A7, and new screens, dials, accents or themes. Regrouping what exists is allowed.
- Decorative animation, such as a trip row growing into its page, a route drawing itself or rolling digits.
- Redesigning the drive screen, dials, HUD or trip list. They get touch feedback and the new logo only.
- Replacing the floating bottom bar.
- Sound, delete undo, animated theme changes, draggable switch thumbs.
- A "Back up all trips" button, translations, web version changes.
- Any change to speed or distance measurement, or to how trips and settings are stored.

## Baseline to keep

| ID | Behaviour that must survive | Covered today by |
| --- | --- | --- |
| B1 | A new build installs over 5.x as an update; trips, names and settings survive; the import from 4.x works | `upgrade` |
| B2 | Everything works offline; the app has no internet permission | manifest |
| B3 | Recording continues with the screen off or another app in front; a trip cut short is saved on the next launch | `drive` |
| B4 | After 5 s without a good fix the speed shows `--` and the status "No signal", never 0, also in the notification | `safety`, unit tests |
| B5 | Above the limit, dial and HUD say "Over N" in words, the notification says so, and the phone vibrates even with another app in front (unless Haptics is off) | `safety`, unit tests |
| B6 | Stopping needs a hold; a short tap shows a hint; a screen reader can stop with one action | `drive` (hold only) |
| B7 | Units change in Settings only; touching the dial never changes them; tapping the speed switches the minimal view | `safety` (units) |
| B8 | One swipe up goes home; the status bar stays hidden | `drive`, `looks` |
| B9 | Theme System follows the phone, also while open; a fixed theme is remembered | `drive`, `looks` |
| B10 | Rename is kept, delete needs two taps, GPX export works, trips under 50 m are not kept | `drive` (rename, delete) |
| B11 | Pinned speed: status bar chip (Android 16 or later), small window, floating pill, or off | `drive` (window, pill) |
| B12 | HUD is mirrored, sideways and at full brightness; back leaves it | `drive` (partly) |
| B13 | Back closes the top page, then returns to Drive; on Drive it leaves the app running | `drive` (partly) |
| B14 | The bottom bar floats, hides on scrolling down, returns on the way up, and stays put with a screen reader; a side rail replaces it in landscape | pictures |
| B15 | Settings shows the installed version and says that trips stay on the phone | pictures |

## Delta

### ADDED

**A1. Every control answers a touch.** Reason: tabs, switches, segmented choices, preview tiles and accent swatches show nothing until release (`Ui.kt`, `Parts.kt`, `Customize.kt`). Proof: [E] picture taken while held, [Ph] feel.
- Given any tappable control, When a finger rests on it, Then it changes visibly within 150 ms and holds the change until release.
- Given a quick tap, When the finger lifts at once, Then the change is still visible for at least 100 ms.
- Given a finger that lands on a control and then scrolls, When the page moves, Then the control returns to rest and does not act.
- Given a disabled control (Reset during a trip, Export before the route has loaded), When touched, Then it does not react as if pressed and looks disabled.
- Given Reduce motion, When a control is pressed, Then the change appears at once, without animation.

**A2. Haptics match what happens.** Reason: sliders tick but scrubbing the trip graph is silent. Proof: [Ph].
- Given the speed graph, When the finger drags and the marker moves, Then light ticks follow, no closer than 35 ms apart, and none while the finger is still.
- Given any switch, choice or step button, When its value changes, Then there is one haptic; tapping the value already chosen gives none.
- Given a trip long enough to save, When the stop hold completes, Then the stop vibration is felt in full before or despite the trip page opening. (Unverified whether 5.1 cuts it off; check first.)
- Given Haptics off, When any of the above happens, Then the phone does not vibrate.

**A3. The back gesture follows the finger.** Reason: the app opts in to Android's back callback but pages move only after release. Proof: [E] back still works, [Ph] following.
- Given a trip page, Customize or a sheet on a phone that reports gesture progress, When a back swipe is dragged, Then the page moves with it.
- Given that drag, When it is cancelled, Then the page returns from where it is and stays open.
- Given an older Android or button navigation, When back is pressed, Then the page closes as in 5.1.
- Given the Drive screen, When back is used, Then B13 holds, including the small window.

**A4. Sheets follow the finger.** Reason: only a 30 dp handle drags, and an early release jumps back. Proof: [E] closes and stays, [Ph] feel.
- Given a sheet scrolled to its top, When dragged down from anywhere on it, Then it moves with the finger.
- Given a sheet scrolled part way, When dragged down, Then the content scrolls first and the sheet does not close.
- Given a short, slow drag, When released, Then the sheet animates back from where it is; Given a long drag or a quick flick, Then it closes.

**A5. Smoothness does not get worse.** Reason: new feedback and motion must not cost frames. Proof: [Ph], frame statistics from Android over a fixed list of actions (switch tabs, open and close a trip, scroll Settings and a long trip list, drag a sheet).
- Given 5.1 measured first on the same phone, When the new build runs the same actions, Then slow ("janky") frames are at most 5% and no more than in 5.1.
- Given 5.1 already exceeds 5%, When compared, Then the new build is no worse and the figure is reported to the owner.

**A6. The owner tries a build before it is published.** Reason: a push to `main` publishes, and feel cannot be judged on the emulator.
- Given a finished slice, When a test build is made with a manual run with release off, Then the owner installs it over the released app and passes the [Ph] checks before anything reaches `main`.
- Given a test build, When it is installed, Then it keeps the released version code, so the released APK can be installed back over it without losing trips.
- Given a failed check, When the owner says no, Then nothing is published and the released app can be restored with all trips.

**A7. The trip graph says where the time went.** Reason: the 5.1 graph only repeats speed over time. In the speedometer and trip apps looked at, some list moving and stopped time as totals, and none was found that shows on the graph and the route where a drive flowed, crawled and stood still. Not finding one is not proof that none exists, so no public text may claim to be the only one. Proof: unit tests on recorded drives, [P], [Ph].
- Given a saved trip, When its page opens, Then it states the minutes flowing, crawling and stopped and the number of stops. Time without a signal is stated as well when there is any, and all of them add up to the total time shown.
- Given the rules, Then stopped is standing still for 5 s or more, crawling is moving at under half of the trip's own median moving speed, and flowing is the rest. Stretches under 20 s join their neighbour, except stops.
- Given a stop on the graph, When it is touched, Then its length is shown and the same stop is marked on the route.
- Given time without a GPS fix in which the position moved, When the trip is read, Then that time is called "No signal" and is never counted as a stop.
- Given a trip saved by 5.1 or imported from 4.x, When opened, Then it gets the same graph, with nothing stored anew.
- Given a trip without stops, When opened, Then no empty group is shown.
- Given a trip in which nothing counts as crawling, such as one that is slow throughout, When opened, Then the time in motion is called "Moving", not "Flowing", because there is nothing faster to compare it with.
- Given a colour-blind reader or a screen reader, When reading the graph, Then the three kinds differ by pattern and words, not by colour alone.
- Given any trip, When described, Then nothing praises speed or suggests driving faster.

**A8. A logo that belongs to Velox.** Reason: two slanted bars forming a V could belong to any product. An orange needle on a dial is ruled out: another open source speedometer uses it. Approved on 2027-01-01: option A in `docs/design/4-logo.png`, a V whose right stroke is a tapering needle in the accent. Proof: [P].
- Given the approved mark, When shown at 36 dp, on a launcher, in one colour and on light and dark, Then it is still recognised.
- Given the new mark, When a build is made, Then launcher icon, themed icon, header, start screen with Pill or Slide, store icon and README show the same one. The notification icon shows it too: it turned out to be the old mark. The launch screen stays without a logo.

**A9. Ready for Orion Store.** Reason: the owner wants to list the app there later. Checked on 2027-01-01 in Orion's own repositories: it lists open source apps, downloads the APK from GitHub Releases, and a person reviews each entry, including that the submitter owns the repository. Proof: a filled draft, checked against Orion's guide.
- Given a release, When the entry is prepared, Then name, description, category, package name, icon and screenshots are complete, and every picture is a direct link to an image file.
- Given the package name `com.hassanahmad.velox.preview`, When listed, Then it stays as it is: changing it would make a separate app that cannot update the installed one.
- Given the draft, When it is ready, Then it is sent only after the owner says so, from the owner's own account.

### MODIFIED

**M1. A covered screen takes no touch.** Reason: Drive stays composed under the tabs, and the empty Trips page handles no touch (`Ui.kt`, `Trips.kt`), so a tap there can reach Start. Found by reading the code, not yet reproduced. Proof: [E], written first and run against 5.1.
- Given a fresh install with no trips, When the Trips page is tapped or swiped where the Start control lies on Drive, Then no trip starts.
- Given the first trip is recording and Trips is open, When a finger is held where Stop lies on Drive, Then recording continues.
- Given any page over Drive (Trips, Settings, Customize, trip page, sheet, HUD), When a screen reader moves through it, Then no Drive control is reached.

**M2. Tabs change cleanly and remember their place.** Reason: both tab pages fade over Drive, and their scroll position is lost on leaving. Proof: [E] position, [P] and [Ph] fade.
- Given Settings or Trips scrolled down, When another tab is opened and this one reopened, Then it is where it was left, also after opening a trip or turning the phone.
- Given a switch between Trips and Settings, When any frame of it is inspected, Then no part of the dial shows through.
- Given a scrolled trip list, When a trip is deleted, Then the list returns near the same place, not to the top.

**M3. Motion can be interrupted and never hides a working control.** Reason: smoothness includes changing your mind; during the opening animation the Start control is invisible but can be tapped. Proof: [E], [Ph].
- Given any page or sheet in motion, When reversed (another tab, back, drag), Then it continues from where it is, without a jump.
- Given a quick double tap on a trip row, When the page opens, Then only one opens and one back closes it.
- Given the opening animation, When the screen is touched where Start will be, Then the animation finishes at once and no trip starts from an invisible control.
- Given a tab or page that is changing, When it moves, Then it moves to or from the side where it lies, and things that move run on springs that keep their speed when interrupted (asked for by the owner on 2027-01-01).
- Given any navigation, When it begins, Then movement starts within 100 ms and has visibly arrived within 400 ms (5.1 takes up to 420 ms).

**M4. The trip page holds still while loading.** Reason: route and graph appear late and push the page. Proof: [E], [Ph].
- Given a long trip, When its page opens, Then nothing already on screen moves when the route and graph arrive.
- Given a trip with fewer than two points, When opened, Then no empty graph is left and nothing jumps.

**M5. Scrubbing shows where it happened.** Reason: with the graph in view, the top of the route can be off screen. Proof: [E] picture while held.
- Given a 412 x 850 dp portrait screen at 100% or 150% scale, When a finger is on the graph, Then the marker on the route is on screen, also for a tall route.
- Given 200% scale or landscape, When both cannot fit, Then time and speed at the finger stay readable.
- Given the finger lifts or the system takes the gesture, Then the page is as it was before.

**M6. Settings speaks one visual language.** Reason: every group is a bordered card with boxed controls inside, while trips and drive stats use plain separators. Proof: [P] approved by the owner.
- Given Settings and Customize, When compared with the trip list and drive stats, Then groups and rows are separated the same way.
- Given a control with its own filled shape, When shown, Then it does not sit inside a second filled or bordered box.
- Given the approved picture, When the build is pictured in dark and light at 100%, Then they match in structure, and the owner confirms it no longer looks generic. If not, the slice does not ship.

**M7. Fewer kinds of control.** Reason: Settings alone uses a navigation card, segments, a stepper, switches, a popup menu, and a slider with presets. Proof: [P], [E] labels.
- Given Settings, When its controls are counted, Then there are at most four kinds: on or off, choose one, set a number, open or act.
- Given Units, Pin speed and Text size, When shown, Then all three use the same choose-one control; speed alert and scale use the same set-a-number behaviour.
- Given 200% scale or the largest text, When long choices do not fit side by side, Then all remain readable and tappable.
- Given the speed alert, When lowered to its first step and once more, Then it reads "Off", as in 5.1.

**M8. Daily settings come first and stand out.** Reason: all rows weigh the same. Proof: [E] position, [P] weight.
- Given 412 x 850 dp at 100% scale, When Settings opens, Then speed alert, units, auto pause, pinned speed and the way to Customize are visible without scrolling (true in 5.1; keep it).
- Given the approved picture, When viewed, Then frequently changed settings are plainly ranked above set-once ones.
- Given a permission is missing for the chosen pinned speed, When Settings shows, Then that state and the way to fix it are still visible.
- Given any state, When Settings is scrolled to its end, Then it is no longer than in 5.1 (about two screen heights).

**M9. Size settings explain themselves.** Reason: Text size and Scale everything overlap and need a paragraph. Both options stay. Proof: [E], [P].
- Given Settings, When reading the size settings, Then the two sit together and their names alone tell text from everything.
- Given any scale from 50% to 200%, When the owner wants 100% back, Then one tap does it, and that control is reachable.
- Given the scale is being dragged, When the finger is still down, Then the page does not resize under it.

**M10. The accent stays on small parts.** Reason: several filled accent switches on one screen compete with the accent tab. Proof: [E] pixel count, [P].
- Given default settings in dark and in light, When any screenful of Settings is measured without the bottom bar, Then the accent covers under 1% of it.
- Given a white or custom accent, When a switch is shown, Then on and off are still told apart, not by colour alone.

**M11. Customize reads as part of the app.** Reason: ten cards, placeholder bars as previews and a radius in dp resemble a theme builder. All ten options stay. Proof: [P] approved by the owner, [E] search words and labels.
- Given a preview, When shown, Then it shows real Velox content in the chosen colours, not placeholder bars.
- Given corner rounding, When shown, Then no technical unit appears and the effect is visible while dragging.
- Given 412 x 850 dp at 100%, When scrolled end to end, Then the page is at most 2.5 screen heights (about 3 in 5.1).
- Given a custom accent, When selected, Then hue and strength still adjust live.

**M12. One system for space, type and motion.** Reason: an audit with the unslop checklist found 109 distances off a 4 dp grid, 18 text sizes, four icon sizes and nine motion lengths in the six screen files. Proof: [E] a check over the source, [P].
- Given the changed screens, When measured, Then distances sit on a 4 dp grid (2 dp inside small controls), text uses at most eight sizes, and motion at most four springs plus two lengths for colours and fades.
- Given a number that changes under the finger, When it changes, Then its digits keep one width and nothing beside it moves.
- Given Customize, When several dials are shown, Then only the chosen one carries the accent.
- Given labels and helper lines, When read, Then single phrases have no full stop.

### REMOVED (all approved by the owner on 2027-01-01)

**X1. The four scale preset buttons.** Reason: they duplicate the slider. Approved.
- Given removal, When the scale is at 50% or 200%, Then M9's one-tap return to 100% works.
- Given a saved scale such as 115%, When updated, Then it is still applied and shown.

**X2. Helper lines that only repeat the title, and the scale paragraph.** Reason: clutter. Lines that state a current state, a missing permission or a consequence stay (for example that Haptics also silences the alert, and that Reset keeps trips). Approved.
- Given removal, When each remaining row is read, Then no information about behaviour or state is lost.
- Given the Reduce motion row, When it keeps a line, Then the line says it stops motion throughout, not only in backgrounds.

**X3. The search field on Customize.** Reason: ten options on a shorter page need no search. Approved.
- Given removal, When any option is wanted, Then it is found by scrolling a page that meets M11.
- Given M11 cannot be met, Then the search field stays.

**X4. Colouring the route by speed.** Reason: with A7 the route shows flowing, crawling and stops, and two colour codes on one line cannot both be read. Approved with the trip picture.
- Given removal, When the graph is touched, Then the speed at that place is still shown.

### Limits

**L1. Small and offline.** [E]
- Given a release build, When inspected, Then it has no new dependency, no new permission and no internet permission, and the APK is under 1.6 MB (about 1.4 MB today). A larger one does not ship.
- Given airplane mode with location on, When every screen is used, Then nothing is missing.

**L2. Reach and accessibility.** [E], [P]
- Given Android 8 or later, When any slice is used, Then it works; newer gesture or haptic support is optional.
- Given 150% or 200% scale, largest text or landscape, When any changed screen is shown, Then nothing is cut off, overlapped or unreachable.
- Given a screen reader, When used, Then existing spoken labels, roles and states remain.
- Given Reduce motion or the phone's "remove animations", When any new motion would play, Then it does not; direct finger dragging still works.

**L3. The baseline stays tested.** [E]
- Given a slice that moves or restyles a control, When tests are updated, Then unit tests and the `drive`, `upgrade`, `safety` and `looks` suites pass with no check weakened.
- Given a saved choice from 5.1, When updated, Then it is applied unchanged, or falls back to its default if the owner approved removing it.

## Assumptions and open questions

Unverified unless it says otherwise.

1. No option disappears without the owner's explicit yes.
2. The owner is the first user; store users come second, so first-run changes are out of scope.
3. The owner will try unpublished test builds on a phone (A6).
4. Settings was earlier asked to follow a set of reference pictures. The newer feedback rejects the result, and the owner approved this spec with that change on 2027-01-01.
5. The frequently changed settings are those listed in M8. Units may in fact be set once; the owner can reorder.
6. Other screens' looks were not named. The owner picks the next one after seeing Settings.
7. The numbers (150 ms, 100 ms, 350 ms, 5% slow frames, 1% accent, 2.5 screen heights, and the limits in A7 and M12) are proposals.
8. A5 assumes the phone can be connected to a computer to read frame statistics. If not, the owner judges by eye against 5.1.

Open questions, with the default if unanswered:

- Should glow go? The audit counts glow behind content among the signs of generated design. It is off by default. Default: keep.
- Should corner rounding, the font choice, or two of the three start controls go, as a calmer app? Default: keep all.
- Merge Text size and Scale everything into one setting? Default: keep both.
- Red is meant for the speed alert, but Delete, the reset confirmation and GPS errors use it too. Change them? Default: leave as in 5.1.
