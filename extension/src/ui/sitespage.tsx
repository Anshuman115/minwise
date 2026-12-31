import type { ComponentChildren } from 'preact';
import { useEffect, useState } from 'preact/hooks';
import { logged, Told, type Job } from '../action';
import {
  allSites, isPicked, originsOf, regionName, regionOn, regionsOf, siteAt, withoutPicked, withoutSite, withPicked, withRegion, withSites, type Site,
} from '../sites';
import { change } from '../store';
import { span } from '../words';
import { say, useAction } from './action';
import { Act, ActionButton, data, Fav, Head, Icon, site, sitePair, sitesOn, Switch, usage } from './kit';

export async function enable(job: Job, sites: Site[]): Promise<void> {
  const given = await job.asking(chrome.permissions.request({ origins: sites.flatMap(originsOf) }));
  if (!given) throw new Told(`The browser did not give access${sites.length === 1 ? ` to ${sites[0]!.title}` : ''}.`);
  await change('sites', s => withSites(s, sites));
}

const Enable = ({ of, children }: { of: Site; children: ComponentChildren }) => (
  <Act failed={`${of.title} could not be added.`} work={job => enable(job, [of])} done={() => say(`${of.title} added.`)}>{children}</Act>
);

function useAllowed(): Set<string> | null {
  const [origins, set] = useState<Set<string> | null>(null);
  useEffect(() => {
    const read = () => {
      chrome.permissions.getAll().then(p => set(new Set(p.origins))).catch(logged('read the access'));
    };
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
  const removed = () => {
    const used = data.value.rules.some(r => r.targets.includes(of.id));
    location.hash = 'sites';
    say(`${of.title} removed.${used ? ' Rules that name it stay as they are.' : ''}`, job => enable(job, [of]));
  };
  return (
    <div class="page">
      <Head title={of.title}><Act class="btn plain danger" once failed={`${of.title} could not be removed.`} done={removed} work={async () => {
        await change('sites', s => withoutSite(s, of));
        await chrome.permissions.remove({ origins: originsOf(of) });
      }}><Icon name="bin" />Remove site</Act></Head>
      <div class="tiles forms">
        <section class="box wide">
          <h2>What counts as a feed</h2>
          <p class="muted">These parts close when a rule closes the feeds.</p>
          {regionsOf(sites, of).length > 0 && (
            <ul class="register">
              {regionsOf(sites, of).map(r => (
                <li key={r.id}>
                  <span class="grow">{regionName(r)}</span>
                  {isPicked(sites, of, r) && <Act class="btn plain icon" aria-label={`Delete ${r.title}`} busy={null} failed={`${r.title} could not be deleted.`}
                    work={() => change('sites', s => withoutPicked(s, of, r))}
                    done={() => say(`${r.title} deleted.`, () => change('sites', s => withPicked(s, of, r)))}><Icon name="bin" /></Act>}
                  <Switch label={regionName(r)} on={regionOn(sites, of, r)} set={on => change('sites', s => withRegion(s, of, r, on))} />
                </li>
              ))}
            </ul>
          )}
          <p class="muted">To add a part, open {of.title}, click Minwise in the toolbar and choose “Pick a part to close”.</p>
        </section>
      </div>
      <a class="btn start" href="#sites"><Icon name="back" />All sites</a>
    </div>
  );
}

export function Sites({ arg }: { arg?: string }) {
  const { sites } = data.value;
  const allowed = useAllowed();
  const [address, setAddress] = useState('');
  const add = useAction<[string], Site>(async (job, address) => {
    const next = siteAt(sites, address);
    if (!next) throw new Told('Type an address like example.com.');
    await enable(job, [next]);
    return next;
  }, {
    inline: true, failed: 'The site could not be added.',
    done: added => {
      setAddress('');
      say(`${added.title} added.`);
    },
  });
  const error = add.phase.is === 'error' && add.phase.why;
  const open = arg ? site(decodeURIComponent(arg)) : undefined;
  if (open) return <Detail of={open} />;
  const rest = allSites(sites).filter(s => !sites.on.includes(s.id));
  const used = usage();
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
            {allowed && !originsOf(s).every(o => allowed.has(o)) && <Enable of={s}>Give access</Enable>}
          </li>
        ))}
      </ul>
      <form class="box" onSubmit={e => { e.preventDefault(); add.run(address); }}>
        <h2>Add a site</h2>
        {!sitesOn().length && <p class="muted">Minwise runs only on the sites you add here.</p>}
        <div class="row"><input class="grow" type="text" inputMode="url" value={address} placeholder="example.com" aria-label="Site address" aria-invalid={error ? true : undefined} onInput={e => { setAddress(e.currentTarget.value); if (error) add.reset(); }} /><ActionButton of={add}>Add</ActionButton></div>
        {error && <p class="stop" role="alert">{error}</p>}
        {rest.length > 0 && <div class="chips">{rest.map(s => <Enable key={s.id} of={s}><Fav of={s} size="sm" />{s.title}</Enable>)}</div>}
      </form>
    </div>
  );
}
