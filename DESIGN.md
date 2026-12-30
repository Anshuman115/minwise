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
| Pass | 1 to 60 minutes. The AI offers a length and you choose as many of those minutes as you need, or you earn them by holding the button. |
| Hold | The AI says not now. The chat stays open: you can add detail, change your reason or argue. |
| Pause | The third hold for a target within 10 minutes stops the chat for 1 to 5 minutes, by strictness. A pass or a pause starts the count again. |
| Session | Focus time you start yourself. Its targets are closed entirely, and a Pass does not open them. |

## Rules

A rule closes its targets when **its schedule is active** and **its limit is used up, or it has no limit**. Limits are shared by all targets of the rule and reset at local midnight. Order of precedence: session focus phase, pass, then the strictest matching rule (`all` beats `feeds`).

Passes a day are counted, never limited. The AI hears the number and mentions it, and does not refuse because of it.

Windows are `{ days, start, end }` in local minutes. `days` uses 0 = Sunday. Start is included, end is not. `end <= start` runs past midnight and belongs to the day it starts.

`shared/vectors.json` holds the test cases. The Kotlin and TypeScript engines both run them. Change the model there first.

## The idea

A horizon at night. The light on it is the time you still have. More light is more time, and a dark sky means closed. The sun sits on the horizon where the minutes are: drag it to choose, and watch it go back while they run.

Everything else stays quiet: thin numbers, one serif for what the Gatekeeper says and for page titles, plain rows on dark ground. There are no pictures of objects.

| Light | Means |
| --- | --- |
| Warm | Time left today, minutes you ask for, an open pass, a break |
| Cool blue | Focus |
| Ember red, dim, at the far end | Over the daily goal, or the chat is paused |
| None, with stars | Closed, or nothing left |

## Screens

| Surface | Composition |
| --- | --- |
| Today | Date, the minutes left as the title, "min left today", then the horizon. On the land: Your day as one smooth line with a red rule under the closed hours, then the apps or sites with their logo, state and minutes, then the last seven days as thin stems with the goal as a dashed line. Over the goal the title is the minutes over and the light is ember. |
| Gate | Logo, "Instagram is closed", when it opens. With an AI: the sky is dark until it gives a pass, then the number, the round minus and plus and the horizon choose from 1 minute up to the length it gave. What you wrote sits in a glass bubble on the right. What the Gatekeeper says is set in the serif with no bubble. Without an AI: holding the button brings the light up, and the number shows what you have earned. A pause shows an ember sky and its countdown. A focus session shows a cool sky and the round's countdown. |
| Focus | The number, "min, until 18:33", the horizon from 5 to 120 minutes in cool light, then rounds, breaks, what stays closed, presets and one button. |
| Session | The whole window is the sky, with the countdown large above the horizon. The sun goes back as the round runs. A break is warm. "Hold to end" sits at the bottom. |
| Gatekeeper | Its greeting in the serif, in the sky. The horizon light follows the strictness: Easy is bright, Strict is almost night. Strictness is a slider with five stops that reads "Fair. “What for?”". Voices are eight plain buttons. No picture for either. |
| Rules, Sites, Settings and their details | A short, closed sky (no light) with the page title in the serif, then rows on the land. |
| Rule editor | The hours scale keeps its three grips. Closed hours are red, exceptions are neutral. A daily limit is a slider. |
| Popup | A short lit sky with the minutes left today, then the current site and what you can do there. |
| Feed note and cover | A closed sky with stars, what is closed in the serif, one line that says why, until when and what still works, and the button. |
| Picker | A panel in dark glass. The chosen part has a one pixel outline in the warm light. |
| Widget | Minutes left today over the horizon. While a pass runs: the minutes left of it. |
| Icon | The sun on the horizon, warm light in a blue night. |

## The horizon

One drawing, the same numbers in both apps: `extension/src/ui/sky.ts` and `kit/Sky.kt`. It takes where the light is (`at`, 0 to 1), how strong it is (`power`, 0 to 1) and its tone.

- The land is a circle of radius 620 on a phone (4200 on a wide page) whose top is the horizon. The light starts 30 from the left edge and ends 30 from the right (90 on a wide page).
- Layers from back to front: ground gradient, stars, the thin air that is always there, the light (a ring gradient above the horizon, masked by a circle around the sun), a small bloom, the land, light falling on it, the rim, the lit part of the rim, the sun, grain at 5.5 %.
- Light power: Today `.22 + .58 × left / goal`, a pass `.2 + .8 × minutes / 60`, focus `.2 + .7 × minutes / longest`, over the goal `.2` at the far end. Strictness 1 to 5: .95, .7, .46, .24, .06 at the middle.
- In the light theme the light is colour on a pale sky, never a glow added to white. There are no stars.
- It repaints only while something changes. Values close the gap by `1 − e^(−t/130 ms)`. With reduced motion they jump.

**Dragging.** The horizon is a slider: drag anywhere from 100 above it downwards. Whole minutes up to 60 and steps of 5 for focus. Arrows move one step, Page keys 10, Home and End the ends. Each step gives a small tick on a phone, a stronger one every 5.

**Your day.** Both apps keep today's seconds in 96 quarters of an hour. The line is the sum of a bell of 42 minutes for every quarter, `minutes × e^(−((t − middle) / 42)²)`, drawn from midnight to now and scaled to its highest point or 16, whichever is more. A dot marks now.

## Tokens

| Role | Light | Dark |
| --- | --- | --- |
| Ground, the land | `#F6F5F1` | `#06090E` |
| Raised: dialogs, toasts, sticky bars | `#FFFFFF` | `#111822` |
| Glass: rows of options, bubbles, fields | `#FFFFFFB0` | `#DCEBFF14` |
| Glass, pressed or hovered | `#FFFFFF` | `#DCEBFF24` |
| Line between rows | `#14203022` | `#DCEBFF1C` |
| Edge of a field or an off switch | `#14203085` | `#DCEBFF66` |
| Text | `#142030` | `#EEF3F8` |
| Secondary text | `#435364` | `#9DB0C4` |
| Fill: the main button and what is selected | `#142030` | `#F3EFE7` |
| On fill | `#F6F5F1` | `#0B1018` |
| Warm light, as text or a mark | `#A35211` | `#FFC08A` |
| Cool light, as text or a mark | `#2B689F` | `#A9CFF0` |
| Closed or held | `#A53A26` | `#F0917A` |
| Closed ground | `#F7E4DE` | `#2A1513` |

Follow the system theme. Use 4, 8, 12, 16, 24, 32, 48 px/dp. Page gutters are 24 on a phone and 32 to 48 on a wide page. Corners: 14 for what you press or type in, 18 for the main button, 24 for boxes, full circles for the round minus and plus. The bar at the bottom of the phone floats 16 from the edges with a corner of 26. What is selected is filled, never underlined. Boxes are glass without an outline; fields and off switches have the edge. Interactive targets are at least 44 px/dp.

**Type.** Hanken Grotesk for everything, Minwise Serif (a cut of Source Serif 4 at weight 300) for page titles and the Gatekeeper's words. Body 16/24 at 400, small 14/20, labels and buttons 15/20 at 550 to 600, section titles 17/24 at 550. Serif titles 38/44 on a wide page and 30/36 on a phone, speech 23/30, the greeting 27/35. The large number is weight 200 with −.035 em tracking: 92 on a phone, 128 on a wide page, 74 while it counts down. Hanken has no tabular figures, so each digit of a large number sits in a box .565 em wide and a colon in .26 em.

**Motion.** Dragging follows the pointer. The light eases as above. Colours and small moves take 180 ms. Nothing moves while nothing changes, except the countdown once a second. Reduced motion removes travel and keeps every state.

## Copy

Plain words, short sentences, sentence case. No dashes as punctuation, no exclamation marks, no praise, no guilt. Buttons say what they do: "Open for a while", "Start 8 min", "Not now". Never say "addiction", "detox" or "journey".

## Performance budgets

| Where | Budget |
| --- | --- |
| Extension on sites you did not add | no code at all |
| Content script | 18 KB minified with every site rule inside, first cover decision under 10 ms |
| Android screen read | off the main thread, under 25 ms typical, one pass over the tree |
| Android idle | no polling: the service only wakes on events and known boundaries |
