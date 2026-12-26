/** Runs only on sites the user added. Hides feeds, places the closed note, covers closed sites, counts time. */
import { clock, nextCheckMs, verdict, type Verdict } from './engine';
import { regionOn, regionsOf, siteForHost, type Region } from './sites';
import { load, usageNow, type Data } from './store';
import { opensAt, span } from './words';
import { caseDrawing } from './ui/case';

type State = Pick<Data, 'rules' | 'sites' | 'live' | 'today' | 'prefs'>;

const FLUSH_MS = 15_000;
const root = document.documentElement;
let state: State;
let timer = 0;
let href = '';
/** The path a `first` region was entered on. */
let entry: { region: string; path: string } | null = null;

const style = document.createElement('style');
let note: { host: HTMLElement; region: Region; text: HTMLElement; tape: HTMLElement } | null = null;
let gate: HTMLIFrameElement | null = null;
let covered = false;

const site = () => siteForHost(state.sites, location.hostname);

/* Time */

let since = 0;
let unsent = 0;
/** The page can be scrolled while the address bar or another window has the focus. */
let scrolledAt = -Infinity;
const watching = () =>
  document.visibilityState === 'visible' && !covered &&
  (document.hasFocus() || performance.now() - scrolledAt < FLUSH_MS * 2 || [...document.querySelectorAll('video')].some(v => !v.paused));

function count() {
  const now = performance.now();
  // A gap longer than two beats means the computer slept.
  if (since) unsent += Math.min(now - since, FLUSH_MS * 2);
  since = watching() ? now : 0;
}

function flush() {
  count();
  const seconds = Math.floor(unsent / 1000);
  const id = site()?.id;
  if (!seconds || !id) return;
  unsent -= seconds * 1000;
  chrome.runtime.sendMessage({ type: 'use', site: id, seconds }).catch(() => undefined);
}

/* Closing */

function closedRegions(v: Verdict): Region[] {
  const here = site();
  if (!here || v.close !== 'feeds') return [];
  const path = location.pathname + location.search + location.hash;
  const matching = regionsOf(state.sites, here).filter(r => regionOn(state.sites, here, r) && (!r.path || new RegExp(r.path).test(path)));
  const first = matching.find(r => r.first);
  if (!first) entry = null;
  // Arriving at the feed itself, with no item in the address, is not opening one on purpose.
  else if (entry?.region !== first.id) entry = { region: first.id, path: location.pathname.split('/')[2] ? location.pathname : '' };
  return matching.filter(r => !r.first || entry?.path !== location.pathname);
}

function openGate() {
  if (gate || !state) return;
  gate = document.createElement('iframe');
  gate.src = `${chrome.runtime.getURL('gate.html')}?site=${site()?.id}`;
  gate.style.cssText = 'all:initial;position:fixed;inset:0;width:100vw;height:100vh;border:0;z-index:2147483647;background:Canvas;color-scheme:light dark';
  gate.allow = '';
  root.append(gate);
  gate.addEventListener('load', () => gate?.focus());
}

function closeGate() {
  gate?.remove();
  gate = null;
}

const pause = (e: Event) => (e.target as HTMLMediaElement).pause();

function cover(on: boolean) {
  if (on === covered) return;
  covered = on;
  if (on) {
    document.addEventListener('play', pause, true);
    openGate();
  } else {
    document.removeEventListener('play', pause, true);
    closeGate();
  }
}

const NOTE_CSS = `
:host{all:initial;display:block;width:100%;contain:content}
section{color-scheme:light dark;--ground:light-dark(#eeece4,#191a18);--text:light-dark(#22231d,#f2f0e5);--muted:light-dark(#5d5c50,#b6b4a7);--line:light-dark(#c6c1b3,#44453c);box-sizing:border-box;max-width:520px;margin:32px auto;padding:0 12px;font:425 16px/1.5 "Minwise Archivo",sans-serif;color:var(--text)}
.plate{box-sizing:border-box;padding:16px 20px 20px;border-block:1px solid var(--line);display:grid;gap:4px;justify-items:start;background:var(--ground)}
.meter{display:flex;align-items:center;width:100%;margin:0 0 8px}
.case{display:block;flex:none;width:62px;margin-right:-6px;z-index:1}
i{display:block;position:relative;align-self:flex-end;margin-bottom:10px;height:15px;width:0;background:repeating-linear-gradient(90deg,transparent 0 39px,#262016 39px 40px) 0 1px/100% 9px no-repeat,repeating-linear-gradient(90deg,transparent 0 7px,#956811 7px 8px) 0 1px/100% 5px no-repeat,linear-gradient(#b78013,#ffdf6d 8%,#ffd34a 15%,#ffc928 46%,#f7bb1f 84%,#c98d0d)}
i::after{content:'';position:absolute;inset:-3px -5px -3px auto;width:6px;background:linear-gradient(90deg,#42453b,#73766d 60%,#e0e1d7 60% 85%,#42453b 85%);border-radius:1px}
h2{margin:0;font-size:24px;line-height:1.12;font-weight:825;font-stretch:79%;letter-spacing:-.025em}
p{margin:0;color:var(--muted)}p:empty{display:none}
button{all:unset;box-sizing:border-box;cursor:pointer;margin-top:8px;padding:0 14px;height:44px;border-radius:4px;background:#ffc928;color:#262016;font-size:14px;font-weight:620}
button:hover{background:#ffdb64}button:active{background:#edb31c}
button:focus-visible{outline:2px solid var(--text);outline-offset:3px}
::selection{background:var(--text);color:var(--ground)}`;

function buildNote(region: Region): NonNullable<typeof note> {
  const host = document.createElement('minwise-note');
  const shadow = host.attachShadow({ mode: 'closed' });
  const css = document.createElement('style');
  css.textContent = NOTE_CSS;
  const section = document.createElement('section');
  const box = document.createElement('div');
  box.className = 'plate';
  const meter = document.createElement('div');
  meter.className = 'meter';
  meter.setAttribute('aria-hidden', 'true');
  meter.innerHTML = caseDrawing(true);
  const tape = document.createElement('i');
  meter.append(tape);
  const head = document.createElement('h2');
  head.textContent = `${region.title.replace(/ after the first one$/, '')} closed`;
  const text = document.createElement('p');
  const line = document.createElement('p');
  if (state.prefs.showLines && state.prefs.lines.length) {
    line.textContent = state.prefs.lines[Math.floor(Math.random() * state.prefs.lines.length)]!;
  }
  const button = document.createElement('button');
  button.type = 'button';
  button.textContent = 'Check in';
  button.addEventListener('click', openGate);
  box.append(meter, head, text, line, button);
  section.append(box);
  shadow.append(css, section);
  void new FontFace('Minwise Archivo', `url(${chrome.runtime.getURL('archivo.woff2')})`, { weight: '100 900', stretch: '62% 125%' })
    .load().then(font => document.fonts.add(font), () => undefined);
  return { host, region, text, tape };
}

let regions: Region[] = [];

/** Puts the note where the feed was. Called again whenever the page may have redrawn. */
function place(v: Verdict) {
  const region = regions.find(r => r.note);
  if (!region) {
    note?.host.remove();
    note = null;
    return;
  }
  const anchor = [...document.querySelectorAll(region.note!)].find(e => e.isConnected && !e.closest('[hidden]'));
  if (!anchor) return;
  if (note?.region.id !== region.id) {
    note?.host.remove();
    note = buildNote(region);
  }
  if (note.host.nextElementSibling !== anchor) anchor.before(note.host);
  const opens = opensAt(v, state.rules, clock());
  const used = Math.round((usageNow(state.today)[site()?.id ?? ''] ?? 0) / 60);
  const text = `${opens ? `Opens ${opens}.` : 'Closed all the time.'}${used ? ` You were here ${span(used)} today.` : ''}`;
  if (note.text.textContent === text) return;
  note.text.textContent = text;
  // Eight pixels a minute, so the ticks on the tape are real minutes.
  note.tape.style.width = `min(${used * 8}px, calc(100% - 65px))`;
}

let current: Verdict = { close: 'none', why: null, by: null };

function apply() {
  const here = site();
  if (!here) return;
  href = location.href;
  count();
  const at = clock();
  const usage = { ...usageNow(state.today) };
  usage[here.id] = (usage[here.id] ?? 0) + unsent / 1000;
  current = verdict(here.id, state.rules, usage, state.live, at);

  regions = closedRegions(current);
  const css = regions.flatMap(r => r.hide).map(s => `${s}{display:none!important}`).join('\n');
  if (style.textContent !== css) style.textContent = css;
  if (!style.isConnected) root.append(style);

  const stopped = regions.some(r => r.first);
  if (stopped || current.close === 'all') document.querySelectorAll<HTMLMediaElement>('video,audio').forEach(m => m.pause());
  cover(current.close === 'all');
  if (gate && !covered && current.close === 'none') closeGate();
  place(current);
  // Watch the page only while there is something to keep in place.
  if (regions.length || covered) observer.observe(root, { childList: true, subtree: true });
  else observer.disconnect();

  clearTimeout(timer);
  const wait = nextCheckMs(here.id, state.rules, usage, state.live, at);
  // Long timers drift through sleep, so look again at least every 15 minutes.
  if (wait !== null) timer = window.setTimeout(apply, Math.min(wait, 900_000));
}

let queued = false;
const observer = new MutationObserver(() => {
  if (queued) return;
  queued = true;
  setTimeout(() => {
    queued = false;
    if (location.href !== href) return apply();
    if (gate && !gate.isConnected) root.append(gate);
    place(current);
    if (regions.some(r => r.first)) document.querySelectorAll<HTMLMediaElement>('video').forEach(m => m.pause());
  }, 60);
});

async function start() {
  state = await load('rules', 'sites', 'live', 'today', 'prefs');
  if (!site()) return;
  apply();
  chrome.storage.onChanged.addListener((changes, area) => {
    if (area !== 'local') return;
    let relevant = false;
    for (const key of ['rules', 'sites', 'live', 'today', 'prefs'] as const) {
      if (!changes[key]) continue;
      state = { ...state, [key]: changes[key].newValue };
      relevant = true;
    }
    if (relevant) apply();
  });
  const moved = () => location.href !== href && apply();
  (window as { navigation?: EventTarget }).navigation?.addEventListener('currententrychange', moved);
  addEventListener('popstate', moved);
  document.addEventListener('visibilitychange', () => {
    flush();
    if (document.visibilityState === 'visible') apply();
  });
  addEventListener('focus', count);
  addEventListener('blur', count);
  addEventListener('wheel', () => {
    scrolledAt = performance.now();
    if (!since) count();
  }, { passive: true });
  addEventListener('pagehide', flush);
  setInterval(flush, FLUSH_MS);
  addEventListener('message', e => {
    if (!gate || e.source !== gate.contentWindow) return;
    if (e.data === 'minwise:stay') covered ? chrome.runtime.sendMessage({ type: 'leave' }) : closeGate();
  });
  chrome.runtime.onMessage.addListener((message: { type: string }) => {
    if (message.type === 'gate') openGate();
  });
}

// A page that was open when the extension updated can receive the script twice.
const marker = globalThis as { minwiseRunning?: boolean };
if (!marker.minwiseRunning) {
  marker.minwiseRunning = true;
  void start();
}
