# Velox: design for the UI and interaction upgrade

Requirements are in `spec.md`. The pictures in `design/` are approved: `1-settings.png`, `2-customize.png`, `3-trip.png` and, for the logo, **option A (Needle)** in `4-logo.png`. This file adds what the pictures do not show. Where it departs from a picture, the reason is in "Concerns" at the end.

1 dp in this file is 1 px in the pictures, on a 412 x 850 screen.

## Direction

**Use scene:** a driver, cyclist or runner glances at a phone, often in a mount, in daylight or at night, and changes settings with one thumb while parked.

**Character:** exact, mechanical, quiet. The world is car instruments at night.

**Signature: the dial's mark and hand.** A short accent mark (4 x 8 dp) stands under the chosen option. A number is set on the dial's scale laid flat, which slides under a fixed accent hand. Nothing else is decoration.

- Settings, Customize and the trip page use hairlines and no cards.
- The accent marks only what is chosen or live. Switches are neutral. Red keeps its 5.1 uses.
- The floating capsule bar stays as in 5.1, and so do Drive, the dials, HUD and the trip list.

## Tokens

### Colour

Use `Palette` in `Theme.kt` (`V.c`). No new colours.

| Role | Token |
| --- | --- |
| Page | `bg` |
| Titles, values, flowing line, switch on | `text` |
| Helper lines, units, unchosen words | `text2` |
| Footnote, switch off, crawling route | `text3` |
| Pressed fill | `raised` |
| Hairline, 1 dp | `line` |
| Chosen or live | `accent` |
| Confirm delete and reset | `bad` |

- `text3` is about 4.9:1 or better on all six backgrounds. It stays the lightest text allowed.
- `accent` passes `readable()` at 3.4:1. That is enough for marks, not for small text. **Never set text in the accent.**
- Text on an accent fill uses `onAccent`.

### Type

Eight sizes, in sp. Words use Barlow (or the system font if chosen), weight 500 or 600. Numbers use Bebas (`numberStyle`).

| Size | Used for | Replaces |
| --- | --- | --- |
| 14 | footnote, scale labels, stat labels, graph times | 12, 13, 14 |
| 16 | helper lines, choices, section headings, units, buttons, nav | 15, 16, 17 |
| 18 | row titles, graph readout | 18, 19, 20 |
| 22 | third Text sample | 22, 23 |
| 26 | fourth Text sample | 26, 28 |
| 32 | sub-page titles, Everything figure, stats | 29 to 34 |
| 40 | Settings and Trips titles, trip time figures | 36 to 52 |
| 64 | speed alert figure | larger fixed sizes |

Text drawn from dial geometry (dials, HUD) is outside this table.

### Space, shape, icons

- Steps: 4, 8, 12, 16, 24, 32, 48, 56, 64. 2 dp only inside small controls.
- Page margin 24 on Settings, Customize, trip page and Trips. Drive keeps its own.
- Row: at least 64 tall, 12 above and below, 16 between title and control, hairline on top. Title 18/600, helper 16 `text2`, 4 below the title.
- Section heading: 16/600 `text2`, 32 above, 12 below.
- Radius: `V.corner` for sheets, `V.inner` for buttons and pressed fills. Switches and the nav stay capsules.
- Icons: 24, or 20 inside a row. Use `Glyphs`.

### Smallest touch target

48 x 48 dp of the phone. Everything below 100% shrinks app units, so the hit area is `max(48, 4800 / scale)` app dp. Only the hit area grows, not the drawing.

## Motion

Changed on 2027-01-01: the owner asked for more life in the movement. Things that move run on springs, so they keep their speed when interrupted and settle instead of stopping dead. Colours and fades keep one easing, `EASE`, in 100 or 150 ms.

| Spring | Damping, stiffness | Used for |
| --- | --- | --- |
| press | .6, 1500 | a control giving way and coming back, with a slight bounce on release |
| choice | .72, 500 | the mark sliding, the switch thumb |
| settle | .85, 400 | scale snapping, sheet release, cancelled back |
| page | 1, 380 | tabs, pages and sheets: no bounce, text must not wobble |

- A bounce goes at most 5% past its goal and never changes what can be read or the value under the hand.
- **Nav fill:** its two edges run on their own springs, the leading one .75, 600 and the trailing one .85, 300, so the fill stretches toward the new tab and catches up.
- **Tabs:** they lie side by side as in the nav: Drive, Trips, Settings. The new page slides in from its own side by the full width, the old one leaves by a quarter of the width and fades. Each page carries its own `bg`, so the dial never shows through. In landscape they move up and down, as the rail does. Each tab keeps its scroll position.
- **Pages** (trip, Customize): slide in from the right over the page below, which moves a quarter of the width to the left, and back the same way.
- **Slide to start:** a tap on it moves the handle a little and lets it spring back, to show what to do.
- Until the spring task (T23) is done, the four lengths 100, 150, 250 and 300 ms of the first version of this file apply.
- **Back gesture, page:** x = progress x half the width, to the right for a swipe from either edge. Behind it, the black scrim follows the page: 32% when it is fully open. Release continues to fully closed on the page spring. Cancel returns on the settle spring.
- **Back gesture, sheet:** it moves down by progress x half its height, and the scrim fades with it.
- **Sheets:** a drag anywhere moves the sheet when its content is at the top. Otherwise the content scrolls first. Release closes if dragged more than a third of its height or flicked faster than 800 dp/s. If not, it returns on the settle spring. The scrim follows the position.
- **Interruption:** a finger, back or another tab takes over from the current position. A touch during the opening animation finishes it and starts nothing.
- **Reduce motion** (`V.calm`): all durations are 0 and springs jump to their goal. Finger-following drags and gestures still work.

## Controls

There are four kinds on Settings: switch, choose one, set a number, open or act.

### Pressed and disabled

Pressed appears in 100, stays at least 100, leaves in 150. A scroll cancels it and nothing happens. With Reduce motion it changes at once.

| Control | Pressed |
| --- | --- |
| Row that opens or acts, trip row | `raised` fill, radius `V.inner`, reaching 12 dp from the screen edges |
| Switch row | the same fill; the thumb grows to 24 |
| Choice word | `raised` fill behind its 48 dp target; word at 94% |
| Text action | `raised` fill, word at 94% |
| Accent dot | 86% |
| Dial thumbnail | 94%; name turns `text` |
| Nav tab, unchosen | 48 dp circle of `text` at 12% behind the icon |
| Nav tab, chosen | icon and word at 94% |
| Back, pencil | 48 dp `raised` circle; icon at 92% |
| Filled button, Start, HUD | existing `press()` |
| Scale hand | 3.5 wide becomes 5 |
| Sheet handle | `track` becomes `text3` |

**Disabled:** 38% opacity, no pressed state, no haptic, spoken as disabled. A row's helper line stays at full strength if it says why.

### Switch

52 x 32. Off: 1.5 border `text3`, no fill, 16 thumb `text3` with its left edge at 6. On: fill and border `text`, 20 thumb `bg` with its right edge at 7. State shows by fill, thumb size and position. The whole row is the target, `Role.Switch`. `haptics.toggle`. Replaces the accent switch in `SwitchLine`.

### Choose one row

Replaces `Choice` segments, the Text size popup and the preview tiles for Theme, Background, Font and Start.

- Words 16 `text2`; the chosen one 600 `text`. Each target is at least 48 x 48 with 12 each side. Reserve the 600 width for every word so nothing moves.
- The last target overhangs the margin by 12, so the word ends on the margin.
- The mark, 4 x 8 `accent`, sits centred under the chosen word, 4 above the bottom of the target. It slides to a new word in 150.
- Pressed as in the table. Tapping the chosen word does nothing and gives no haptic. A new choice gives `haptics.select()`.
- **Fit**, measured, in this order:
  1. Title and words on one line.
  2. Words on their own line under the title, starting at the margin.
  3. If the words alone do not fit: a vertical list, each 48 tall and full width. The mark is 4 x 16 at the left edge, the word 16 to its right, and the mark slides down or up. No word is cut or ellipsized.
- Screen reader: a selectable group named by the title; each option `Role.RadioButton` with selected state. The Text options are spoken "Small", "Normal", "Large", "Extra large".
- Text samples: the letter A at 14, 18, 22, 26 sp on one baseline.

### Flat scale

One component for speed alert, Everything, Corners and Glow strength.

**Drawing** (height 56, touch height at least 64):

- Spans the screen width, or the page column plus 24 each side, at most 608.
- The hand is fixed at the centre: 3.5 wide, `accent`, from y -4 to 30. The scale moves under it.
- Major tick 20 tall, 2 wide, `text` at 95%. Minor tick 10 tall, 1.3 wide, `text` at 42%. Both start at y 0.
- Labels 14 `text2`, baseline y 40, hidden when they would sit within 6 dp of the hand.
- Ticks and labels fade by `edge = 1 - (distance from centre / half width) ^ 2.2`.
- No ticks beyond the ends.

| Use | Range | Step | dp per step | Ticks | Labels | Figure shown |
| --- | --- | --- | --- | --- | --- | --- |
| Speed alert, km/h | Off, 10 to 240 | 10 | 24 | every 5 | every 20; 0 is "Off" | "100 km/h" |
| Speed alert, mph | Off, 5 to 160 | 5 | 24 | every 2.5 | every 10; "Off" | "60 mph" |
| Speed alert, m/s | Off, 2 to 70 | 2 | 24 | every 1 | every 4; "Off" | "28 m/s" |
| Everything | 50 to 200 | 5 | 12 | every 5 | every 25 | "100%" |
| Corners | 0 to 40 | 1 | 6 | every 2, major every 10 | "Square", "Round" at the ends | a word |
| Glow strength | 0 to 100 | 5 | 12 | every 5, major every 25 | "Soft", "Strong" at the ends | "60%" |

Maximum is `unit.full.last()` and the step is `unit.step`. A major tick is every label position. If a label plus 12 dp is wider than the label spacing (large text), label every second one.

Corner words: 0 "Square", 1 to 14 "Soft", 15 to 29 "Rounded", 30 to 40 "Round".

**Behaviour:**

- Starts only after horizontal touch slop. A mostly vertical move scrolls the page and changes nothing (as `Slider` does now).
- Follows the finger 1:1; dragging left raises the value.
- **No fling.** On release it snaps to the nearest step in 250. Exactness matters more than speed, and the longest travel is short.
- One `haptics.detent(.35f)` per step crossed.
- **Ends:** a hard stop, no stretch, one `haptics.tap()` on reaching it.
- **Tap:** a press and release without movement goes to the nearest step under the finger, with one `haptics.tap()`. A scroll that begins on the scale is not a tap.
- A finger placed during the snap stops the scale where it is.
- The figure follows the finger. Reserve the width of its widest value and align it right, so nothing beside it moves.
- **Applies:** Corners and Glow live. Speed alert and Everything on release only (`pinChanged()` once for the alert).
- **Off** (alert): the figure reads "Off" at 64 in `text2`, without a unit, and 0 sits under the hand. Tapping the word "Off" sets `unit.first` (60 km/h, 40 mph, 16 m/s), which 5.1 does on the first "+".
- **Screen reader:** one node with the title as label, adjustable, state "100 km/h", "Off", "115 percent" or "Rounded". Swipe up or down, or volume keys, move one step. Keep the alert's actions "Lower alert" and "Raise alert"; raising from Off goes to `unit.first`. Add "Turn off".
- **Reduce motion:** snaps and taps jump; dragging is unchanged.

## Screen: Settings

**Sees:** first the speed alert figure, second Units, Auto pause and Speed in other apps, third Customize. **Primary action:** set the speed alert. **Serves:** A1, A2, M6 to M10, M12, X1, X2.

Order:

1. "Settings" (40).
2. Speed alert: title and "Vibrates and warns above it" left, figure right on the same bottom line; scale 24 below, 12 under it.
3. Units: km/h, mph, m/s.
4. Auto pause, switch: "Leaves stops out of time and average".
5. Speed in other apps: Off, Bar, Float.
6. Customize: value "Classic, Orange" (dial, accent) and a chevron.
7. Section "Size": Text (the four A samples); Everything (figure at 32, then its scale).
8. Section "Phone": Haptics ("Off also silences the speed alert"), Keep screen on ("While tracking"), Start animation, Reduce motion, Reset settings ("Trips are kept").
9. Footnote, 14 `text3`: "Version {version name}. Trips are stored only on this phone." Bottom space clears the nav.

### Everything: back to 100%

When the saved value is not 100, a text action **"Back to 100%"** (16, 600, `text`, no fill at rest, 48 tall) appears between the title and the figure. One tap applies 100 with `haptics.select()`, and it disappears. The row is already tall enough, so nothing moves. On a narrow width it sits under the title. While dragging, only the figure and scale change; the page resizes on release.

### States

| State | What shows (copy) | Recovery or behaviour |
| --- | --- | --- |
| Empty: alert off | "Off" as the figure; helper unchanged | drag, tap "Off", or tap the scale |
| Loading | none: settings are read before drawing | |
| Offline | identical; the app never uses a network | |
| Pinned: Bar, allowed | helper "In the status bar" | |
| Pinned: Float, allowed | helper "Over other apps" | |
| Pinned: Float as a small window | helper "In a small window" | |
| Pinned: Off | no helper | |
| Error: Bar not allowed | helper "Allow live notifications" in `text`, action "Allow" after it | "Allow" calls `askPin("chip")` |
| Error: Float not allowed | helper "Allow display over apps", action "Allow" | calls `askPin("float")` |
| Partial: Float without the permission | also a row "Smaller pill", "Needs an extra permission", action "Set up" | opens the existing sheet |
| Bar not available (below Android 16) | only Off and Float; no message | |
| Reset, first tap | helper "Tap again to reset" in `bad` for 3 s | a second tap resets |
| Reset during a trip | title and row disabled; helper "Stop the trip first" | stop the trip |
| Success | the control shows its new value; no toast | |

## Screen: Customize

**Sees:** first the large dial, second the four dial styles, third Accent. **Primary action:** choose a dial style. **Serves:** M11, M12, X3.

- Header: back (48) and "Customize" (32). It stays at the top, on `bg`.
- Large dial, 286 wide, 16 under the header.
- Four thumbnails (68 wide, in 80 wide columns): Classic, Arc, Ticks, Minimal, name and mark beneath. Only the chosen one carries the accent: draw the others with a palette whose `accent` is `text`. Below 340 dp of width, two per line.
- Hairline; Accent with its name at the right, then the dots.
- Rows: Theme (System, Light, Dark), Background (`backgroundName`), Font (Velox, System), Corners, Glow ("Soft light behind the dial").
- Section "Drive screen": Dial up to (three top marks, such as 60, 120, 240), Start (Ring, Pill, Slide), Trip stats, Compass, Last trip.

### The large dial

**It scrolls with the page.** Pinned, it would take a third of the screen and leave too little for options, more so at 150%. Once less than half of it is visible, a 56 dp live dial (no labels) fades into the header's right side in 150, so accent, theme and glow stay visible. It is not a control and is hidden from screen readers.

Both are the real `dial()` with `open` and `show` at 1, at 41% of the dial's range (98 on a 240 dial), with the chosen unit and range.

| Change | What the preview does |
| --- | --- |
| Theme, Background | the whole page changes at once, no animation |
| Accent, hue, strength | hand and marks change while the finger moves |
| Font | row titles and choices change with it |
| Dial style | large dial redraws in place |
| Dial up to | numbers and shown speed change |
| Glow | existing `glow()` behind both dials; 60% as strong on light |
| Corners | a sample under the scale: two shapes 48 tall, "Buttons look like this" (filled `text`) and "HUD" (filled `raised`), radius `V.inner`, updating live; not tappable, hidden from screen readers |

### Accent dots

Nine dots of 28 dp in 48 dp targets, five on the first line and four under them, columns aligned. One line only if the width allows nine targets of 48. The mark sits under the chosen dot and slides to the next. Custom is a hue wheel. Each is a radio button named by its colour ("Custom colour").

**Custom chosen:** below the dots, "Hue" and "Strength", each a `Slider` with its gradient track. Replace the round thumb with the hand: 4 x 28, `text`, with a 1.5 `bg` outline. Live. The accent name reads "Custom".

### States

| State | What shows | Behaviour |
| --- | --- | --- |
| Empty, loading, offline | none: everything is local and immediate | |
| Minimal chosen | large area shows only the number (210 dial units) and unit, same height; helper under the thumbnails: "Tap the speed while driving to switch back" | tap another style |
| Glow off | switch row only | |
| Glow on | light behind the dial; a row "Glow strength" with "60%" and its scale appears under the switch, rows below move down | at 0% the light is invisible and the figure says so |
| Error | none possible | |
| Success | the preview is the confirmation | |

## Screen: Trip page

**Sees:** first the route with its stops, second "Where 28 minutes went", third the graph. **Primary action:** drag or touch the graph. **Serves:** A7, M3, M4, M5, X4.

Order:

1. Back (left), pencil (right), 48 each.
2. Name (32), then date and times (16 `text2`): "Fri, Jan 1, 8:04 AM to 8:32 AM". The phone's formats apply.
3. Route, full column width, **160 tall**. Any shape is fitted inside, with 16 padding.
4. Hairline. "Where 28 minutes went" (18/600). Three equal columns: figure (40) and unit, then swatch and name.
5. Readout line, 24 tall (18/600).
6. Graph, 132 tall. Start and end clock times (14 `text2`) under it.
7. Hairline. Distance, Average, Top speed (label 14, figure 32).
8. Hairline. Highest point, Total, same style. Moving only for a trip without a route: otherwise the time figures above say it, and two counts of it would differ by seconds.
9. Rows: "Export GPX", then "Delete trip" in `bad`.

Rename: the pencil focuses the name and turns into a check (the 5.1 logic).

### Route

| Item | Drawing |
| --- | --- |
| Flowing | 4 wide, `text`, round joins |
| Crawling | 4 wide, `text3`, dashes 6 on, 4 off |
| No signal | 2 wide, `text3`, dots 2 on, 6 off, straight between the two ends |
| Stop | ring 2.5 `accent`, filled `bg`, radius `clamp(4 + sqrt(seconds) / 2.1, 5, 14)` |
| Selected stop | outer ring 2 `accent` at radius + 5, filled dot at radius - 1 |
| Start | ring radius 5, 2.5 `text` |
| End | dot radius 6, `text` |
| Scale bar | as in 5.1, bottom left |

Draw large rings first, the selected one last.

### Graph

x is time, y is speed, the top being the trip's top speed, as in 5.1.

- Line 2 wide `text`; baseline 1 dp `line`.
- Stop: a full-height `accent` band at 20% (selected 55%), plus a solid 3 dp `accent` bar on the baseline. At least 2 dp wide.
- Crawling: vertical lines 1.5 `text2` at 80%, every 5 dp, from the baseline to the curve; at least one.
- No signal: no curve, a dotted `text3` line along the baseline.
- Bands closer than 2 dp stay separate by keeping a 2 dp gap. A 5 hour trip uses the same width and drawing.

### Time figures

- Columns keep the order Flowing, Crawling, Stopped. A kind with no time has no column; the others move left.
- The third name is "1 stop" or "5 stops". With no stops the columns are only Flowing and Crawling. Without any crawling the first is called "Moving".
- Swatches: 16 dp line; three vertical lines; 12 dp ring.
- **Rounding:** parts must add to the shown total. Take the total in the display unit, floor each part, then give the leftover units one at a time to the largest remainders (ties: Flowing, Crawling, Stopped).

| Total | Unit | Heading | Figures |
| --- | --- | --- | --- |
| under 10 min | seconds, shown m:ss | "Where 2:10 went" | "1:40 min" |
| 10 to 59 min | minutes | "Where 28 minutes went" | "19 min"; a part that gets 0 reads "<1 min" |
| 60 min and up | minutes | "Where 5 h 06 min went" | "3 h 12 min"; under an hour "24 min" |

No text praises speed.

### Graph gestures

- **Default:** the longest stop is selected on graph and route; readout "Longest stop 0:45", centred over it and kept inside the margins. No stops: "Drag to explore" in `text3`.
- **Touch a stop** (within 24 dp of its band's centre; nearest wins): readout "Stopped 0:45", marked on both. This selection stays after the finger lifts, until another stop is touched.
- **Drag** (after horizontal slop, as in 5.1): a 1.5 `text` line and a 5 dp dot follow; a dot marks the place on the route. Readout: "8:14 AM · 52 km/h"; in crawling "Crawling · 8:14 AM · 13 km/h"; in a stop "Stopped 0:45 · 8:14 AM"; in a gap "No signal · 8:14 AM". On lift or cancel the page returns to how it was before the drag.
- **Haptics:** `detent(.3f)` per 4 dp of marker movement, `detent(.6f)` on entering a stop, never while still. The 35 ms limit already in `detent` applies.
- **Route off screen** while dragging in portrait: a copy of the route, 120 tall on `bg` with a hairline under it, is pinned at the top until the finger lifts. The page does not scroll or shift. In landscape there is no copy; the readout carries time and speed.
- **Screen reader:** the graph is one node, "Speed over time, up to 97 km/h. 19 minutes flowing, 6 crawling, 3 stopped in 5 stops". Actions "Next stop" and "Previous stop" speak "Stop 3 of 5, 0:45, at 8:14 AM".

### States

| State | What shows | Recovery or behaviour |
| --- | --- | --- |
| Loading | name, date, heading, Distance, Average, Top speed, Moving and Total at once; route, figures and graph areas held empty at final height; Highest point "--"; Export disabled. No spinner or shimmer | content fades in over 150; nothing moves |
| Fewer than two points (known from the saved thumbnail) | no route, breakdown or graph areas; one line "No route was recorded for this trip" | delete and rename work; Export as in 5.1 |
| Error: route cannot be read | same line | Back, or Delete |
| Partial: GPS gap | a line under the columns, "No signal 2 min", included in the sum | |
| No stops | two columns, no rings or bands | |
| Nothing crawled (also a trip that is slow throughout) | the first column reads "Moving" in place of "Flowing", also in the spoken text | |
| About 2 minutes | m:ss figures | |
| About 5 hours | h and min figures | |
| Many close stops | rings overlap, bands keep 2 dp; drag ticks each one | touch picks the nearest |
| Delete, first tap | row reads "Tap again to delete" for 3 s | second tap deletes and closes |
| Offline | identical | |
| Success: export | Android's own share or save screen | |

## Other screens

Drive, HUD, Trips and sheets get only the pressed states above, the motion rules and the new logo. A covered screen takes no touch and is not in the screen reader order (M1). The Trips empty state keeps its 5.1 words: "No trips yet. Start one from Drive and it is saved here when you stop."

## Narrow, large, landscape, tablet

- **At 375 dp:** rulers still span the width; trip columns are 109 wide; thumbnails stay four across; accent stays 5 + 4. Primary actions are in the lower two thirds or scroll there.
- **150% and 200%, largest text:** choice rows follow the fit rule; the speed alert figure moves under its helper line; time and stat columns wrap to two, then one; the route stays 160.
- **Safe areas:** keep the insets from `Ui.kt`. Only rename uses the keyboard; Done saves, and the name stays above the keyboard.
- **Landscape:** keep the side rail. One column, at most 560, centred in the space left of the rail. The large Customize dial is at most 70% of the screen height. Rulers stop at the column plus 24, so they never run under the rail.
- **Tablet:** the same column; no two-pane layout.
- **System back** owns the screen edges; do not exclude the rulers from it.

## Light theme and the eight accents

- Light uses the same layout with `Palette` light values. Switch on is ink with a white thumb.
- The nav keeps `onAccent`, which may be dark ink on an accent where the picture shows white.
- **Mono accent** (near white on dark, near black on light) looks like `text`. Nothing relies on hue: the chosen word is also 600 and marked by position; the hand is wider and longer than any tick; stops are rings and bands against line and hatching; switches never use the accent.

## Accessibility

- Text at least 4.5:1, marks at least 3:1. The faded ends of a scale are decoration; the figure carries the value.
- Keyboard or switch focus: 2 dp `text` outline, radius `V.inner`, 2 dp outside the control.
- Focus order is reading order. Section headings are marked as headings.
- A focused scale takes left and right arrows as one step. A focused choice row takes arrows between options.
- Keep existing spoken labels and roles.

## Logo A: the needle

A V: a solid left stroke and a right needle in the accent, tapering upward.

On the 108 x 108 adaptive canvas (the 100-unit drawing scaled by 0.70 about the centre; all points within 32.2 of (54, 54), inside the 66 dp safe zone):

| Part | Path |
| --- | --- |
| Left | `M28.8 34.05H42.1L52.32 63.45L48.68 73.95H47Z` |
| Needle | `M77.6 34.05H79.2L59.25 73.95H51.55Z` |

- The needle's point is blunted to 1.6 units. A true point disappears at 36 dp; this is about 2 pixels there and keeps the height and the look. Use this one shape at every size.
- **Launcher:** left `#F4F3F0`, needle `#FF6A2B`, background `#0C0C0B` (`mark.xml`, `launcher.xml`). Remove the old group transform.
- **In app** (`Mark` in `Parts.kt`): on the 100-unit field, left `M14 22H33L47.6 64L42.4 79H40Z`, needle `M83.7 22H86L57.5 79H46.5Z`. The bounds x 14 to 86, y 22 to 79 fill the requested width, centred vertically. Left `V.c.text`, needle `V.c.accent`.
- **One colour** (`mark_mono.xml`, themed icon): the two 108 paths in a single colour. The gap between them keeps both strokes readable.
- **Store and README:** the launcher art cropped to the central 72 x 72, exported at 512 x 512.
- Used on launcher, themed icon, header, start screen with Pill or Slide, store and README. Also the notification icon. No logo on the launch screen.
- Wordmark: "VELOX" in Bebas with .06em spacing, as now.

## Do not build

- Cards, or boxes around a control that already has a shape.
- A fling or momentum wheel, picker drums, rolling digits, ripples, bounce beyond the springs in Motion.
- Route drawing itself, trip row growing into its page, skeleton shimmer, spinners.
- Glass, blur, new gradients, new glow, coloured switches, filled accent segments.
- Toasts or success ticks for settings.
- Any new screen, option or setting.

## Concerns: where a picture and a requirement differ

Each has the smallest change, already written into this file.

1. **Accent dots in one line** give targets about 40 dp wide. Change: two lines, 5 + 4.
2. **"The three add up to the total"** (A7) cannot hold if "No signal" time is separate. Change: a fourth line when it exists, and the four add up. The spec should say so.
3. **Crawling on the route** differs by shade only. Change: dashed.
4. **Helper lines missing** from the pictures carry behaviour or state (X2): "time" in Auto pause, "While tracking", the pinned speed state and the Minimal hint. Change: keep them.
5. **Corners** has nothing on Customize to round once cards go (M11). Change: the two-shape sample.
6. **Route scale bar** is absent but was not approved for removal. Change: keep it.
7. **Accent dial, dots and other targets below 100% scale** shrink under 48 dp. Change: grow hit areas only.
