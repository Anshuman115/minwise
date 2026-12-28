# Minwise

Minwise puts a deliberate step between an impulse and a feed. It closes feeds, not apps: a post someone sent you, a search you typed and a direct message stay open. Android app and Chrome extension, one rule model, one look.

## Words

| Word | Meaning |
| --- | --- |
| Target | Something a rule can close: an Android package or a website id. |
| Rule | Targets, plus when they close, plus an optional shared daily limit. |
| Feed | A stream that keeps offering more: home, explore, trending, reels, shorts. |
| Closed feeds | Only the feeds of a target are covered. Everything you open on purpose still works. |
| Closed app or site | The whole target is covered. |
| Gate | Where you ask for a closed target to open: a short chat when an AI is connected, a long press when none is. The button that leads there says "Open for a while". |
| Pass | 1 to 60 minutes. The AI offers a length and you pull out as many as you need, or you earn them by holding the button. |
| Hold | The AI says not now. The chat stays open: you can add detail, change your reason or argue. |
| Pause | The third hold for a target within 10 minutes stops the chat for 1 to 5 minutes, by strictness. A pass or a pause starts the count again. |
| Session | Focus time you start yourself. Its targets are closed entirely, and a Pass does not open them. |

## Rules

A rule closes its targets when **its schedule is active** and **its limit is used up, or it has no limit**. Limits are shared by all targets of the rule and reset at local midnight. Order of precedence: session focus phase, pass, then the strictest matching rule (`all` beats `feeds`).

Passes a day are counted, never limited. The AI hears the number and mentions it, and does not refuse because of it.

Windows are `{ days, start, end }` in local minutes. `days` uses 0 = Sunday. Start is included, end is not. `end <= start` runs past midnight and belongs to the day it starts.

`shared/vectors.json` holds the test cases. The Kotlin and TypeScript engines both run them. Change the model there first.

## The idea

Minwise looks like a bench instrument: an enamel chassis with a graphite faceplate, calibrated edges and a spring steel blade. The blade reads left to right; weekly blades hang down from the same rail. Time that has not been pulled out is an empty machined channel. Yellow means time or the primary action. Red means closed or held. Part colours stay stable when the chassis theme changes.

| Surface | Composition |
| --- | --- |
| Welcome | An asymmetrical two-column bench: the question and a large three-quarter photograph on graphite; setup on enamel. The photograph runs past the panel's right edge. Stack the panels on narrow screens. |
| Today | The elapsed reading is the title. The graphite bench starts immediately below navigation and the main blade runs to the window edge. Below, site readings and a 24-hour strip sit beside the weekly rail. The three activity numbers share a baseline with their labels directly below. |
| Rules | A rule register, not cards. Each row has one name, calibration strip, description, sites and on/off switch. |
| Rule editor | One tall 24-hour scale with all windows under the same graduations. The three grips adjust the start, the entire span and the end. Exact time and quieter marked day controls sit under the scale. Save and cancel sit on the bottom edge. |
| Sites | A row register with each site's favicon and existing feed list; access and the add-site form have separate positions. |
| Site detail | A switch bank with a ruled detent at every feed part; the explanation sits beside the bank on desktop and above it on narrow screens. Removal stays next to the page title. |
| Focus | Presets above a pull mechanism, rounds and breaks below it, then sites and the start bar. |
| Gatekeeper | Eight photographed cases on a shelf, one per voice. At 420 px and below, show two cases per row so the labels can wrap. The selected case rises 8 px and takes the foreground next to its spoken greeting. Below the shelf, a five-position strictness lever uses a large inverted detent for the current setting. |
| Settings | The goal slider is the calibration bench; note text and backup are separated by space, not card borders. |
| Popup | A 380 px bench strip: current site, elapsed meter with the goal marked, site readings, then two controls in the graphite foot. |
| Gate | The selected voice case sits with the closure reason left of the conversation on desktop and above it on narrow displays. Leave 14 px between heading and detail (9 on narrow). A pass draws a blade; a pause shows the locked side elevation with a red timer. Focus closure shows the current round's countdown. |
| Session | The blade fills the face with large printed marks. The hook winds toward a fixed full-height mouth at the left edge. One fixed timer changes ink where the blade passes behind it. |
| Feed note | A compact enamel plate with a full border. The locked case with its stub of tape sits above a heading that names what is closed, one line that says why, until when and what still works, and the button. |
| Picker | A graphite tool tray with a reticle, target status, precise choices and the confirmation control. The outlined element uses calibration corners, never a coloured wash. |
| Icon | Graphite case with a stub of yellow out of its right-hand mouth; retain the band, two dark tick marks and bright end at 16 px. |

## Tokens

| Role | Light | Dark |
| --- | --- | --- |
| Ground, enamel | `#EEECE4` | `#191A18` |
| Surface, bare steel | `#F8F6EF` | `#232421` |
| Recess, inlet | `#DBD8CB` | `#111210` |
| Engraving, rules | `#C6C1B3` | `#44453C` |
| Control | `#E4E0D3` | `#2D2F29` |
| Ink | `#22231D` | `#F2F0E5` |
| Secondary ink | `#5D5C50` | `#B6B4A7` |
| Graphite face, fixed | `#262821` | `#262821` |
| Face ink, fixed | `#F2F0E5` | `#F2F0E5` |
| Face secondary, fixed | `#C8C6B8` | `#C8C6B8` |
| Signal yellow, fixed | `#FFC928` | `#FFC928` |
| On blade, fixed | `#262016` | `#262016` |
| Closed or held | `#A32C22` | `#FF8070` |
| Closed recess | `#F2DCD4` | `#39211D` |

Follow the system theme. Use 4, 8, 12, 16, 24, 32, 48 px/dp. Main gutters are 32–48 desktop and 16 narrow; the Today bench extends past them. There are two corners: 6 px for what you press or type in, 10 px for the boxes around them. A box has 16 or 24 px padding and a border on all sides or none. A track that holds options has 4 px padding, so its corner and theirs share a centre. What is selected is filled with ink, never underlined. Use 1 px rules only to separate register rows or mark calibrated edges. Keep interactive targets at least 44 px/dp. Engraving has 4 px indexes at 8 px increments and a 10 px index every 40 px. It belongs on calibrated edges, never on the page background.

**Type:** Archivo only. Body is 16/24 at width 100, weight 425; labels and buttons are 14–15 at width 100, weight 620. Companion data is 13–14, width 100, weight 550. Main headings are 48/48 desktop and 38/39 narrow, width 79, weight 825; subheadings are 22/25, width 90, weight 730. The voice greeting is width 79, weight 810 at 40 px desktop and 25 px narrow. Elapsed figures use width 70, weight 850, tabular figures and −.035 em tracking. Today is 108 px desktop and 76 px narrow; pull is 64/56 px. Session uses the whole viewport, up to 348 px. Printed graduations use width 74, weight 800 at 11 px (13 px on deep blades, 24–34 px in the session).

**Blade:** Draw to measured integer dimensions. Standard depths: 56 px pull and Today, 32 px day and popup, 22 px schedule register, 20 px row, 28 px hanging; scale the session blade to the viewport. Across the depth: `#B78013` at 0%, a one-pixel `#FFDF6D` edge light, `#FFD34A` at 15%, `#FFC928` at 46%, `#F7BB1F` at 84% and `#C98D0D` at the lower edge. On session keep the penultimate stop at 99.5% so the dark lip remains thin. The blade leaves its slot horizontally and straight, with no widened shoulder. Start ticks 1 px in from the upper edge, snap positions to `.5 px` for a 1 px stroke, and use 26%, 42% and 60% of depth (cap tick sizing depth at 156 px). Suppress tiny divisions as pixels per minute fall: short/medium/long minutes are 1/5/15 at ≥4 px/min (1/5/5 at ≥12), 5/15/60 at ≥0.8, 15/60/180 at ≥0.27, and 60/180/360 below. Session can print each minute at ≥52 px/min. Print at least 30 px apart (48 in session), with a 5 px offset from the tick. Use minutes for durations, hours for a 24-hour scale. Marks on whole hours have a black inset stamp with yellow type. A closed interval has a 4 px red lower inset. The goal is a 1 px dark-or-light 4-on, 3-off dashed marker with an 8 × 6 px triangular index. Ghost ticks in the empty channel are visible but secondary.

**Hook:** The hook is 8 px wide (6 on the small rows), extending 3 px beyond both blade edges. From left to right: one-pixel contact seam, `#73766D` steel backing, 2 px `#E0E1D7` fold, and 1 px end face. Rivets are at 29% and 71% depth, radius 1.8 px, fill `#D8D8CB`, stroke `#42453B`. For hanging tape rotate 90°. The session mouth is 38 px wide (16 narrow), with a dark recess and steel folds in the last quarter; the hook stops 4 px past its edge so it remains visible against the rim.

**Case and lock:** Use the transparent WebP assets in `shared/art`. `side` and `side-locked` (522 × 560) share the same rounded graphite body, steel rim, centre screw and thumb lock at upper right. Start the blade under the lower rear of the case at 90% case width, then begin the scale at its right edge (97.3%). The blade is 28% of case height, with its bottom at 87%, clear of the rounded corner; add a 9 px contact shade at the emergence point. The Today case is 189 px high, 132 px on narrow screens. `hero` (1128 × 900) is the three-quarter view with its own fixed blade. Each `voice-{id}` uses the same height and left alignment on the shelf and at the gate; Coach’s wrist cord extends out of the standard 587 × 640 frame. The closed-feed note and the Android cover share one larger line-free drawing of this case with the lock raised (`caseDrawing`, `ic_cover_case.xml`). Use the simplified 32 × 32 drawing for icons and the toolbar: steel rim at `(1.5,4.5)`, dark housing, centre screw, top-right thumb lock and a right-facing slot centred at y = 24. Lock red is `#B13D30` with a `#F49984` highlight.

**Rule scale:** One ruler, marked 00–24 in 3-hour intervals. Each window occupies a 64 px lane on that ruler, with 44 px grip targets. The 18 px span is red for hours that close and neutral for exceptions. Split midnight crossings at both edges of the scale. The start handle sits above the span, the end handle below, and the grip between them moves both ends without changing the duration. Pointer and arrow changes take 15-minute steps and wrap across midnight. The native time fields preserve minute precision. Chosen days are filled with ink.

**Motion:** Drag follows the pointer with no animation. Release settles the hook in 180 ms with `cubic-bezier(.2,.85,.3,1.16)`; meter changes use 320 ms and `cubic-bezier(.3,0,.65,1)` so the retraction has weight. The strictness lever travels 4 px with a 120 ms stepped detent; the locked photograph replaces the unlocked case without a transition. The selected voice lifts 8 px in 180 ms. Only transforms and opacity animate. Countdown ticks once per second, and nothing animates while idle. A button that waits for an answer turns a 16 px ring beside its label. Reduced motion removes travel without losing the state or the hold-to-end feedback.

## Copy

Plain words, short sentences, sentence case. No dashes as punctuation, no exclamation marks, no praise, no guilt. Buttons say what they do: "Open for a while", "Start 8 min", "Not now". Never say "addiction", "detox" or "journey".

## Performance budgets

| Where | Budget |
| --- | --- |
| Extension on sites you did not add | no code at all |
| Content script | 18 KB minified with every site rule inside, first cover decision under 10 ms |
| Android screen read | off the main thread, under 25 ms typical, one pass over the tree |
| Android idle | no polling: the service only wakes on events and known boundaries |
