import { addUse, settleSession } from './actions';
import { MIN, phaseAt, type Live } from './engine';
import type { ToWorker } from './messages';
import { originsOf, sitesOn } from './sites';
import { load } from './store';
import { BADGE } from './tokens';
import { span } from './words';

const SCRIPT = 'sites';

/** Puts the page script on the chosen sites. `again` also starts it in open pages when the list has not changed. */
async function syncScripts(again: boolean) {
  const origins = sitesOn((await load('sites')).sites).flatMap(originsOf);
  const allowed = await Promise.all(origins.map(o => chrome.permissions.contains({ origins: [o] })));
  const matches = origins.filter((_, i) => allowed[i]);
  const [existing] = await chrome.scripting.getRegisteredContentScripts({ ids: [SCRIPT] });
  if (!matches.length) {
    if (existing) await chrome.scripting.unregisterContentScripts({ ids: [SCRIPT] });
    return;
  }
  if (existing && !again && [...existing.matches ?? []].sort().join() === [...matches].sort().join()) return;
  const script = { id: SCRIPT, matches, js: ['content.js'], runAt: 'document_start' as const, persistAcrossSessions: true };
  if (existing) await chrome.scripting.updateContentScripts([script]);
  else await chrome.scripting.registerContentScripts([script]);

  // Pages that are already open join in without a reload.
  for (const tab of await chrome.tabs.query({ url: matches })) {
    if (tab.id !== undefined) {
      chrome.scripting.executeScript({ target: { tabId: tab.id }, files: ['content.js'], injectImmediately: true }).catch(() => undefined);
    }
  }
}

/** Overlapping runs would race on the one registration, so they queue. */
let syncing = Promise.resolve();
const sync = (again = false) => (syncing = syncing.then(() => syncScripts(again)).catch(console.error));

/** Shows the minutes left and wakes for the next one, so the badge stays right and the phase change lands on time. */
async function syncSession() {
  const { live: { session } } = await load('live');
  const now = Date.now();
  const at = session && phaseAt(session, now);
  await chrome.alarms.clearAll();
  await chrome.action.setBadgeText({ text: at?.leftMs ? String(Math.ceil(at.leftMs / MIN)) : '' });
  if (!at) return;
  if (at.phase === 'done') return settleSession();
  await chrome.action.setBadgeBackgroundColor({ color: BADGE });
  // Named after the phase it was set in, so the wake can tell whether another one has begun.
  await chrome.alarms.create(at.phase, { when: now + (at.leftMs % MIN || MIN) });
}

async function wake(before: string) {
  const { live: { session } } = await load('live');
  if (session) {
    const { phase, round } = phaseAt(session, Date.now());
    if (phase !== before) {
      const [title, message] = {
        break: ['Break', `${span(session.breakMin)}. Your sites are open.`],
        focus: ['Focus', `Round ${round} of ${session.rounds}. ${span(session.focusMin)}.`],
        done: ['Session finished', `${span(session.focusMin * session.rounds)} of focus.`],
      }[phase] as [string, string];
      await chrome.notifications.create({ type: 'basic', iconUrl: 'icon128.png', title, message });
    }
  }
  await syncSession();
}

// Every time the worker starts, not only after an install: a browser can lose the registration, and then nothing closes.
void sync();

chrome.runtime.onInstalled.addListener(({ reason }) => {
  void sync(true);
  void syncSession();
  if (reason === 'install') void chrome.tabs.create({ url: 'app.html' });
});
chrome.runtime.onStartup.addListener(() => void syncSession());
chrome.permissions.onAdded.addListener(() => void sync());
chrome.permissions.onRemoved.addListener(() => void sync());
chrome.alarms.onAlarm.addListener(alarm => void wake(alarm.name));
chrome.storage.onChanged.addListener((changes, area) => {
  if (area !== 'local') return;
  if (changes.sites) void sync();
  if (changes.live) {
    const was = changes.live.oldValue as Live | undefined;
    const is = changes.live.newValue as Live | undefined;
    if (was?.session?.startedAt !== is?.session?.startedAt) void syncSession();
  }
});

chrome.runtime.onMessage.addListener((message: ToWorker, sender) => {
  if (message.type === 'use') void addUse(message.site, message.seconds);
  else if (message.type === 'start') void sync(true);
  else if (sender.tab?.id !== undefined) {
    // Going back could land on another closed page of the same site.
    void chrome.tabs.update(sender.tab.id, { url: 'chrome://newtab/' });
  }
});
