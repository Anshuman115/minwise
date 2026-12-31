import { logged, refused } from './action';
import { addUse, settleSession } from './actions';
import { MIN, phaseAt, type Live } from './engine';
import { answer, type ToWorker } from './messages';
import { originsOf, sitesOn } from './sites';
import { load } from './store';
import { BADGE } from './tokens';
import { span } from './words';

const SCRIPT = 'sites';

async function syncScripts() {
  const origins = sitesOn((await load('sites')).sites).flatMap(originsOf);
  const allowed = await Promise.all(origins.map(o => chrome.permissions.contains({ origins: [o] })));
  const matches = origins.filter((_, i) => allowed[i]);
  const [existing] = await chrome.scripting.getRegisteredContentScripts({ ids: [SCRIPT] });
  if (!matches.length) {
    if (existing) await chrome.scripting.unregisterContentScripts({ ids: [SCRIPT] });
    return;
  }
  const script = { id: SCRIPT, matches, js: ['content.js'], runAt: 'document_start' as const, persistAcrossSessions: true };
  if (existing) await chrome.scripting.updateContentScripts([script]);
  else await chrome.scripting.registerContentScripts([script]);

  // Pages that are already open join in without a reload.
  for (const tab of await chrome.tabs.query({ url: matches })) {
    if (tab.id !== undefined) {
      chrome.scripting.executeScript({ target: { tabId: tab.id }, files: ['content.js'], injectImmediately: true }).catch(refused('join an open tab'));
    }
  }
}

/** Overlapping runs would race on the one registration, so they queue. */
let syncing = Promise.resolve();
const sync = () => {
  syncing = syncing.then(syncScripts).catch(logged('update the sites'));
};

/** Shows the minutes left and wakes for the next one, so the badge stays right and the phase change lands on time. */
async function readSession() {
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
const syncSession = () => {
  readSession().catch(logged('update the session'));
};

async function tellPhase(before: string) {
  const { live: { session } } = await load('live');
  if (session) {
    const { phase, round } = phaseAt(session, Date.now());
    if (phase !== before) {
      const [title, message] = {
        break: ['Break', `${span(session.breakMin)}.`],
        focus: ['Focus', `Round ${round} of ${session.rounds}. ${span(session.focusMin)}.`],
        done: ['Session finished', `${span(session.focusMin * session.rounds)} of focus.`],
      }[phase] as [string, string];
      await chrome.notifications.create({ type: 'basic', iconUrl: 'icon128.png', title, message });
    }
  }
}

chrome.runtime.onInstalled.addListener(({ reason }) => {
  sync();
  syncSession();
  if (reason === 'install') chrome.tabs.create({ url: 'app.html' }).catch(logged('open the first page'));
});
chrome.runtime.onStartup.addListener(syncSession);
chrome.permissions.onAdded.addListener(sync);
chrome.permissions.onRemoved.addListener(sync);
// A notification that fails must not stop the clock of the session.
chrome.alarms.onAlarm.addListener(alarm => {
  tellPhase(alarm.name).catch(logged('announce the phase')).finally(syncSession);
});
chrome.storage.onChanged.addListener((changes, area) => {
  if (area !== 'local') return;
  if (changes.sites) sync();
  if (changes.live) {
    const was = changes.live.oldValue as Live | undefined;
    const is = changes.live.newValue as Live | undefined;
    if (was?.session?.startedAt !== is?.session?.startedAt) syncSession();
  }
});

chrome.runtime.onMessage.addListener((message: ToWorker, sender, reply) => {
  if (message.type === 'use') return answer(addUse(message.site, message.seconds), reply);
  // Going back could land on another closed page of the same site.
  return answer(chrome.tabs.update(sender.tab!.id!, { url: 'chrome://newtab/' }), reply);
});
