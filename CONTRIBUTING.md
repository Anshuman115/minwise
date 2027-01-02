# Contributing

## A feed gets through

This is the most useful thing to report, because apps and sites change often. [Open an issue](https://github.com/Anshuman115/minwise/issues) with:

- the app or site, and its version on Android
- the address in Chrome, or how you got to the screen on Android
- the version of Minwise, and the language of the app or site
- a screenshot, without anything private in it

## Build it

Chrome extension, with [Bun](https://bun.sh):

```sh
cd extension
bun install
bun run check && bun test test
bun run build     # extension/dist, for Load unpacked
```

Android app, with JDK 17 and the Android SDK:

```sh
cd android
./gradlew testDebugUnitTest lintDebug
./gradlew assembleRelease     # app/build/outputs/apk/release
```

Without `android/key.properties`, the release build is signed with your debug key. It does not install over a release from GitHub.

Website, after `bun install` in `extension`:

```sh
cd site
bun build.ts     # site/dist
```

## Find your way

| Folder | What is in it |
| --- | --- |
| `shared/` | What both sides use: limits, the Gatekeeper's words, the font, the photographs, and `vectors.json` with test cases for the rules |
| `extension/src/` | `engine.ts` decides what is closed, `sites.ts` knows the feeds, `content.ts` covers them on the page, `keeper.ts` talks to the AI |
| `extension/src/ui/` | The pages, the popup and the Gate |
| `android/.../engine/` | The same rules and Gatekeeper in Kotlin |
| `android/.../guard/` | The accessibility service. `Surfaces.kt` finds the feeds, `Covers.kt` covers them |
| `android/.../gate/`, `today/`, `rules/`, `focus/`, `keeper/` | One folder for each screen |
| `site/` | The website, built from the extension's own parts |

## Change it

- **A feed on a website:** add or fix its entry in `extension/src/sites.ts`.
- **A feed in an app:** change `Surfaces.kt`, and add the screen to `SurfacesTest.kt`.
- **How rules work:** change `shared/vectors.json` first. Both engines must pass it.
- **A screen:** read [DESIGN.md](DESIGN.md) first. Sizes and colours come from the two design files, and `bun run check` fails on any other.
- **Anything that waits:** use the shared action. [AGENTS.md](AGENTS.md) has the table.

For something bigger, open an issue first, so we can agree on it before you build it. Say what changed for the user in `CHANGELOG.md`, under "Unreleased".

What you contribute is under the [GPL 3](LICENSE), like the rest.

## Publish a release

For maintainers. Raise `versionName` and `versionCode` in `android/app/build.gradle.kts` and `version` in `extension/package.json`. Rename "Unreleased" in `CHANGELOG.md` to the version. Commit to `main`, then push a tag:

```sh
git tag vx.y.z
git push origin vx.y.z
```

GitHub Actions tests and builds both, signs the APK with the key in the repository secrets, and publishes them.
