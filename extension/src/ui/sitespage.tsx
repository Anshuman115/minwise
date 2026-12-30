import { useEffect, useState } from 'preact/hooks';
import {
  allSites, isPicked, originsOf, regionName, regionOn, regionsOf, siteAt, withoutPicked, withoutSite, withPicked, withRegion, withSites, type Site,
} from '../sites';
import { change } from '../store';
import { span } from '../words';
import { data, Fav, Head, Icon, say, site, sitePair, sitesOn, Switch, usage } from './kit';

export async function enable(sites: Site[]): Promise<boolean> {
  if (!(await chrome.permissions.request({ origins: sites.flatMap(originsOf) }))) return false;
  await change('sites', s => withSites(s, sites));
  return true;
}

function useAllowed(): Set<string> | null {
  const [origins, set] = useState<Set<string> | null>(null);
  useEffect(() => {
    const read = () => void chrome.permissions.getAll().then(p => set(new Set(p.origins)));
    read();
    chrome.permissions.onAdded.addListener(read);
    chrome.permissions.onRemoved.addListener(read);
    return () => {
      chrome.permissions.onAdded.removeListener(read);
      chrome.permissions.onRemoved.removeListener(read);
    };
  }, []);
  return origins;
}

function Detail({ of }: { of: Site }) {
  const { sites } = data.value;
  const remove = async () => {
    const { rules } = data.value;
    location.hash = 'sites';
    await change('sites', s => withoutSite(s, of));
    await chrome.permissions.remove({ origins: originsOf(of) });
    const used = rules.some(r => r.targets.includes(of.id));
    say(`${of.title} removed.${used ? ' Rules that name it stay as they are.' : ''}`, () => void enable([of]));
  };
  return (
    <div class="page">
      <Head title={of.title}><button class="btn plain danger" onClick={remove}><Icon name="bin" size={18} />Remove site</button></Head>
      <div class="tiles forms">
        <section class="box wide">
          <h2>What counts as a feed</h2>
          <p class="muted">These parts close when a rule closes the feeds.</p>
          {regionsOf(sites, of).length > 0 && (
            <ul class="register">
              {regionsOf(sites, of).map(r => (
                <li key={r.id}>
                  <span class="grow">{regionName(r)}</span>
                  {isPicked(sites, of, r) && <button class="btn plain icon" aria-label={`Delete ${r.title}`} onClick={async () => {
                    await change('sites', s => withoutPicked(s, of, r));
                    say(`${r.title} deleted.`, () => void change('sites', s => withPicked(s, of, r)));
                  }}><Icon name="bin" /></button>}
                  <Switch label={regionName(r)} on={regionOn(sites, of, r)} set={on => void change('sites', s => withRegion(s, of, r, on))} />
                </li>
              ))}
            </ul>
          )}
          <p class="muted">To add a part, open {of.title}, click Minwise in the toolbar and choose “Pick a part to close”.</p>
        </section>
      </div>
      <a class="btn start" href="#sites"><Icon name="back" size={18} />All sites</a>
    </div>
  );
}

export function Sites({ arg }: { arg?: string }) {
  const { sites } = data.value;
  const allowed = useAllowed();
  const [address, setAddress] = useState('');
  const [error, setError] = useState('');
  const open = arg ? site(decodeURIComponent(arg)) : undefined;
  if (open) return <Detail of={open} />;
  const rest = allSites(sites).filter(s => !sites.on.includes(s.id));
  const used = usage();
  const turnOn = async (s: Site) => {
    if (await enable([s])) say(`${s.title} added.`);
    else setError(`The browser did not give access to ${s.title}.`);
  };
  const add = (e: Event) => {
    e.preventDefault();
    const next = siteAt(sites, address);
    if (!next) return setError('Type an address like example.com.');
    setAddress('');
    void turnOn(next);
  };
  return (
    <div class="page">
      <Head title="Sites" />
      <ul class="tiles sitelist">
        {sitesOn().map(s => (
          <li class="tile" key={s.id} style={sitePair(s.id)}>
            <a href={`#sites/${encodeURIComponent(s.id)}`}>
              <span class="head"><Fav of={s} /><h2 class="grow">{s.title}</h2></span>
              <small class="parts">{regionsOf(sites, s).filter(r => regionOn(sites, s, r)).map(regionName).join(', ') || 'No feed picked. Time is still counted.'}</small>
              <span class="word">{span((used[s.id] ?? 0) / 60)}</span>
              <small>today</small>
            </a>
            {allowed && !originsOf(s).every(o => allowed.has(o)) && <button class="btn" onClick={() => turnOn(s)}>Give access</button>}
          </li>
        ))}
      </ul>
      <form class="box" onSubmit={add}>
        <h2>Add a site</h2>
        {!sitesOn().length && <p class="muted">Minwise runs only on the sites you add here.</p>}
        <div class="row"><input class="grow" type="text" inputMode="url" value={address} placeholder="example.com" aria-label="Site address" aria-invalid={error ? true : undefined} onInput={e => { setAddress(e.currentTarget.value); setError(''); }} /><button class="btn">Add</button></div>
        {error && <p class="stop" role="alert">{error}</p>}
        {rest.length > 0 && <div class="chips">{rest.map(s => <button type="button" key={s.id} class="btn" onClick={() => turnOn(s)}><Fav of={s} size={20} />{s.title}</button>)}</div>}
      </form>
    </div>
  );
}
