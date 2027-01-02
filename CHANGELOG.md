# Changelog

## 1.6.1

Text you type in the Chrome extension no longer vanishes, and the guides are new.

**Fixed**

- In Chrome, the Gatekeeper's name, your goals or the lines on closed feeds could vanish while you typed them.
- In Chrome, the card of one closed feed could stay on the page after you went to another.
- In Chrome, the popup no longer offers "Open for a while" during a focus round, when no pass can open the site.
- On Android, a widget added during a pass did not count down its minutes.

## 1.6.0

You no longer type the name of an AI model. Minwise gets the list from your service and you choose.

**Changed**

- In Gatekeeper, enter the address and the key, then tap "Model". You can search a long list, and the model you choose is tested at once.
- What is sent to the AI now stands behind "How this works", and the other texts on the page are shorter.
- A wrong key and an incomplete address each say so.

**Fixed**

- With the AI on but no model chosen, nothing could be opened. Until you choose one, you now hold a button.

## 1.5.3

**Changed**

- On Android, the vibration while you hold is much softer. It was one steady buzz and is now a row of tiny ticks.

## 1.5.1

Without an AI, you set the minutes on the dial again, and the button says how long to hold.

**Changed**

- Choose the minutes on the dial first. The button then says, for example, "Hold for 30 seconds", and opens when the time is up.
- The two times in Settings under "Hold to open" stay: 10 seconds for the first minute and 5 more for each further one, unless you change them.

**Added**

- On Android, a button you hold gives a very light vibration. It follows the touch vibration setting of your phone, and stays off on phones that cannot vibrate lightly.

## 1.5.0

Without an AI, the hold now decides the minutes. Every button answers at once, and nothing fails without telling you.

**Added**

- A "Hold to open" section in Settings, where you choose the seconds for the first minute and for each further one. Backups carry both.

**Changed**

- You no longer set the minutes first. Press and hold, and the minutes count up. Let go to open for them.
- The first minute takes 10 seconds and each further minute 5 more, up to 1 hour. Letting go before the first minute opens nothing.
- With a screen reader, the first activation starts the count and the second one opens.
- A button looks pressed the moment you touch it. If its work takes longer than 0.2 seconds, it shows that it is busy.
- Nothing waits for ever. After 10 seconds, or 20 for an AI, you see what went wrong and can try again. What you typed is still there.
- If the check in closes while the AI is answering, you find the chat and the answer when you open it again within 10 minutes.
- If a change cannot be stored, both apps now say so and offer "Try again".

**Fixed**

- Two quick presses on "Open" could give two passes, and two quick presses on "Next" in setup could skip a page.
- In Chrome, the popup lost its place when the browser asked for access to a site.
- On Android, an app that could not be opened closed the Gatekeeper without a word.

## 1.4.4

Setup now lets you close a whole app or site, not only its feeds.

**Changed**

- Setup asks what closes: only the feeds, or the whole app or site. Before, you could only choose this later in Rules.
- "Let an AI decide" is now at the top of the Gatekeeper page. Once it is set up, its form is one line with a "Change" button.
- Strictness is a slider with five names under it, from Easy to Strict. You can also press a name.
- The sample chat is now below the strictness slider, so the slider stays in place while you drag it.

**Fixed**

- On the hours slider, the start sat above the line and the end below it. Both are now on the line.
- On Android, a drag that starts on a slider near the edge of the screen no longer goes back.

## 1.4.3

The Gatekeeper card now fits on a normal phone. These changes are all in the Android app.

- With the keyboard open, the logo on the card was cut off. The three quick answers now step aside while you type.
- With the phone on its side, you had to scroll to reach "Not now". The question now stands next to its answers.
- After "Test connection", the answer was hidden behind the bar at the bottom. The page now scrolls it into view.
- The keyboard's Next key goes to the next box when you connect an AI or set a time.

## 1.4.2

Even spacing everywhere, and no more double cards in Chrome.

**Fixed**

- In Chrome, two or three cards could show on one page after the extension was updated or reloaded. The old one now removes itself.
- On the Gatekeeper card, "Not now" touched the text box above it. The answers, the box and the button now have even space between them.
- On Android, titles, notes and boxes started at different left edges. They now share one.
- The popup, the forms and the row with the hours in the extension have even gaps.

## 1.4.1

Minutes are counted correctly around midnight, and each strictness has its own voice.

**Changed**

- Each of the five levels of strictness has its own voice. The separate choice of a voice is gone.
- A task without a detail, such as "Reply to a message", gets a question first.
- Setup and new hours start at Monday to Friday, 9:00 to 17:00.
- The log keeps passes, noes and, on Android, finished sessions. It no longer keeps what you typed.

**Fixed on Android**

- Use before midnight counts for the day before, and an app that was open at midnight keeps its minutes.
- When a daily limit runs out while the app is open, the app closes the same way as when you open it.
- Skip setup leaves no rule behind.
- Backups with empty hours or long goals can be read again.

**Fixed in Chrome**

- YouTube no longer cuts off the top of the card when its home page has a row of topics.
- A site you remove opens at once in tabs that are already open.
- The popup offers "Give access" when Chrome does not let Minwise run on a site you added.
- The hold button works with a screen reader.

A backup made with this version does not open in 1.4.0. Older backups open in this version.

## 1.4.0

A new look for the app and the extension.

- **The Gatekeeper is a card in the middle.** The app or page stays in view behind it, blurred. A no opens a short chat, a yes brings a dial for the minutes.
- **Every place has its own look.** Mountains for Today, water for Focus, green tiles for Rules, violet for the Gatekeeper.
- **Today shows the minutes used**, then a tile for each app or site with what is closed and until when.
- **The Gatekeeper tab shows a sample chat** that changes with the strictness and the voice you choose.
- **Without an AI**, set the minutes on the dial and hold the button: 5 seconds for 1 minute, a second more for each further minute.
- Minwise is now dark in both system themes. The light theme is gone.
- New icon and home screen widget.

## 1.3.0

Your time left is now drawn as light on a horizon.

- The sun stands on the horizon where your minutes are. Drag it to choose the minutes of a pass.
- Today draws your day as one line.
- Android has a home screen widget with the minutes left.
- New type, colours and icon in both apps.
- Today on Android no longer counts days in a row.

## 1.2.2

**Fixed**

- The Gatekeeper refused good answers from some AI models because of how they were written. It now understands more forms, in both apps.

## 1.2.1

**Fixed**

- AI services that need a session ID refused every question, so nothing opened. Minwise now sends a random ID with each chat. The privacy notes mention it.

## 1.2.0

**Arguing with the Gatekeeper**

- A no from the AI is no longer final. Add detail, change your reason or argue, and it decides again.
- Three times no within 10 minutes pause the chat for 1 to 5 minutes, depending on how strict you set it.
- There is no daily number of passes. The AI only mentions how many you took.
- The emergency pass is gone. The word "emergency" alone is not a reason either.

**Look**

- The card on a closed feed says what is closed, when it opens and what still works.
- Selected things are filled instead of underlined, and corners, borders and spacing follow one pattern in both apps.
- Testing the AI connection and trying again show a spinner, and the result scrolls into view.

## 1.1.0

- **Connect an AI and it decides.** Only its answer opens a feed, for 1 minute to 1 hour. "hmm" and other filler get nothing. If the AI cannot be reached, nothing opens and you can try again.
- **Without an AI, hold a button.** 5 seconds opens a feed for 1 minute. Hold longer for more, up to 1 hour.
- **Lines to think about** now show on closed feeds on Android too.

## 1.0.0

First release. Minwise closes the feeds in your apps and sites and leaves the rest open.

- Rules for feeds or whole apps and sites, by hours, daily limit or both.
- A Gatekeeper you check in with, in eight voices and five levels of strictness, without the internet.
- Focus sessions with rounds and breaks, and an emergency pass.
