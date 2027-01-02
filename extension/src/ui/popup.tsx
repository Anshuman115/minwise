import { signal } from '@preact/signals';
import { Told } from '../action';
import { endPass } from '../actions';
import { forget, recall } from '../kept';
import { tellPage } from '../messages';
import { originsOf, siteAt, siteForHost, withSites } from '../sites';
import { change } from '../store';
import { icon } from '../tokens';
import { countdown, reason, span } from '../words';
import { complain, say } from './action';
import { MinuteArc } from './instruments';
import { Act, data, Fav, Icon, Mark, minutesOf, mount, now, opening, sitePair, sitesOn, statusOf, usage } from './kit';

const [tab] = await chrome.tabs.query({ active: true, currentWindow: true });
const url = tab?.url?.startsWith('http') ? new URL(tab.url) : null;
/** An imported site can be on the list before Chrome lets Minwise run on it. */
const allowed = signal(url !== null && await chrome.permissions.contains({ origins: [`${url.protocol}//${url.hostname}/*`] }));
const show = (page: string) => () => chrome.tabs.create({ url: page });
const shut = () => close();

/** The browser closes this popup while it asks for access, so the next one says how that ended. */
const asking = `access:${url?.hostname}`;
if (await recall(asking, 5 * 60_000)) {
  if (allowed.value) say('Minwise runs on this site now.');
  else complain('The browser did not give access to this site.');
  forget(asking);
}

function Here({ url, tabId }: { url: URL; tabId: number }) {
  const { sites, rules } = data.value;
  const known = siteForHost(sites, url.hostname);
  const added = known && sites.on.includes(known.id);
  if (!added || !allowed.value) {
    const next = siteAt(sites, url.hostname);
    if (!next) return null;
    return (
      <section class="box">
        <h2>{next.title}</h2>
        <p class="muted small">Minwise does not run on this site.</p>
        <Act class="btn main" keep={asking} failed="This site could not be added." done={() => { allowed.value = true; }} work={async job => {
          // Saved without waiting for the answer, because this popup may be gone by then. The site starts once access is given.
          const [given] = await job.asking(Promise.all([
            chrome.permissions.request({ origins: originsOf(next) }), change('sites', s => withSites(s, [next])),
          ]));
          if (!given) throw new Told('The browser did not give access to this site.');
        }}>{added ? 'Give access' : 'Add this site'}</Act>
      </section>
    );
  }
  const v = statusOf(known.id);
  const pass = data.value.live.passes[known.id] ?? 0;
  const ruled = rules.some(r => r.on && r.targets.includes(known.id));
  const opens = opening(known.id);
  return (
    <section class="box glow" style={sitePair(known.id)}>
      <div class="row"><Fav of={known} /><h2 class="grow">{known.title}</h2><span>{span((usage()[known.id] ?? 0) / 60)}</span></div>
      <p>
        {v.close !== 'none' ? `${reason(v, rules, known.title)}${opens ? ` Opens ${opens}.` : ''}`
          : v.why === 'pass' ? `Open for ${countdown(pass - now.value)} more.`
          : ruled ? 'Open right now.' : 'No rule closes this site yet.'}
      </p>
      {v.close !== 'none' && v.why !== 'session' && <Act class="btn main" once failed="This page did not answer. Reload it, then try again." work={() => tellPage(tabId, { type: 'gate' })} done={shut}>Open for a while</Act>}
      {v.why === 'pass' && <Act class="btn main" failed="It could not be closed." work={() => endPass(known.id)}>Close it now</Act>}
      {!ruled && <Act class={`btn${v.close === 'none' && v.why !== 'pass' ? ' main' : ''}`} once failed="Minwise could not open." work={show('app.html#rules/new')} done={shut}>Make a rule</Act>}
      <Act once failed="Minwise cannot reach this page. Reload it, then try again." work={() => chrome.scripting.executeScript({ target: { tabId }, files: ['picker.js'] })} done={shut}><Icon name="pick" />Pick a part to close</Act>
    </section>
  );
}

function Popup() {
  const { live, prefs } = data.value;
  const used = usage();
  const total = minutesOf(used);
  // The site of this tab already has its own tile.
  const current = url && siteForHost(data.value.sites, url.hostname)?.id;
  const top = sitesOn().filter(s => s.id !== current && (used[s.id] ?? 0) >= 60).sort((a, b) => used[b.id]! - used[a.id]!).slice(0, 4);
  return (
    <div class="pop">
      <div class="hero peak">
        <MinuteArc used={total} total={prefs.goalMin} />
        <p class="minutes">{Math.round(total)}</p>
        <p class="of">of {prefs.goalMin} minutes</p>
      </div>
      {url && tab?.id !== undefined && <Here url={url} tabId={tab.id} />}
      {top.length > 0 && (
        <ul class="register">
          {top.map(s => <li key={s.id}><Fav of={s} size="sm" /><span class="grow">{s.title}</span><span>{span(used[s.id]! / 60)}</span></li>)}
        </ul>
      )}
      <footer>
        <Act class="btn plain" once failed="Minwise could not open." work={show('app.html#today')} done={shut}><Mark size={icon.md} />Open Minwise</Act>
        <Act class="btn plain" once failed="Minwise could not open." work={show(live.session ? 'session.html' : 'app.html#focus')} done={shut}><Icon name="focus" />{live.session ? 'Show session' : 'Focus'}</Act>
      </footer>
    </div>
  );
}

await mount(() => <Popup />);
