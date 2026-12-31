import { useState } from 'preact/hooks';
import limits from '../../../shared/limits.json';
import { Told } from '../action';
import { fromBackup, toBackup } from '../backup';
import { holdTimes, type KeeperConfig } from '../keeper';
import { originsOf, sitesOn } from '../sites';
import { change, save, type Data } from '../store';
import { holdSays } from '../words';
import { say, useAction, useSaved } from './action';
import { Act, data, Head, Range, Switch } from './kit';

const seconds = (n: number) => `${n} s`;

function HoldToOpenSettings() {
  const stored = holdTimes(data.value.keeper);
  const set = (patch: Partial<KeeperConfig>) => change('keeper', k => ({ ...k, ...patch }));
  const [first, setFirst] = useSaved(stored.first, holdFirstSeconds => set({ holdFirstSeconds }));
  const [more, setMore] = useSaved(stored.more, holdMoreSeconds => set({ holdMoreSeconds }));
  return (
    <section class="box">
      <h2>Hold to open</h2>
      <p class="muted">Used when no AI decides.</p>
      <p>First minute</p>
      <Range label="Seconds for the first minute" value={first} min={limits.holdFirstFrom} max={limits.holdFirstTo} step={limits.holdStep} show={seconds}
        onInput={setFirst} />
      <p>Each further minute</p>
      <Range label="Seconds for each further minute" value={more} min={limits.holdMoreFrom} max={limits.holdMoreTo} step={limits.holdStep} show={seconds}
        onInput={setMore} />
      <p class="muted small">{holdSays(first, more)}</p>
    </section>
  );
}

export function SettingsPage() {
  const { prefs } = data.value;
  const [missing, setMissing] = useState(false);
  const origins = (sites: Data['sites']) => ({ origins: sitesOn(sites).flatMap(originsOf) });
  const setPrefs = (patch: Partial<typeof prefs>) => change('prefs', p => ({ ...p, ...patch }));
  const [goal, setGoal] = useSaved(prefs.goalMin, goalMin => setPrefs({ goalMin }));
  const [lines, setLines] = useSaved(prefs.lines, lines => setPrefs({ lines }), true);

  const download = () => {
    const at = new Date();
    const url = URL.createObjectURL(new Blob([JSON.stringify(toBackup(data.value, at), null, 2)], { type: 'application/json' }));
    const a = Object.assign(document.createElement('a'), { href: url, download: `minwise-${at.toISOString().slice(0, 10)}.json` });
    a.click();
    setTimeout(() => URL.revokeObjectURL(url), 10_000);
  };
  const restore = useAction<[File], Partial<Data>>(async (_, file) => {
    const { rules, sites, presets, keeper } = data.value;
    const next = fromBackup(await file.text(), { prefs, keeper });
    await save(next);
    setMissing(!(await chrome.permissions.contains(origins(next.sites ?? sites))));
    return { rules, sites, presets, keeper, prefs };
  }, {
    inline: true, failed: 'The backup could not be imported.',
    done: before => say('Backup imported.', async () => {
      await save(before);
      setMissing(false);
    }),
  });
  const choose = (input: HTMLInputElement) => {
    const file = input.files?.[0];
    // Or choosing the same file again would do nothing.
    input.value = '';
    if (file) restore.run(file);
  };
  return (
    <div class="page">
      <Head title="Settings" />
      <div class="tiles forms">
        <section class="box">
          <h2>Daily goal</h2>
          <p class="muted">For all your sites together. Rules do the closing.</p>
          <Range label="Daily goal" value={goal} max={limits.goalTo} min={limits.goalFrom} onInput={setGoal} />
        </section>
        <HoldToOpenSettings />
        <section class="box">
          <div class="row"><h2 class="grow">Lines on closed feeds</h2>
            <Switch label="Lines on closed feeds" on={prefs.showLines} set={showLines => setPrefs({ showLines })} /></div>
          <p class="muted">One shows where the feed was. One per row.</p>
          {prefs.showLines && <textarea rows={6} aria-label="Lines" value={lines.join('\n')} onChange={e => setLines(e.currentTarget.value.split('\n').map(l => l.trim()).filter(Boolean).slice(0, 50))} />}
        </section>
        <section class="box wide">
          <h2>Backup</h2>
          <p class="muted">Rules, sites, presets and Gatekeeper settings in one file. Your AI key and your history stay out of it. Minwise on Android takes the goal and Gatekeeper from the same file.</p>
          <div class="row wrap">
            <Act failed="The backup could not be made." work={download} done={() => say('Backup sent to your downloads.')}>Save backup</Act>
            <label class="btn upload" aria-busy={restore.locked}>Import backup<input type="file" accept="application/json,.json" disabled={restore.locked} onChange={e => choose(e.currentTarget)} /></label>
          </div>
          {restore.phase.is === 'error' && <p class="stop" role="alert">{restore.phase.why}</p>}
          {missing && <div class="notice row wrap"><span class="grow">The browser has not given access to every site in this backup.</span>
            <Act class="btn main" failed="Access could not be asked for." done={() => { setMissing(false); say('Access given.'); }} work={async job => {
              if (!(await job.asking(chrome.permissions.request(origins(data.value.sites))))) throw new Told('The browser did not give access.');
            }}>Give access</Act></div>}
        </section>
      </div>
    </div>
  );
}
