/** Injected on demand. Lets the user point at a part of a page and close it like a feed. */
import { selector as safeSelector } from './backup';
import { siteForHost, type Region } from './sites';
import { change, load, newId } from './store';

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

/** The shortest chain of parents that finds only this element. Positions are the last resort. */
export function selectorFor(el: Element): string {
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

const escape = (s: string) => s.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');

function pick() {
  const host = document.createElement('minwise-picker');
  host.style.cssText = 'all:initial;position:fixed;inset:0;z-index:2147483647;pointer-events:none';
  const shadow = host.attachShadow({ mode: 'closed' });
  shadow.innerHTML = `<style>
    *{box-sizing:border-box}
    #box{position:fixed;display:none;outline:1px solid #ffc928;background:linear-gradient(#ffc928,#ffc928) left top/12px 3px no-repeat,linear-gradient(#ffc928,#ffc928) right top/12px 3px no-repeat,linear-gradient(#ffc928,#ffc928) left bottom/12px 3px no-repeat,linear-gradient(#ffc928,#ffc928) right bottom/12px 3px no-repeat}
    form{font:425 14px/1.4 "Minwise Archivo",sans-serif;pointer-events:auto;position:fixed;left:50%;bottom:16px;translate:-50% 0;width:min(600px,calc(100vw - 24px));padding:12px 16px;border-radius:6px;background:#262821;color:#f2f0e5;display:grid;gap:10px;box-shadow:0 8px 28px #0007;color-scheme:dark}
    form::before{content:'';height:8px;background:repeating-linear-gradient(90deg,#68695b 0 1px,transparent 1px 8px) 0 0/100% 4px no-repeat,repeating-linear-gradient(90deg,#68695b 0 1px,transparent 1px 40px)}
    header,.row{display:flex;gap:8px;flex-wrap:wrap;align-items:center}
    header svg{flex:none}p{margin:0;font-size:17px;font-weight:730;font-stretch:90%}
    label{display:grid;gap:4px;flex:1 1 180px;color:#c8c6b8}
    input,select,button{font:inherit;color:inherit;min-height:44px;border-radius:4px}
    input,select{width:100%;padding:0 8px;background:#181a15;color:#f2f0e5;border:1px solid #68695b}
    button{cursor:pointer;padding:2px 9px;background:#37392f;font-weight:620;border:1px solid transparent}
    button:hover:enabled{border-color:#c8c6b8}button[type=submit]{background:#ffc928;color:#262016}
    :is(button,input,select):focus-visible{outline:2px solid #f2f0e5;outline-offset:2px}
    button:disabled{opacity:.48;cursor:default}[hidden]{display:none!important}
    ::selection{background:#f2f0e5;color:#262821}
  </style><div id="box" aria-hidden="true"></div>
  <form>
    <header><svg width="20" height="20" viewBox="0 0 20 20" fill="none" stroke="currentColor" aria-hidden="true"><path d="M2 7V2h5m6 0h5v5m0 6v5h-5m-6 0H2v-5m8-6v6m-3-3h6"/></svg><p role="status" id="say">Point at the feed and click it.</p></header>
    <div id="edit" hidden class="row"><label>Name<input id="title" maxlength="40" value="Feed"></label>
    <label>Close it on<select id="where"></select></label></div>
    <div class="row"><button type="button" id="wider" disabled>Wider</button><button type="button" id="narrower" disabled>Narrower</button>
    <span style="flex:1"></span><button type="button" id="cancel">Cancel</button><button type="submit" id="save" disabled>Close this part</button></div>
  </form>`;
  void new FontFace('Minwise Archivo', `url(${chrome.runtime.getURL('archivo.woff2')})`, { weight: '100 900', stretch: '62% 125%' })
    .load().then(font => document.fonts.add(font), () => undefined);
  const $ = <T extends HTMLElement>(id: string) => shadow.getElementById(id) as T;
  const box = $('box');
  let target: Element | null = null;
  let chosen = false;
  const inner: Element[] = [];

  const { pathname } = location;
  const section = pathname.split('/').filter(Boolean)[0];
  const where = $<HTMLSelectElement>('where');
  where.append(new Option('This page only', `^${escape(pathname)}(?:[?#]|$)`));
  if (section && pathname !== `/${section}`) where.append(new Option(`Everything under /${section}`, `^/${escape(section)}(?:[/?#]|$)`));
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
    $('say').textContent = 'Everything in the yellow box will close.';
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
  shadow.querySelector('form')!.addEventListener('submit', async e => {
    e.preventDefault();
    if (!target) return;
    const css = selectorFor(target);
    const { sites } = await load('sites');
    const site = siteForHost(sites, location.hostname);
    if (!site || !safeSelector(css)) {
      $('say').textContent = 'This part cannot be described safely. Try Wider.';
      return;
    }
    const region: Region = {
      id: `picked-${newId()}`,
      title: $<HTMLInputElement>('title').value.trim() || 'Feed',
      hide: [css],
      note: css,
      ...(where.value && { path: where.value }),
    };
    await change('sites', s => ({ ...s, picked: { ...s.picked, [site.id]: [...(s.picked[site.id] ?? []), region] } }));
    stop();
  });

  addEventListener('mousemove', move, true);
  addEventListener('click', click, true);
  addEventListener('keydown', keys, true);
  addEventListener('scroll', draw, true);
  document.documentElement.append(host);
}

if (!document.querySelector('minwise-picker')) pick();
