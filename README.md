<p align="center"><img src="docs/icon.png" width="96" alt=""></p>
<h1 align="center">Minwise</h1>
<p align="center">Keep the app. Lose the feed. For Android and Chrome.</p>
<p align="center">
  <a href="https://github.com/Anshuman115/minwise/releases/latest"><b>Download</b></a> ·
  <a href="https://minwise.anshuman115.in">Website</a> ·
  <a href="docs/features.md">Features</a> ·
  <a href="docs/connect-ai.md">Connect an AI</a> ·
  <a href="PRIVACY.md">Privacy</a>
</p>

Minwise closes the home feed, Reels and Shorts, all the time or in the hours you set. A post someone sent you, a search you typed and a direct message stay open. When you want in, an AI you connect asks what for and decides. Without one, you hold a button.

Free and open source. No account, no ads, no analytics.

![Android: Today over the mountains, the Gatekeeper asking over YouTube, the dial for a pass, and Focus](docs/android.webp)

![Today in the Chrome extension: the minutes used, the day as one line and a tile for each site](docs/chrome-today.webp)

## What it does

- **Rules.** Close only the feeds or the whole thing: always, during set hours, or except during set hours. Add a daily limit that several apps or sites share.
- **Ask an AI.** Say what you need. The AI you connect asks back, says no, or gives a pass of 1 minute to 1 hour. You can argue with a no. Five levels of strictness, each with its own voice.
- **Or hold a button.** Without an AI, set the minutes on a dial and hold: 10 seconds for 1 minute, 5 seconds more for each further minute. You can change both times.
- **Focus.** One round or many, with breaks. A pass does not open what a round closes.

| Asking for a pass | Rules |
| --- | --- |
| ![The Gatekeeper asks over a blurred page](docs/chrome-gate.webp) | ![Rules as tiles with their hours and limits](docs/chrome-rules.webp) |

[All features, with pictures](docs/features.md). The screenshots show sample data.

## Install

### Android 9 or newer

1. Download `Minwise-x.y.z.apk` from the [latest release](https://github.com/Anshuman115/minwise/releases/latest) and open it.
2. Follow the first start. It asks for each kind of access and says what it is for.
3. If Android greys out the accessibility switch, open App info for Minwise, choose the menu in the corner and allow restricted settings. Android does this to every app from outside the Play Store that asks for accessibility.

The APK is signed with this certificate. Check it with `apksigner verify --print-certs`.

```
SHA-256 c5b55a7b22302c62884bbf20c6f1e9dc4eee3c0c3a0001422eee669572d809d8
```

### Chrome 123 or newer, and browsers built on it

1. Download `Minwise-chrome-x.y.z.zip` from the [latest release](https://github.com/Anshuman115/minwise/releases/latest) and unpack it to a folder you will keep.
2. Open `chrome://extensions`, turn on Developer mode, choose Load unpacked and pick that folder.
3. Choose your sites. The extension runs only on those.

To update, replace the files in that folder, reload Minwise on `chrome://extensions` and refresh your open tabs.

## Where it works

| | Feeds only | Whole app or site |
| --- | --- | --- |
| Chrome | YouTube, Instagram, X, Reddit, Facebook, LinkedIn, TikTok, Gmail, Hacker News, and any part of any site you point at | Any site |
| Android | YouTube, Instagram, X, Reddit | Any app |

[Which feeds close in each](docs/features.md#which-feeds-close). Apps and sites change often. If a feed gets through, please [open an issue](https://github.com/Anshuman115/minwise/issues).

## Privacy

Rules and history stay on your device. Nothing goes over the network unless you connect an AI, and then only what it needs to answer, to the address you entered. [PRIVACY.md](PRIVACY.md) lists what is kept, what is sent and what each permission is for.

## Documentation

| | |
| --- | --- |
| [Features](docs/features.md) | Everything Minwise does, with pictures |
| [Connect an AI](docs/connect-ai.md) | Set up a service or a model of your own, and what to do when it does not answer |
| [Privacy](PRIVACY.md) | What is kept, what is sent, and every permission |
| [Security](SECURITY.md) | How to report a problem |
| [Contributing](CONTRIBUTING.md) | Build it, test it, change it |
| [Design](DESIGN.md) | The words, the rule model and the look |
| [Changelog](CHANGELOG.md) | What changed in each version |

## License

[GPL 3](LICENSE). The licenses of the font, photographs, icons and libraries in it are in [THIRD_PARTY.md](THIRD_PARTY.md).

Minwise is not connected to any of the apps or sites named here.
