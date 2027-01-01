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
| Gate | Where you ask for a closed target to open: a short chat when an AI is connected, a dial and a long press when none is. The button that leads there says "Open for a while". |
| Pass | 1 to 60 minutes. The AI offers a length and you choose as many of those minutes as you need, or you set them on the dial and hold the button for as long as they cost. |
| Hold | The AI says not now. The chat stays open: you can add detail, change your reason or argue. |
| Pause | The third hold for a target within 10 minutes stops the chat for 1 to 5 minutes, by strictness. A pass or a pause starts the count again. |
| Session | Focus time you start yourself. Its targets are closed entirely, and a Pass does not open them. |

## Rules

A rule closes its targets when **its schedule is active** and **its limit is used up, or it has no limit**. Limits are shared by all targets of the rule and reset at local midnight. Order of precedence: session focus phase, pass, then the strictest matching rule (`all` beats `feeds`).

Passes a day are counted, never limited. The AI hears the number and mentions it, and does not refuse because of it.

Windows are `{ days, start, end }` in local minutes. `days` uses 0 = Sunday. Start is included, end is not. `end <= start` runs past midnight and belongs to the day it starts.

`shared/vectors.json` holds the test cases. The Kotlin and TypeScript engines both run them. Change the model there first. Numbers both sides use are in `shared/limits.json`, the Gatekeeper's words in `shared/keeper.json`.

## The idea

Every place in Minwise is a place: mountains for today, open water for focus, olive ground for rules, a violet room for the Gatekeeper. Each has its own ground, accent and instrument, so no two screens look the same. What they share is the type, the tiles and the controls.

An instrument shows one quantity and is the thing you drag: a dial for minutes, an arc of ticks for the goal, a strip for the hours of a day. Titles are short sentences that say how things stand.

Minwise is dark in both system themes. The photographs and glows are made for that.

## Screens

| Surface | Composition |
| --- | --- |
| Today | Weekday and settings. Over the mountains: the minute arc, the minutes used, "of 90 minutes", a title such as "Plenty left" or "18 min left", and the next thing that opens. Then tiles: Your day, one for each app or site, This week. |
| Gate | A card in the middle. The app or page stays in view behind it, blurred and dimmed. It is never full screen and never at the bottom. With an AI: "What do you need on Instagram?", three quick replies and a field. On a phone the quick replies step aside while the keyboard is open. A yes brings the dial, up to the minutes it gave. A no or a question brings a short chat. Without an AI: "How long do you need?", the dial, and a button to hold. |
| Focus | The water stays behind everything. The dial from 5 to 120 minutes, rounds, breaks, what stays closed, presets. |
| Session | The countdown, when the break is, one bar with a part for every round and break, "Hold to end". |
| Rules | A tile for each rule with its hours or its limit, in one line of words. A rule that is off has no glow. |
| Gatekeeper | First whether an AI decides, with its form until it is set up: the address, the key, then a model from the list of that service. What is sent stands behind "How this works". A slider with five named stops for the strictness, each with its own voice. Under it a sample chat on the card of the Gate that answers as that strictness would. |
| Settings, sites, setup, editor, popup | The ground of their place, tiles, the same controls. |
| Feed note and cover | The ground and glow of the Gate: what is closed, until when, what still works, a line to think about, the button. |
| Widget | The mountains with the minute arc. While a pass runs: the minutes left of it. |
| Icon | The dial on the glow of the Gate. |

## Instruments

`kit/Draw.kt` and `kit/Slide.kt` in Kotlin, `extension/src/ui/instruments.tsx` in TypeScript. The same drawings and numbers.

- **Minute arc.** One tick for each minute of the goal, at most 120 and fewer where they would touch. Used ones are white, the rest white at .34.
- **Dial.** One turn is 60 minutes, or 120 for focus. Ticks up to the value have the accent, those up to the most you can choose are white at .75, the rest at .2. An arc with a white knob, the number in the middle. Only the ring takes a drag, so a page still scrolls from its middle. It never jumps over the top from one end to the other. Arrows move one step, Page keys 10, Home and End the ends. Each step gives a small tick on a phone, a stronger one every 5.
- **Strip.** The 24 hours, the closed ones in the accent, a white dot for now.
- **Slider.** A thin line, lit in the accent, with a white knob on it. The hours of a rule have two knobs on the same line; dragging between them moves both.
- **Dashes.** A daily limit, the used part lit.
- **Bars.** The last seven days with the goal as a dotted line. Today is white.
- **Your day.** Both apps keep today's seconds in 96 quarters of an hour. The line is the sum of a bell of 42 minutes for every quarter, `minutes × e^(−((t − middle) / 42)²)`, drawn from midnight to now and scaled to its highest point or 16, whichever is more.

**Holding.** Without an AI, you set the minutes on the dial and the button says how long to hold: 10 seconds for the first minute and 5 more for each further one. Both times are settings, in steps of 5 seconds. The button fills while it is held and then opens. Letting go early empties it. On Android it ticks softly under the finger, about seven times a second (`kit/Hum.kt`), and stays still on a phone that knows only one strength. The motor rests between ticks: one that keeps running feels strong at any strength. A screen reader opens it at once.

**Waiting.** Everything a press sets off that has to wait is in one of four states, the same in both apps (`extension/src/action.ts`, `kit/UserAction.kt`):

| State | What the user sees |
| --- | --- |
| Idle | The control. It looks pressed the moment it is touched. |
| Pending | The control takes no second press. After 200 ms it says that it is busy. A control that saves as it is moved is never locked: the last value wins. |
| Success | The result in its place, or a short line such as "Backup saved." |
| Error | Why, in words, with a way to try again. What was typed is still there. After 10 seconds, or 20 for an AI, waiting is an error too. |

A view that can close in the middle, such as the popup or the Gate, shows how it went when it is opened again.

## Tokens

Every colour, distance, corner, size and letter is written once, in one file for each side:

| Side | File | In use |
| --- | --- | --- |
| Android | `android/app/src/main/kotlin/app/minwise/kit/Theme.kt` | `Space.lg`, `Mw.control`, `Type.body`, `c.glass` |
| Extension and site | `extension/src/tokens.ts` | `var(--space-lg)`, `var(--radius-control)`, `var(--type-body)`, `var(--glass)` |

Both have the same names and values where they mean the same thing. `bun run check` in `extension` fails when a raw pixel, dp, sp or colour stands in any other file. The inside of a drawing has its own units and is free.

**Distances.** 2, 4, 8, 12, 16, 24, 32, 48, 64, 96, 128, named xxs, xs, sm, md, lg, xl, x2 to x6. Take the step by what the things are to each other:

| Between | Step |
| --- | --- |
| Things of one group: options, chips, a label and its field | sm |
| Tiles, an icon and its text in a row | md |
| The edge of a tile, a field or an option and what is in it, the groups in a tile | lg |
| The edge of the Gate and what is in it, its question and its answers | xl |
| Sections of a page | x2 and up |

A page has one left edge: titles, headings, notes and boxes all start on it. One gap on the parent, not a margin on each child. Two things to press are never closer than sm, and a focus ring never touches what is next to it.

**The Gate.** From the top: 24, logo, 16, question, 24, the answers and the text field 8 apart and equally high, 16, "Not now", 24.

**Corners.** 12 inside a control, 16 for tiles, options and fields, 28 for a card that floats, round ends for buttons and bars. A thing in a corner takes the outer corner less the distance between them.

**Heights.** 44 is the least for anything to press, 52 for options and fields, 56 for the main button.

**Colours.** The same for text and controls everywhere, with a ground, tile, bar and accent for each place: Today, Rules, Focus, Gatekeeper, Gate. Things in a list take a mark and a glow in turn. Apps and sites start at pink, rules at green. What is selected is filled, never underlined.

**Behind the Gate.** A dark veil over a blur of 24. A phone that cannot blur gets a nearly solid veil, so nothing behind it can be read. Sound under the Gate pauses.

**The bar.** It floats at the bottom of a phone, with a round plus beside it on Today and Rules, and stands at the side of a wide page. No slab lies behind it.

**Photographs.** Two, in `shared/photo`, each tall and wide. They are darkened for the text on them. The mountains end in the ground of Today.

**Type.** Bricolage Grotesque for everything, weights 300 to 600, drawn for its size with the `opsz` axis. Its default instance is heavy, so always set both axes. Large numbers are weight 300 with −.035 em and tabular figures.

**Motion.** Dragging follows the pointer. Colours and small moves take 180 ms. Nothing moves while nothing changes, except the countdown once a second. Reduced motion removes travel and keeps every state.

## Copy

Plain words, short sentences, sentence case. No dashes as punctuation, no exclamation marks, no praise, no guilt. Buttons say what they do: "Open for a while", "Start 8 min", "Not now". Never say "addiction", "detox" or "journey".

## Performance budgets

| Where | Budget |
| --- | --- |
| Extension on sites you did not add | no code at all |
| Content script | 18 KB minified with every site rule inside, first cover decision under 10 ms |
| Android screen read | off the main thread, under 25 ms typical, one pass over the tree |
| Android idle | no polling: the service only wakes on events and known boundaries |
