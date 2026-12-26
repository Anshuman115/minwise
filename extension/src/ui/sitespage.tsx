import { useEffect, useState } from 'preact/hooks';
import { allSites, hostsFor, originsOf, regionOn, regionsOf, type Site } from '../sites';
import { change } from '../store';
import { data, Fav, Head, Icon, say, site, sitesOn, Switch, usage } from './kit';
import { Tape } from './tape';

/** Asks the browser for access, then turns the sites on. False when the user said no. */
export async function enable(sites: Site[]): Promise<boolean> {
  if (!(await chrome.permissions.request({ origins: sites.flatMap(originsOf) }))) return false;
  await change('sites', s => ({
    ...s,
    on: [...new Set([...s.on, ...sites.map(x => x.id)])],
    custom: [...s.custom, ...sites.filter(x => x.custom && !s.custom.some(c => c.id === x.id))],
  }));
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
  const picked = new Set((sites.picked[of.id] ?? []).map(r => r.id));
  const remove = async () => {
    const { rules } = data.value;
    location.hash = 'sites';
    await change('sites', s => ({ ...s, on: s.on.filter(id => id !== of.id), custom: s.custom.filter(c => c.id !== of.id) }));
    await chrome.permissions.remove({ origins: originsOf(of) });
    const used = rules.some(r => r.targets.includes(of.id));
    say(`${of.title} removed.${used ? ' Rules that name it stay as they are.' : ''}`, () => void enable([of]));
  };
  return (
    <>
      <Head title={of.title}><button class="btn plain danger" onClick={remove}><Icon name="bin" size={18} />Remove site</button></Head>
      <section class="switch-bank stack">
        <div class="tight"><h2>What counts as a feed</h2><p class="muted">These parts close when a rule closes the feeds.</p></div>
        {regionsOf(sites, of).length > 0 && (
          <ul class="register">
            {regionsOf(sites, of).map(r => (
              <li key={r.id}>
                <span class="grow">{r.title}</span>
                {picked.has(r.id) && <button class="btn plain icon" aria-label={`Delete ${r.title}`} onClick={async () => {
                  await change('sites', s => ({ ...s, picked: { ...s.picked, [of.id]: s.picked[of.id]!.filter(p => p.id !== r.id) } }));
                  say(`${r.title} deleted.`, () => void change('sites', s => ({ ...s, picked: { ...s.picked, [of.id]: [...(s.picked[of.id] ?? []), r] } })));
                }}><Icon name="bin" /></button>}
                <Switch label={r.title} on={regionOn(sites, of, r)} set={on => void change('sites', s => ({ ...s, regions: { ...s.regions, [`${of.id}/${r.id}`]: on } }))} />
              </li>
            ))}
          </ul>
        )}
        <p class="muted">To add a part, open {of.title}, click the Minwise button in the toolbar and choose “Pick a part to close”.</p>
      </section>
      <div><a class="btn" href="#sites"><Icon name="back" size={18} />All sites</a></div>
    </>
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
  const max = Math.max(data.value.prefs.goalMin, ...Object.values(used).map(seconds => seconds / 60));
  const turnOn = async (s: Site) => {
    if (await enable([s])) say(`${s.title} added.`);
    else setError(`The browser did not give access to ${s.title}.`);
  };
  const add = (e: Event) => {
    e.preventDefault();
    const hosts = hostsFor(address);
    if (!hosts) return setError('Type an address like example.com.');
    setAddress('');
    const known = allSites(sites).find(s => s.hosts.some(h => hosts.includes(h)));
    void turnOn(known ?? { id: hosts[0]!, title: hosts[0]!, hosts, regions: [], custom: true });
  };
  return (
    <>
      <Head title="Sites" />
      {sitesOn().length > 0 ? (
        <ul class="register site-register">
          {sitesOn().map(s => (
            <li key={s.id}>
              <Fav of={s} />
              <a class="site-link tight" href={`#sites/${encodeURIComponent(s.id)}`}>
                <h3>{s.title}</h3><p class="muted small">{regionsOf(sites, s).filter(r => regionOn(sites, s, r)).map(r => r.title).join(', ') || 'No feed picked. Time is still counted.'}</p>
              </a>
              <Tape value={(used[s.id] ?? 0) / 60} max={max} height={20} />
              {allowed && !originsOf(s).every(o => allowed.has(o)) && <button class="btn" onClick={() => turnOn(s)}>Give access</button>}
            </li>
          ))}
        </ul>
      ) : <p class="muted">Minwise runs only on the sites you add here.</p>}
      <form class="stack add-site" onSubmit={add}>
        <h2>Add a site</h2>
        <div class="row"><input class="grow" type="text" inputMode="url" value={address} placeholder="example.com" aria-label="Site address" aria-invalid={error ? true : undefined} onInput={e => { setAddress(e.currentTarget.value); setError(''); }} /><button class="btn">Add</button></div>
        {error && <p class="stop" role="alert">{error}</p>}
        {rest.length > 0 && <div class="row wrap" style={{ gap: '8px' }}>{rest.map(s => <button type="button" key={s.id} class="btn" onClick={() => turnOn(s)}><Fav of={s} />{s.title}</button>)}</div>}
      </form>
    </>
  );
}
