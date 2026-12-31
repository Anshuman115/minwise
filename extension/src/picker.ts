/** Injected on demand. Lets the user point at a part of a page and close it like a feed. */
import { createAction, Told } from './action';
import { loadPageFont, PAGE_FONT } from './page-font';
import { everythingUnder, isSafeSelector, onlyPath } from './picked';
import { siteForHost, withPicked, type Region } from './sites';
import { change, load, newId } from './store';
import { card, cssVars, font, icon, radius, shadow, space, tap, width } from './tokens';

const STABLE = ['data-testid', 'data-test-id', 'data-test', 'role', 'aria-label', 'name'];
/** Ids and classes from build tools change on every release of a site. */
const generated = (s: string) => /\d.*\d|^(?:css|sc|jsx|emotion|styled)-|^[a-zA-Z]{1,2}$/.test(s) || s.length > 40;

function part(el: Element): string {
  const tag = CSS.escape(el.localName);
  if (el.id && !generated(el.id)) return `#${CSS.escape(el.id)}`;
  for (const name of STABLE) {
    const value = el.getAttribute(name);
    if (value && value.length < 60 && !/["\\\n{};@]/.test(value)) return `${tag}[${name}="${value}"]`;
  }
  return tag + [...el.classList].filter(c => !generated(c)).slice(0, 2).map(c => `.${CSS.escape(c)}`).join('');
}

function nth(el: Element): string {
  let n = 1;
  for (let s = el.previousElementSibling; s; s = s.previousElementSibling) if (s.localName === el.localName) n++;
  return `:nth-of-type(${n})`;
}

function selectorFor(el: Element): string {
  let found = '';
  for (const positional of [false, true]) {
    const parts: string[] = [];
    for (let at: Element | null = el; at && at !== document.documentElement; at = at.parentElement) {
      const p = part(at);
      parts.unshift(positional && !p.startsWith('#') ? p + nth(at) : p);
      found = parts.join(' > ');
      if (document.querySelectorAll(found).length === 1) return found;
    }
  }
  return found;
}

function pick() {
  const host = document.createElement('minwise-picker');
  host.style.cssText = 'all:initial;position:fixed;inset:0;z-index:2147483647;pointer-events:none';
  const root = host.attachShadow({ mode: 'closed' });
  root.innerHTML = `<style>
    *{box-sizing:border-box}
    #box{position:fixed;display:none;border-radius:${radius.inner}px;outline:${space.xxs}px solid ${card.accent};box-shadow:0 0 0 100vmax ${card.dim}}
    form{${cssVars()};--font:${PAGE_FONT};color-scheme:dark;font:${font('body')};pointer-events:auto;position:fixed;left:50%;bottom:${space.lg}px;translate:-50% 0;width:min(${width.picker}px,calc(100vw - ${space.xl}px));padding:${space.xl}px;border-radius:${radius.card}px;background:radial-gradient(100% 90% at 50% 0,${card.glow},transparent),${card.base};color:var(--text);display:grid;gap:${space.lg}px;box-shadow:${shadow.card}}
    header,.row{display:flex;gap:${space.sm}px;flex-wrap:wrap;align-items:center}
    header svg{flex:none}p{margin:0;font:${font('title')}}
    label{display:grid;gap:${space.sm}px;flex:1 1 ${width.pick}px;color:${card.quiet};font:${font('label')}}
    input,select,button{font:${font('body')};color:inherit;min-height:${tap}px}
    input,select{width:100%;padding:0 ${space.lg}px;border-radius:${radius.control}px;background:var(--well);color:var(--text);border:thin solid var(--edge)}option{background:${card.base}}
    button{cursor:pointer;padding:${space.sm}px ${space.lg}px;border-radius:${radius.pill}px;background:var(--glass);font:${font('button')};border:0}
    button:hover:enabled{background:var(--press)}button[type=submit]{background:var(--fill);color:var(--on-fill)}button[type=submit]:hover:enabled{background:var(--fill);opacity:.92}
    :is(button,input,select):focus-visible{outline:${space.xxs}px solid var(--text);outline-offset:${space.xxs}px}
    button:active:enabled,button[aria-busy=true]{filter:brightness(.78)}
    button:disabled{opacity:.45;cursor:default}[hidden]{display:none!important}
    ::selection{background:var(--fill);color:var(--on-fill)}
    #cancel{margin-left:auto}
    @media(max-width:500px){button[type=submit]{flex:1}}
  </style><div id="box" aria-hidden="true"></div>
  <form>
    <header><svg width="${icon.md}" height="${icon.md}" viewBox="0 0 20 20" fill="none" stroke="currentColor" aria-hidden="true"><path d="M2 7V2h5m6 0h5v5m0 6v5h-5m-6 0H2v-5m8-6v6m-3-3h6"/></svg><p role="status" id="say">Point at the feed and click it.</p></header>
    <div id="edit" hidden class="row"><label>Name<input id="title" maxlength="40" value="Feed"></label>
    <label>Close it on<select id="where"></select></label></div>
    <div class="row"><button type="button" id="wider" disabled>Wider</button><button type="button" id="narrower" disabled>Narrower</button>
    <button type="button" id="cancel">Cancel</button><button type="submit" id="save" disabled>Close this part</button></div>
  </form>`;
  loadPageFont();
  const $ = <T extends HTMLElement>(id: string) => root.getElementById(id) as T;
  const box = $('box');
  let target: Element | null = null;
  let chosen = false;
  const inner: Element[] = [];

  const { pathname } = location;
  const section = pathname.split('/').filter(Boolean)[0];
  const where = $<HTMLSelectElement>('where');
  where.append(new Option('This page only', onlyPath(pathname)));
  if (section && pathname !== `/${section}`) where.append(new Option(`Everything under /${section}`, everythingUnder(`/${section}`)));
  where.append(new Option('Every page here', ''));

  const draw = () => {
    if (!target) return;
    const r = target.getBoundingClientRect();
    box.style.cssText = `display:block;left:${r.left}px;top:${r.top}px;width:${r.width}px;height:${r.height}px`;
  };
  const move = (e: MouseEvent) => {
    if (chosen || e.composedPath().includes(host)) return;
    target = document.elementFromPoint(e.clientX, e.clientY);
    draw();
  };
  const click = (e: MouseEvent) => {
    if (e.composedPath().includes(host)) return;
    e.preventDefault();
    e.stopImmediatePropagation();
    if (chosen || !target) return;
    chosen = true;
    $('say').textContent = 'Everything in the lit area will close.';
    $('edit').hidden = false;
    for (const id of ['wider', 'narrower', 'save']) $<HTMLButtonElement>(id).disabled = false;
    $('wider').focus();
  };
  const keys = (e: KeyboardEvent) => {
    if (e.key === 'Escape') stop();
  };
  const stop = () => {
    removeEventListener('mousemove', move, true);
    removeEventListener('click', click, true);
    removeEventListener('keydown', keys, true);
    removeEventListener('scroll', draw, true);
    host.remove();
  };

  $('wider').addEventListener('click', () => {
    if (!target?.parentElement || target.parentElement === document.documentElement) return;
    inner.push(target);
    target = target.parentElement;
    draw();
  });
  $('narrower').addEventListener('click', () => {
    target = inner.pop() ?? target?.firstElementChild ?? target;
    draw();
  });
  $('cancel').addEventListener('click', stop);

  const id = `picked-${newId()}`;
  const save = createAction(async () => {
    const css = selectorFor(target!);
    const { sites } = await load('sites');
    const site = siteForHost(sites, location.hostname);
    if (!site || !isSafeSelector(css)) throw new Told('This part cannot be described safely. Try Wider.');
    const region: Region = {
      id,
      title: $<HTMLInputElement>('title').value.trim() || 'Feed',
      hide: [css],
      ...(where.value && { path: where.value }),
    };
    await change('sites', s => withPicked(s, site, region));
  }, phase => {
    const button = $<HTMLButtonElement>('save');
    button.ariaBusy = String(phase.is === 'pending');
    button.textContent = phase.is === 'pending' && phase.slow ? 'Saving' : phase.is === 'error' ? 'Try again' : 'Close this part';
    if (phase.is === 'error') $('say').textContent = phase.why;
    if (phase.is !== 'success') return;
    $('say').textContent = 'Saved. It closes whenever a rule closes the feeds here.';
    $('edit').hidden = true;
    for (const name of ['wider', 'narrower', 'save']) $(name).hidden = true;
    $('cancel').textContent = 'Done';
    setTimeout(stop, 4000);
  }, { once: true, failed: 'This part could not be saved.' });
  root.querySelector('form')!.addEventListener('submit', e => {
    e.preventDefault();
    if (target) save.run();
  });

  addEventListener('mousemove', move, true);
  addEventListener('click', click, true);
  addEventListener('keydown', keys, true);
  addEventListener('scroll', draw, true);
  document.documentElement.append(host);
}

if (!document.querySelector('minwise-picker')) pick();
