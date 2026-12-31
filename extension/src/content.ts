/** Runs only on sites the user added. Hides feeds, places the closed note, covers closed sites, counts time. */
import { clockAt, nextCheckMs, opensAt, verdict, type Verdict } from './engine';
import { gatePage, tellWorker, TURNED_BACK, type ToPage } from './messages';
import { loadPageFont, PAGE_FONT } from './page-font';
import { regionOn, regionsOf, siteForHost, type Region } from './sites';
import { follow, usageNow, type Data } from './store';
import { card, cssVars } from './tokens';
import { moment, reason } from './words';

type State = Pick<Data, 'rules' | 'sites' | 'live' | 'today' | 'prefs'>;

const FLUSH_MS = 15_000;
const root = document.documentElement;
let state: State;
let timer = 0;
let href = '';
/** The path a `first` region was entered on. */
let entry: { region: string; path: string } | null = null;

const style = document.createElement('style');
/** Keeps the page from scrolling under the gate. */
const lock = document.createElement('style');
lock.textContent = 'html,body{overflow:hidden!important}';
let note: { host: HTMLElement; region: Region; text: HTMLElement } | null = null;
let gate: HTMLIFrameElement | null = null;
let covered = false;

/** The site of this page, while it is one the user has added. */
const site = () => {
  const found = siteForHost(state.sites, location.hostname);
  return found && state.sites.on.includes(found.id) ? found : undefined;
};

let since = 0;
let unsent = 0;
/** The page can be scrolled while the address bar or another window has the focus. */
let scrolledAt = -Infinity;
const watching = () =>
  site() !== undefined && document.visibilityState === 'visible' && !covered &&
  (document.hasFocus() || performance.now() - scrolledAt < FLUSH_MS * 2 || [...document.querySelectorAll('video')].some(v => !v.paused));

function count() {
  const now = performance.now();
  // A gap longer than two beats means the computer slept.
  if (since) unsent += Math.min(now - since, FLUSH_MS * 2);
  since = watching() ? now : 0;
}

function flush() {
  count();
  const id = site()?.id;
  if (!id) unsent = 0;
  const seconds = Math.floor(unsent / 1000);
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
  // Chrome paints an opaque sheet behind a frame whose scheme differs from its page's, so the element takes the gate's own.
  gate.style.cssText = `all:initial;position:fixed;inset:0;width:100vw;height:100vh;border:0;z-index:2147483647;color-scheme:dark;background:${card.dim};backdrop-filter:blur(24px)`;
  gate.allow = '';
  root.append(lock, gate);
  gate.addEventListener('load', () => gate?.focus());
}

function closeGate() {
  lock.remove();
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
section{color-scheme:dark;${cssVars()};box-sizing:border-box;max-width:min(420px,100% - 24px);margin:24px auto;padding:28px 22px 22px;border-radius:30px;text-align:center;background:radial-gradient(100% 58% at 50% 0,${card.glow},#0000),${card.base};font:400 16px/24px ${PAGE_FONT};color:var(--text)}
h2{margin:0;font:500 28px/33px ${PAGE_FONT};letter-spacing:-.015em;text-wrap:balance}
p{margin:10px 0 0;color:${card.muted};text-wrap:pretty}p:empty{display:none}.line{margin-top:16px;color:var(--text)}
button{all:unset;display:block;box-sizing:border-box;width:100%;cursor:pointer;margin-top:22px;height:56px;border-radius:28px;background:var(--fill);color:var(--on-fill);font:600 17px/56px ${PAGE_FONT};text-align:center}
button:hover{opacity:.92}
button:focus-visible{outline:2px solid var(--text);outline-offset:3px}
::selection{background:var(--fill);color:var(--on-fill)}`;

function buildNote(region: Region): NonNullable<typeof note> {
  const host = document.createElement('minwise-note');
  const shadow = host.attachShadow({ mode: 'closed' });
  shadow.innerHTML = `<style>${NOTE_CSS}</style><section><h2></h2><p></p><p class="line"></p><button>Open for a while</button></section>`;
  const [text, line] = shadow.querySelectorAll('p');
  // Titles and lines are the user's own text, so they never go through innerHTML.
  shadow.querySelector('h2')!.textContent = region.says ?? `${region.id === 'home' ? `Your ${site()!.title} feed` : region.title} is closed`;
  const { lines, showLines } = state.prefs;
  if (showLines && lines.length) line!.textContent = lines[Math.floor(Math.random() * lines.length)]!;
  shadow.querySelector('button')!.onclick = openGate;
  loadPageFont();
  return { host, region, text: text! };
}

let regions: Region[] = [];
let caption = '';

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
  if (note.text.textContent !== caption) note.text.textContent = caption;
}

function apply() {
  const here = site();
  clearTimeout(timer);
  if (!here) {
    regions = [];
    style.remove();
    cover(false);
    closeGate();
    place();
    observer.disconnect();
    return;
  }
  href = location.href;
  count();
  const at = clockAt();
  const usage = { ...usageNow(state.today) };
  usage[here.id] = (usage[here.id] ?? 0) + unsent / 1000;
  const v = verdict(here.id, state.rules, usage, state.live, at);

  regions = closedRegions(v);
  if (regions.length) {
    const opens = opensAt(here.id, state.rules, usage, state.live, at);
    const why = v.why === 'limit' ? `${reason(v, state.rules, here.title)} ` : '';
    const when = opens ? `Opens ${moment(opens, at.now)}.` : 'Closed all day.';
    const rest = here.custom ? 'The rest of the site still works.' : `Search and ${here.items ?? 'posts'} you open still work.`;
    caption = `${why}${when} ${rest}`;
  }
  const css = regions.flatMap(r => [...r.hide, ...r.over ?? []]).map(s => `${s}{display:none!important}`).join('\n');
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
    if (gate && !gate.isConnected) root.append(lock, gate);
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
