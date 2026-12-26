# Minwise

Closes feeds, not apps. An Android app and a Chrome extension that share one kind of rule, one Gatekeeper and one look.

- **Rules:** close only the feeds or the whole thing, all the time, during set hours or except set hours, with an optional daily limit that several apps or sites can share.
- **Check in:** say what you need. The Gatekeeper gives a pass, which you pull out as tape, or a hold with a countdown. It works offline.
- **Focus:** one round or many, with breaks. The full screen tape winds back as time runs out.
- **Emergency pass:** 30 minutes to 24 hours, no arguing.

## Chrome extension

```sh
cd extension
bun install
bun run build
```

Open `chrome://extensions`, turn on Developer mode, choose Load unpacked and pick `extension/dist`. The extension runs only on sites you add.

Checks: `bun run check` and `bun test test`.

## Android app

```sh
cd android
./gradlew assembleRelease
```

The APK lands in `android/app/build/outputs/apk/release/`. The app asks for the access it needs on first start and explains each one. If Android greys out the accessibility switch, open App info for Minwise, choose the menu in the corner and allow restricted settings.

Checks: `./gradlew testDebugUnitTest lintDebug`.

## Use an AI model for the Gatekeeper

Optional. In Gatekeeper, enter an OpenAI style address, a model and a key if the service needs one. A model on your own computer works too, for example Ollama at `http://localhost:11434/v1`. Ollama has to allow the extension first: start it with `OLLAMA_ORIGINS="chrome-extension://*"`. The model can talk and suggest, but the limits you set always win. If it does not answer, the built-in Gatekeeper takes over.

## Backup

Settings has export and import. The file format is shared, and each side takes the parts it understands. The AI key is never in the file.

## Layout

- `DESIGN.md`: vocabulary, rules and visual system
- `shared/`: Gatekeeper lines and limits, font, instrument photographs, and test cases that both sides must pass
