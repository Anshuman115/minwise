# Features

Everything Minwise does. The Android app and the Chrome extension share one rule model and one look. Where they differ, it says so. The screenshots show sample data.

- [Closed feeds](#closed-feeds)
- [Which feeds close](#which-feeds-close)
- [Rules](#rules)
- [Asking for a pass](#asking-for-a-pass)
- [The Gatekeeper](#the-gatekeeper)
- [Focus](#focus)
- [Today](#today)
- [Settings and backup](#settings-and-backup)

## Closed feeds

Minwise closes the part that keeps offering more, and leaves the rest. In its place stands a card: what is closed, when it opens, what still works, and a line to think about.

![A closed Instagram feed in Chrome. The menu beside it with search and messages still works](chrome-note.webp)

What you open on purpose stays open. A Reel or Short from a message or a link plays. Move on to the next one, and that is the feed again, so it closes.

A rule can also close a whole app or site. Then it opens only with a pass.

## Which feeds close

### Chrome

Each part has its own switch under Sites.

| Site | Closed from the start | Off until you turn it on |
| --- | --- | --- |
| YouTube | Home feed, Shorts after the first one, Shorts shelves and links, suggested videos, trending | Subscriptions page, subscriptions in the sidebar, comments |
| Instagram | Home feed, Reels after the first one, Explore, links to Reels and Explore | |
| X | Home timelines, Explore and trending, lists, trends and who to follow | Profile timelines |
| Reddit | Home, popular and all, subreddit feeds, popular communities, more posts beside a post | |
| Facebook | Home feed, groups feed, Reels after the first one, video feed | |
| LinkedIn | Home feed, news in the sidebar | |
| TikTok | For you, following and explore | |
| Gmail | Inbox list | |
| Hacker News | Story lists | |

**Any other site.** Open it, click Minwise in the toolbar and add the site. Then choose "Pick a part to close", and click the part. It closes whenever a rule closes the feeds of that site, on this page only, on a section or on every page.

### Android

| App | Closed |
| --- | --- |
| YouTube | Home feed, the Shorts tab, the next Short after one you opened |
| Instagram | Home, Following and Favourites feeds, the Reels tab, the next Reel after one you opened, Explore, the posts on a profile |
| X | For you and the other home tabs, trending, lists, the posts on a profile |
| Reddit | Home feed, subreddit feeds, the posts of a user |

Any other app closes as a whole.

On Android, some feeds are found by their English names: the home tabs and trending on X, and Following and Favourites on Instagram. With these apps in another language, those feeds can stay open.

## Rules

A rule says which apps or sites close, what of them, and when.

![Rules in Chrome, each with its hours or its limit](chrome-rules.webp)

- **What:** only the feeds, or the whole app or site.
- **When:** always, during set hours, or except during set hours. A rule can have several stretches of hours, each with its own days. Hours can run past midnight.
- **Daily limit:** 1 minute to 3 hours, shared by everything in the rule. The rule closes when the limit is used up, and starts again at midnight.

When several rules name the same app or site, the strictest one counts.

## Asking for a pass

A pass opens one app or site for 1 to 60 minutes. Press "Open for a while" on the card.

![Android: the closed home feed, a no in the chat, a yes with its dial, and the button to hold without an AI](android-gate.webp)

**With an AI.** Say what you need, or tap one of three quick replies. The AI can:

- ask back, when your reason says too little
- say no. The chat stays open, so you can add detail, give a better reason or argue
- give a pass. You choose how many of its minutes you take

Three noes within 10 minutes pause the chat for 1 to 5 minutes, depending on the strictness. The AI hears how many passes you took today and mentions it. There is no daily number of passes.

**Without an AI.** Set the minutes on the dial and hold the button. The more minutes, the longer the hold:

| Pass | Hold |
| --- | --- |
| 1 minute | 10 seconds |
| 5 minutes | 30 seconds |
| 15 minutes | 1 minute 20 seconds |
| 60 minutes | 5 minutes 5 seconds |

Letting go early opens nothing. You can change both times in Settings. A screen reader opens it without the hold.

You can end a pass early: on its tile in Today on Android, or in the toolbar popup in Chrome.

## The Gatekeeper

The Gatekeeper is who you ask. On its page you connect an AI and set how strict it is. [Connect an AI](connect-ai.md) has the steps.

![The Gatekeeper page in Chrome: the AI, the strictness, a sample chat, the name, the goals and the notes](chrome-keeper.webp)

| Strictness | Voice | Pause after three noes |
| --- | --- | --- |
| Easy | Warm | 1 minute |
| Open | Curious | 1 minute |
| Fair | Calm | 2 minutes |
| Firm | Straight | 3 minutes |
| Strict | Sergeant | 5 minutes |

The sample chat shows how each level answers. You can also set:

- **Its name.**
- **Your goals.** The AI reads them when it decides.
- **Its notes.** The AI can keep up to 20 short facts that last, such as "night shifts on Fridays". You can delete each one. On Android you can also write and edit them.

![Android: rules, the Gatekeeper with its sample chat, connecting an AI, and a running session](android-more.webp)

## Focus

Start a session for the time you want to work. The apps and sites you choose close as a whole in every round, and a pass does not open them. In the breaks, only your rules count.

- **Length:** 5 minutes to 2 hours a round.
- **Rounds and breaks:** up to 8 rounds with breaks of 1 to 30 minutes on Android. Up to 6 rounds with breaks of 3 to 15 minutes in Chrome.
- **Presets:** save a plan with its apps or sites, and start it again later.
- **Notifications:** when a break starts, when it ends and when the session is done.

To end a session early, hold "Hold to end".

## Today

![Today in Chrome: the minutes used out of the goal, the line of the day and a tile for each site](chrome-today.webp)

- **The arc:** the minutes used today, out of your daily goal. The goal closes nothing by itself.
- **Your day:** when you used them, as one line.
- **A tile for each app or site:** closed, open or how much is left, and until when.
- **This week:** the last seven days against your goal.

Android also has a home screen widget with the minutes used today, or the minutes left of a pass. In Chrome, the toolbar popup shows today's minutes, and the site you are on with its state.

## Settings and backup

- **Daily goal:** 5 minutes to 4 hours.
- **Hold to open:** the seconds for the first minute, and for each further one.
- **Lines on closed feeds:** in Chrome you can write your own or turn them off.
- **Backup:** rules, presets, goal and Gatekeeper in one file. The AI key and your history are not in it. Android and Chrome read the same file. Each takes the goal and the Gatekeeper, and the rules and presets that came from its own side.
