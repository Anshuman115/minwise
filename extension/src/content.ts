/** Runs only on sites the user added. Hides feeds, places the closed note, covers closed sites, counts time. */
import { clockAt, nextCheckMs, opensAt, verdict, type Verdict } from './engine';
import { gatePage, tellWorker, TURNED_BACK, type ToPage } from './messages';
import { loadPageFont, PAGE_FONT } from './page-font';
import { regionOn, regionsOf, siteForHost, type Region } from './sites';
import { follow, usageNow, type Data } from './store';
import { cssVars } from './tokens';
import { moment, span } from './words';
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
  tellWorker({ type: 'use', site: id, seconds }).catch(() => undefined);
}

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
  if (gate) return;
  gate = document.createElement('iframe');
  gate.src = chrome.runtime.getURL(gatePage(site()?.id ?? ''));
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
section{color-scheme:light dark;${cssVars()};box-sizing:border-box;max-width:520px;margin:32px auto;padding:0 12px;font:425 16px/1.5 ${PAGE_FONT};color:var(--text)}
.plate{box-sizing:border-box;padding:16px 20px 20px;border-block:1px solid var(--line);display:grid;gap:4px;justify-items:start;background:var(--ground)}
.meter{display:flex;align-items:center;width:100%;margin:0 0 8px}
.case{display:block;flex:none;width:62px;margin-right:-6px;z-index:1}
i{display:block;position:relative;align-self:flex-end;margin-bottom:10px;height:15px;width:0;background:repeating-linear-gradient(90deg,transparent 0 39px,var(--on-tape) 39px 40px) 0 1px/100% 9px no-repeat,repeating-linear-gradient(90deg,transparent 0 7px,var(--tape-minor) 7px 8px) 0 1px/100% 5px no-repeat,linear-gradient(var(--tape-upper),var(--tape-light) 8%,var(--tape-high) 15%,var(--tape) 46%,var(--tape-low) 84%,var(--tape-lower))}
i::after{content:'';position:absolute;inset:-3px -5px -3px auto;width:6px;background:linear-gradient(90deg,var(--steel-seam),var(--steel) 60%,var(--steel-edge) 60% 85%,var(--steel-seam) 85%);border-radius:1px}
h2{margin:0;font-size:24px;line-height:1.12;font-weight:825;font-stretch:79%;letter-spacing:-.025em}
p{margin:0;color:var(--muted)}p:empty{display:none}
button{all:unset;box-sizing:border-box;cursor:pointer;margin-top:8px;padding:0 14px;height:44px;border-radius:4px;background:var(--tape);color:var(--on-tape);font-size:14px;font-weight:620}
button:hover{background:var(--tape-hover)}button:active{background:var(--tape-press)}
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
  head.textContent = `${region.title} closed`;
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
  loadPageFont();
  return { host, region, text, tape };
}

let regions: Region[] = [];
let caption = { text: '', usedMin: 0 };

function place() {
  const region = regions.find(r => !r.quiet && r.hide.length);
  if (!region) {
    note?.host.remove();
    note = null;
    return;
  }
  const anchor = [...document.querySelectorAll(region.hide.join(', '))].find(e => !e.closest('[hidden]'));
  if (!anchor) return;
  if (note?.region.id !== region.id) {
    note?.host.remove();
    note = buildNote(region);
  }
  if (note.host.nextElementSibling !== anchor) anchor.before(note.host);
  if (note.text.textContent === caption.text) return;
  note.text.textContent = caption.text;
  // Eight pixels a minute, so the ticks on the tape are real minutes.
  note.tape.style.width = `min(${caption.usedMin * 8}px, calc(100% - 65px))`;
}

function apply() {
  const here = site();
  if (!here) return;
  href = location.href;
  count();
  const at = clockAt();
  const usage = { ...usageNow(state.today) };
  usage[here.id] = (usage[here.id] ?? 0) + unsent / 1000;
  const v = verdict(here.id, state.rules, usage, state.live, at);

  regions = closedRegions(v);
  if (regions.length) {
    const opens = opensAt(here.id, state.rules, usage, state.live, at);
    const usedMin = Math.round(usage[here.id]! / 60);
    const text = `${opens ? `Opens ${moment(opens, at.now)}.` : 'Closed all the time.'}${usedMin ? ` You were here ${span(usedMin)} today.` : ''}`;
    caption = { text, usedMin };
  }
  const css = regions.flatMap(r => r.hide).map(s => `${s}{display:none!important}`).join('\n');
  if (style.textContent !== css) style.textContent = css;
  if (!style.isConnected) root.append(style);

  const stopped = regions.some(r => r.first);
  if (stopped || v.close === 'all') document.querySelectorAll<HTMLMediaElement>('video,audio').forEach(m => m.pause());
  cover(v.close === 'all');
  if (v.close === 'none') closeGate();
  place();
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
    place();
    if (regions.some(r => r.first)) document.querySelectorAll<HTMLMediaElement>('video').forEach(m => m.pause());
  }, 60);
});

async function start() {
  await follow(['rules', 'sites', 'live', 'today', 'prefs'], data => {
    state = data;
    apply();
  });
  if (!site()) return;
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
    if (e.data === TURNED_BACK) covered ? tellWorker({ type: 'leave' }) : closeGate();
  });
  chrome.runtime.onMessage.addListener((message: ToPage) => {
    if (message.type === 'gate') openGate();
  });
}

// A page that was open when the extension updated can receive the script twice.
const marker = globalThis as { minwiseRunning?: boolean };
if (!marker.minwiseRunning) {
  marker.minwiseRunning = true;
  void start();
}
