import { dayKey, phaseAt, type Live } from './engine';
import { originsOf, siteById, type SiteSettings } from './sites';
import { change, KEEP_DAYS, load, save } from './store';
import { span } from './words';

const SCRIPT = 'sites';
const PHASE = 'phase';

/** Registers the content script for exactly the sites that are on and permitted. */
async function syncScripts(sites?: SiteSettings) {
  const settings = sites ?? (await load('sites')).sites;
  const origins = settings.on.flatMap(id => originsOf(siteById(settings, id) ?? { id, title: '', hosts: [], regions: [] }));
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
      chrome.scripting.executeScript({ target: { tabId: tab.id }, files: ['content.js'], injectImmediately: true }).catch(() => undefined);
    }
  }
}

/** Overlapping runs would race on the one registration, so they queue. */
let syncing = Promise.resolve();
const sync = (sites?: SiteSettings) => (syncing = syncing.then(() => syncScripts(sites)).catch(console.error));

async function addUse(site: string, seconds: number) {
  const key = dayKey();
  const { today } = await load('today');
  if (today.key !== key) {
    const oldest = dayKey(new Date(Date.now() - KEEP_DAYS * 86_400_000));
    await change('days', days => Object.fromEntries(Object.entries({ ...days, [today.key]: today.usage }).filter(([day]) => day >= oldest)));
    await save({ today: { key, usage: {} } });
  }
  await change('today', t => ({ key, usage: { ...t.usage, [site]: (t.usage[site] ?? 0) + seconds } }));
}

/** Two tabs can report at once. One at a time, or the day could roll over twice. */
let using: Promise<unknown> = Promise.resolve();

async function syncSession() {
  const { live } = await load('live');
  await chrome.alarms.clear(PHASE);
  if (!live.session) return chrome.action.setBadgeText({ text: '' });
  const now = Date.now();
  const at = phaseAt(live.session, now - live.session.startedAt);
  if (at.phase === 'done') {
    await chrome.action.setBadgeText({ text: '' });
    return change('live', l => ({ ...l, session: null }));
  }
  await chrome.action.setBadgeBackgroundColor({ color: '#ffc91f' });
  await chrome.action.setBadgeText({ text: String(Math.ceil(at.leftMs / 60_000)) });
  // Wakes on the next whole minute left, so the badge stays right and the phase change lands on time.
  await chrome.alarms.create(PHASE, { when: now + (at.leftMs % 60_000 || 60_000) });
}

async function phaseAlarm() {
  const { live: { session } } = await load('live');
  if (session) {
    const elapsed = Date.now() - session.startedAt;
    const before = phaseAt(session, Math.max(0, elapsed - 50_000));
    const after = phaseAt(session, elapsed);
    if (after.phase !== before.phase) {
      const [title, message] =
        after.phase === 'break' ? ['Break', `${span(session.breakMin)}. Your sites are open.`]
        : after.phase === 'focus' ? ['Focus', `Round ${after.round} of ${session.rounds}. ${span(session.focusMin)}.`]
        : ['Session finished', `${span(session.focusMin * session.rounds)} of focus.`];
      await chrome.notifications.create({ type: 'basic', iconUrl: 'icon128.png', title, message });
      if (after.phase === 'done') {
        await change('log', log => [...log, { at: Date.now(), kind: 'session', target: '', minutes: session.focusMin * session.rounds }]);
      }
    }
  }
  await syncSession();
}

chrome.runtime.onInstalled.addListener(({ reason }) => {
  void sync();
  void syncSession();
  if (reason === 'install') void chrome.tabs.create({ url: 'app.html' });
});
chrome.runtime.onStartup.addListener(() => void syncSession());
chrome.permissions.onAdded.addListener(() => void sync());
chrome.permissions.onRemoved.addListener(() => void sync());
chrome.alarms.onAlarm.addListener(alarm => {
  if (alarm.name === PHASE) void phaseAlarm();
});
chrome.storage.onChanged.addListener((changes, area) => {
  if (area !== 'local') return;
  if (changes.sites) void sync(changes.sites.newValue as SiteSettings | undefined);
  if (changes.live) {
    // Only this extension writes the key, always as a whole Live.
    const was = changes.live.oldValue as Live | undefined;
    const is = changes.live.newValue as Live | undefined;
    if (was?.session?.startedAt !== is?.session?.startedAt) void syncSession();
  }
});

type Message = { type: 'use'; site: string; seconds: number } | { type: 'leave' };

chrome.runtime.onMessage.addListener((message: Message, sender) => {
  if (message.type === 'use') {
    using = using.then(() => addUse(message.site, message.seconds)).catch(console.error);
  } else if (message.type === 'leave' && sender.tab?.id !== undefined) {
    // Going back could land on another closed page of the same site.
    void chrome.tabs.update(sender.tab.id, { url: 'chrome://newtab/' });
  }
});
