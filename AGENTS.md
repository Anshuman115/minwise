# Minwise

`DESIGN.md` has the words, the rule model and the look. Read it before changing a screen or a rule.

## Anything the user sets off that waits

Run it through the shared action: idle, pending, success or error. It locks a second press, shows progress after 200 ms, ends in an error after a time limit, and keeps the input for "Try again".

| Where | Use |
| --- | --- |
| Extension, a button | `<Act work={...}>`, or `useAction` with `<ActionButton of={...}>` when the page needs the state |
| Extension, a switch, slider or field that saves | `useSaved`: the last value wins, nothing locks |
| Extension, outside a page | `createAction` in `src/action.ts` |
| Android | `UserAction` in `kit/UserAction.kt`, held in an object or a model so it outlives the screen |

- Keep plain choices and drafts in ordinary state. Only what waits is an action.
- When a view can close in the middle, give the action a `keep` key (extension), or call `EndsWithScreen()` where its result is shown (Android).
- Every message between parts of the extension gets an answer: `tellWorker` or `tellPage` in `src/messages.ts` to send, `answer` to reply.
- Write `failed` for the user: what did not happen, in one short sentence.
- Send a caught error to the user, or to the log with `logged` or `Log`.
- Make everything that can be pressed a `button`, a link, or a Compose `clickable` with a role.

## Checks

- `cd extension && bun run check && bun test test`. The check covers types, unhandled promises, these rules in both apps, and design tokens.
- `cd android && ./gradlew testDebugUnitTest lintDebug`
- `cd site && bun build.ts`
