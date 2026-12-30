import { endPass } from '../actions';
import { tellPage } from '../messages';
import { originsOf, siteAt, siteForHost, withSites } from '../sites';
import { change } from '../store';
import { countdown, reason, span } from '../words';
import { Air, Digits } from './horizon';
import { data, dayLeft, Fav, Icon, Mark, mount, now, opening, sitesOn, statusOf, usage } from './kit';

const [tab] = await chrome.tabs.query({ active: true, currentWindow: true });
const url = tab?.url?.startsWith('http') ? new URL(tab.url) : null;
const page = (hash: string) => () => void chrome.tabs.create({ url: `app.html#${hash}` }).then(() => close());

function Here({ url, tabId }: { url: URL; tabId: number }) {
  const { sites, rules } = data.value;
  const known = siteForHost(sites, url.hostname);
  if (!known || !sites.on.includes(known.id)) {
    const next = siteAt(sites, url.hostname);
    if (!next) return null;
    const add = async () => {
      // The browser closes this popup while it asks, so the site is saved first and starts once access is given.
      void change('sites', s => withSites(s, [next]));
      await chrome.permissions.request({ origins: originsOf(next) });
    };
    return (
      <section class="pop-site stack">
        <div class="tight"><h2>{next.title}</h2><p class="muted small">Minwise does not run on this site.</p></div>
        <button class="btn main" onClick={add}>Add this site</button>
      </section>
    );
  }
  const v = statusOf(known.id);
  const pass = data.value.live.passes[known.id] ?? 0;
  const ruled = rules.some(r => r.on && r.targets.includes(known.id));
  const opens = opening(known.id);
  const act = async (run: () => Promise<unknown>) => {
    await run();
    close();
  };
  return (
    <section class="pop-site stack">
      <div class="row"><Fav of={known} size={28} /><h2 class="grow">{known.title}</h2><span>{span((usage()[known.id] ?? 0) / 60)}</span></div>
      <p class="muted">
        {v.close !== 'none' ? `${reason(v, rules, known.title)}${opens ? ` Opens ${opens}.` : ''}`
          : v.why === 'pass' ? `Open for ${countdown(pass - now.value)} more.`
          : ruled ? 'Open right now.' : 'No rule closes this site yet.'}
      </p>
      <div class="row wrap">
        {v.close !== 'none' && <button class="btn main" onClick={() => act(() => tellPage(tabId, { type: 'gate' }))}>Open for a while</button>}
        {v.why === 'pass' && <button class="btn main" onClick={() => void endPass(known.id)}>Close it now</button>}
        {!ruled && <button class={`btn${v.close === 'none' && v.why !== 'pass' ? ' main' : ''}`} onClick={page('rules/new')}>Make a rule</button>}
        <button class="btn" onClick={() => act(() => chrome.scripting.executeScript({ target: { tabId }, files: ['picker.js'] }))}><Icon name="pick" size={18} />Pick a part to close</button>
      </div>
    </section>
  );
}

function Popup() {
  const { live } = data.value;
  const used = usage();
  const { number, under, light } = dayLeft();
  const top = sitesOn().filter(s => (used[s.id] ?? 0) >= 60).sort((a, b) => used[b.id]! - used[a.id]!).slice(0, 4);
  return (
    <div class="pop">
      <Air horizon={146} light={light} sun={4} below={42}><p class="reading"><Digits text={number} /><span>{under}</span></p></Air>
      {url && tab?.id !== undefined && <Here url={url} tabId={tab.id} />}
      {top.length > 0 && (
        <ul class="uses">
          {top.map(s => <li key={s.id}><Fav of={s} size={24} /><span class="grow">{s.title}</span><span>{span(used[s.id]! / 60)}</span></li>)}
        </ul>
      )}
      <footer>
        <button class="btn plain" onClick={page('today')}><Mark size={20} />Open Minwise</button>
        <button class="btn plain" onClick={live.session ? () => void chrome.tabs.create({ url: 'session.html' }) : page('focus')}><Icon name="focus" size={18} />{live.session ? 'Show session' : 'Focus'}</button>
      </footer>
    </div>
  );
}

await mount(() => <Popup />);
