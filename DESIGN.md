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
| Gate | A card in the middle. The app or page stays in view behind it, blurred and dimmed. It is never full screen and never at the bottom. With an AI: "What do you need on Instagram?", three quick replies and a field. A yes brings the dial, up to the minutes it gave. A no or a question brings a short chat. Without an AI: "How long do you need?", the dial, and a button to hold. |
| Focus | The water stays behind everything. The dial from 5 to 120 minutes, rounds, breaks, what stays closed, presets. |
| Session | The countdown, when the break is, one bar with a part for every round and break, "Hold to end". |
| Rules | A tile for each rule with its hours or its limit, in one line of words. A rule that is off has no glow. |
| Gatekeeper | A sample chat on the card of the Gate that answers as the chosen strictness would. Five buttons with rising bars for the strictness, each with its own voice. |
| Settings, sites, setup, editor, popup | The ground of their place, tiles, the same controls. |
| Feed note and cover | The ground and glow of the Gate: what is closed, until when, what still works, a line to think about, the button. |
| Widget | The mountains with the minute arc. While a pass runs: the minutes left of it. |
| Icon | The dial on the glow of the Gate. |

## Instruments

`kit/Draw.kt` and `kit/Slide.kt` in Kotlin, `extension/src/ui/instruments.tsx` in TypeScript. The same drawings and numbers.

- **Minute arc.** One tick for each minute of the goal, at most 120 and fewer where they would touch. Used ones are white, the rest white at .34.
- **Dial.** One turn is 60 minutes, or 120 for focus. Ticks up to the value have the accent, those up to the most you can choose are white at .75, the rest at .2. An arc with a white knob, the number in the middle. Only the ring takes a drag, so a page still scrolls from its middle. It never jumps over the top from one end to the other. Arrows move one step, Page keys 10, Home and End the ends. Each step gives a small tick on a phone, a stronger one every 5.
- **Strip.** The 24 hours, the closed ones in the accent, a white dot for now.
- **Dashes.** A daily limit, the used part lit.
- **Bars.** The last seven days with the goal as a dotted line. Today is white.
- **Your day.** Both apps keep today's seconds in 96 quarters of an hour. The line is the sum of a bell of 42 minutes for every quarter, `minutes × e^(−((t − middle) / 42)²)`, drawn from midnight to now and scaled to its highest point or 16, whichever is more.

**Holding.** Without an AI, a pass opens after 4 seconds and one more for each minute: 5 seconds for 1 minute, 64 for an hour. Letting go early empties the button. A screen reader opens it at once.

## Tokens

| Role | Value |
| --- | --- |
| Text, secondary text | `#F3F5F4`, `#B4BFBF` |
| Fill: the main button and what is selected, on fill | `#F3F5F4`, `#15201F` |
| Glass: options, bubbles, quiet buttons | `#FFFFFF17`, hovered `#FFFFFF26` |
| Well: fields | `#00000099` |
| Line between rows, edge of an off switch | `#FFFFFF24`, `#FFFFFF80` |
| Error, its ground | `#FFA594`, `#4A2426` |

| Place | Ground | Tile | Bar | Accent |
| --- | --- | --- | --- | --- |
| Today, setup, settings, sites | `#16272B` | `#22353A` | `#3A4748` | `#8FE0DC` |
| Rules | `#1D211B` | `#2B3029` | `#454A3F` | `#C5E58F` |
| Focus | `#0C2A35` | `#17404E` | `#2B4C58` | `#9ED3F2` |
| Gatekeeper | `#221B31` | `#2F2742` | `#463D59` | `#B9B0FF` |
| Gate | `#1B1C2B`, glow `#4A4391` from the top | | | `#B9B0FF`, hold `#7164D6` |

Things in a list take a mark and a glow in turn. Apps and sites start at pink, rules at green and go on with amber, blue, violet, pink, coral.

| | Mark | Glow |
| --- | --- | --- |
| Pink | `#FF9CC4` | `#7D3F63` |
| Coral | `#FFA38C` | `#8A4B3C` |
| Amber | `#FFC877` | `#87602C` |
| Blue | `#9ED3F2` | `#3D6680` |
| Green | `#C5E58F` | `#5C7A3A` |
| Violet | `#B9B0FF` | `#574A91` |
| Your day, This week | `#8FE0DC`, `#9CC4F5` | `#2F7F83`, `#3B5C86` |

**Behind the Gate.** `#0E1216` at .55 over a blur of 24. A phone that cannot blur gets the same colour at .93, so nothing behind it can be read. Sound under the Gate pauses.

**Shape.** Tiles 16, the Gate 30, buttons are pills 56 high, options and fields 15. The bar floats at the bottom of a phone, with a round plus beside it on Today and Rules, and stands at the side of a wide page. No slab lies behind it. What is selected is filled, never underlined. Interactive targets are at least 44 px/dp.

**Photographs.** Two, in `shared/photo`, each tall and wide. They are darkened for the text on them. The mountains end in the ground of Today.

**Type.** Bricolage Grotesque for everything, weights 300 to 600, drawn for its size with the `opsz` axis. Its default instance is heavy, so always set both axes. Page titles 38/42 at 500, the question of the Gate 28/33 at 500, words on a tile 25/29 at 400, body 16/23, small 14/20, buttons 16 at 600. Large numbers are weight 300 with −.035 em and tabular figures: 88 on Today, 104 for a countdown.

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
