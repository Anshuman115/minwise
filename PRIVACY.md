# Privacy

Minwise has no account, no server and no analytics. This page covers the Android app and the Chrome extension.

## What stays on your device

| What | How long |
| --- | --- |
| Rules, sites, presets, goal and settings | Until you change them |
| Minutes for each app or site you chose, by day | 120 days |
| Today's minutes by quarter of an hour, for the line of the day | Until the next day |
| Passes and noes: when, for what, how many minutes | 120 days on Android, a day in Chrome |
| Finished focus sessions: when and how long | 120 days, on Android only |
| The Gatekeeper's name, your goals and its notes | Until you change them |
| The address, model and key of your AI | Until you change them |

Chats are not kept. One that was interrupted stays in memory for up to 10 minutes, so you can go on with it.

Minwise does not count time in apps and sites you did not choose. To delete everything, uninstall it.

## What leaves your device

Nothing, unless you connect an AI. Then Minwise sends requests only to the address you entered.

**When you get the list of models:** your key, if you entered one.

**Each time you ask for a pass, or test the connection:**

- your key, if you entered one
- what you wrote in this chat
- the app or site, and why it is closed
- the day of the week and the time
- how many passes the AI gave you today
- your goals, and the Gatekeeper's name, strictness and notes
- a random ID, new for each chat

What happens to it there is up to that service. Read its terms, or use a model on your own computer.

Two things protect the key. Plain `http://` is refused outside your own network. Minwise does not follow redirects, so a service cannot pass the key on to another address.

## Backups

A backup is a file you make yourself, in Settings. It holds rules, presets, goal and Gatekeeper, with your goals and its notes. It does not hold the AI key or your history.

An imported backup cannot change where your key is sent. If it brings an AI address that is new, the AI stays off until you turn it on.

On Android, Minwise also stays out of the system's cloud backup and of the transfer to a new phone.

## Permissions on Android

| Permission | What for |
| --- | --- |
| Accessibility | To see which app is in front, and to find its feed by the names of the parts on screen. Needed. It does not keep what is on the screen, what you type or your passwords. |
| Usage access | Optional. To count minutes from before Minwise and from when it was off. |
| Notifications | Optional. To tell you when a break or a session ends. |
| Internet | Only for the AI you connect. |
| Exact alarms | To end a round or a break on the second. |
| Run at startup | To go on with a session after a restart. |
| Vibration | For small ticks on the dial and while you hold a button. |

## Permissions in Chrome

| Permission | What for |
| --- | --- |
| Access to a site | Asked for each site you add, and for the address of your AI. Minwise runs on no other page. |
| `storage` | To keep rules, settings and minutes. |
| `scripting` | To run on the sites you added. |
| `activeTab` | To see which site you are on when you open the popup, and to let you pick a part of it. |
| `alarms` | To end rounds and breaks on time. |
| `notifications` | To tell you when a break or a session ends. |
| `favicon` | To show the icon of each site. |

## Questions

[Open an issue](https://github.com/Anshuman115/minwise/issues). For a security problem, see [SECURITY.md](SECURITY.md).
