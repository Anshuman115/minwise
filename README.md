<p align="center"><img src="docs/icon.png" width="96" alt=""></p>
<h1 align="center">Minwise</h1>
<p align="center">Closes feeds, not apps. For Android and Chrome.</p>
<p align="center">
  <a href="https://github.com/Anshuman115/minwise/releases/latest"><b>Download the APK or the extension</b></a>
</p>

A post someone sent you, a search you typed and a direct message stay open. The home feed, Reels and Shorts close, all the time or in the hours you set. When you want in, an AI you connect asks what for and decides. Without one, you hold a button.

![Android: Today over the mountains, the Gatekeeper asking over YouTube, the dial for a pass, and Focus](docs/android.webp)

![Today in the Chrome extension: the minutes used, the day as one line and a tile for each site](docs/chrome-today.webp)

## What it does

- **Rules.** Close only the feeds or the whole thing: always, during set hours, or except during set hours. Add a daily limit that several apps or sites share.
- **Ask an AI.** Say what you need. The AI you connect asks back, says no, or gives a pass of 1 minute to 1 hour. You can argue with a no or give a better reason. Filler such as "hmm" gets nothing. Five levels of strictness, each with its own voice.
- **Or hold a button.** Without an AI, set the minutes on a dial and hold the button: 10 seconds for 1 minute, 5 seconds more for each further minute, up to 1 hour. You can change both times in Settings.
- **Focus.** One round or many, with breaks. A pass does not open what a session closes.

| Asking for a pass | Rules |
| --- | --- |
| ![The Gatekeeper asks over a blurred page](docs/chrome-gate.webp) | ![Rules as tiles with their hours and limits](docs/chrome-rules.webp) |

![Android: rules, the Gatekeeper with its sample chat, a chat at the gate and a running session](docs/android-more.webp)

The screenshots show sample data.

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

## Where it works

| | Feeds only | Whole app or site |
| --- | --- | --- |
| Chrome | YouTube, Instagram, X, Reddit, Facebook, LinkedIn, TikTok, Gmail, Hacker News, and any part of any site you point at | Any site |
| Android | YouTube, Instagram, X, Reddit | Any app |

Apps and sites change often. If a feed gets through, please [open an issue](https://github.com/Anshuman115/minwise/issues).

## Privacy

- No account, no server, no analytics. Rules and history stay on your device.
- On Android, the accessibility service sees which app is in front and finds feeds by the names of the parts on screen. It does not keep what is on the screen, what you type or your passwords.
- Nothing goes over the network unless you connect an AI model. Then each time you ask, Minwise sends what you write, the name of the app or site, the time, your passes today, your goals, the Gatekeeper's notes and a random ID for the chat to the address you entered.
- The AI key stays out of backups, and an imported backup cannot change where it is sent. Plain `http://` is refused outside your own network.

To report a security problem, use [private vulnerability reporting](https://github.com/Anshuman115/minwise/security/advisories/new) instead of a public issue.

## Connect an AI

In Gatekeeper, enter an OpenAI style address, and a key if the service needs one. Then choose a model from its list. Minwise tests it at once. Any service with that kind of address works, for example a [Bifrost](https://github.com/maximhq/bifrost) gateway with its virtual key as the key. So does a model on your own computer, for example Ollama at `http://localhost:11434/v1`. Ollama has to allow the extension first: start it with `OLLAMA_ORIGINS="chrome-extension://*"`.

While the AI is on, only its answer opens something. If it cannot be reached, nothing opens and you can try again. Three times no within 10 minutes pauses the chat for 1 to 5 minutes, depending on the strictness you set. Switch the AI off to go back to holding the button.

## Backup

Settings has export and import. The file format is shared, and each side takes the parts it understands.

## Build it yourself

Chrome extension, with [Bun](https://bun.sh):

```sh
cd extension
bun install
bun run check && bun test test
bun run build     # extension/dist
```

Android app, with JDK 17 and the Android SDK:

```sh
cd android
./gradlew testDebugUnitTest lintDebug
./gradlew assembleRelease     # app/build/outputs/apk/release
```

Without `android/key.properties` the release build is signed with your debug key.

To publish a release, raise `versionName` and `versionCode` in `android/app/build.gradle.kts` and `version` in `extension/package.json`, say what changed in `CHANGELOG.md`, commit to `main`, then push a tag with the same version:

```sh
git tag v1.6.0
git push origin v1.6.0
```

GitHub Actions tests and builds both, signs the APK with the key in the repository secrets, and publishes them.

- `DESIGN.md`: vocabulary, rules and visual system
- `shared/`: the numbers and Gatekeeper words both sides use, the font, the photographs, and test cases that both sides must pass

## License

[GPL 3](LICENSE). Other people's work in it is listed in [THIRD_PARTY.md](THIRD_PARTY.md).

Minwise is not connected to any of the apps or sites named here.
