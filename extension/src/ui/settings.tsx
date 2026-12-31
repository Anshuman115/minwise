import { useState } from 'preact/hooks';
import limits from '../../../shared/limits.json';
import { fromBackup, toBackup } from '../backup';
import { holdTimes, type KeeperConfig } from '../keeper';
import { originsOf, sitesOn } from '../sites';
import { change, save, type Data } from '../store';
import { holdSays } from '../words';
import { data, Head, Range, say, Switch } from './kit';

const seconds = (n: number) => `${n} s`;

function HoldToOpenSettings() {
  const { first, more } = holdTimes(data.value.keeper);
  const set = (patch: Partial<KeeperConfig>) => void change('keeper', k => ({ ...k, ...patch }));
  return (
    <section class="box">
      <h2>Hold to open</h2>
      <p class="muted">Used when no AI decides.</p>
      <p>First minute</p>
      <Range label="Seconds for the first minute" value={first} min={limits.holdFirstFrom} max={limits.holdFirstTo} step={limits.holdStep} show={seconds}
        onInput={holdFirstSeconds => set({ holdFirstSeconds })} />
      <p>Each further minute</p>
      <Range label="Seconds for each further minute" value={more} min={limits.holdMoreFrom} max={limits.holdMoreTo} step={limits.holdStep} show={seconds}
        onInput={holdMoreSeconds => set({ holdMoreSeconds })} />
      <p class="muted small">{holdSays(first, more)}</p>
    </section>
  );
}

export function SettingsPage() {
  const { prefs } = data.value;
  const [goal, setGoal] = useState(prefs.goalMin);
  const [error, setError] = useState('');
  const [missing, setMissing] = useState(false);
  const origins = (sites: Data['sites']) => ({ origins: sitesOn(sites).flatMap(originsOf) });
  const setPrefs = (patch: Partial<typeof prefs>) => void change('prefs', p => ({ ...p, ...patch }));

  const download = () => {
    const at = new Date();
    const url = URL.createObjectURL(new Blob([JSON.stringify(toBackup(data.value, at), null, 2)], { type: 'application/json' }));
    const a = Object.assign(document.createElement('a'), { href: url, download: `minwise-${at.toISOString().slice(0, 10)}.json` });
    a.click();
    setTimeout(() => URL.revokeObjectURL(url), 10_000);
  };
  const restore = async (input: HTMLInputElement) => {
    const file = input.files?.[0];
    input.value = '';
    if (!file) return;
    try {
      const { rules, sites, presets, keeper } = data.value;
      const next = fromBackup(await file.text(), { prefs, keeper });
      await save(next);
      setGoal(next.prefs.goalMin);
      setError('');
      setMissing(!(await chrome.permissions.contains(origins(next.sites ?? sites))));
      say('Backup imported.', () => {
        setGoal(prefs.goalMin);
        setMissing(false);
        void save({ rules, sites, presets, keeper, prefs });
      });
    } catch (e) {
      setError(e instanceof Error ? e.message : String(e));
    }
  };
  return (
    <div class="page">
      <Head title="Settings" />
      <div class="tiles forms">
        <section class="box">
          <h2>Daily goal</h2>
          <p class="muted">For all your sites together. Rules do the closing.</p>
          <Range label="Daily goal" value={goal} max={limits.goalTo} min={limits.goalFrom} onInput={min => { setGoal(min); setPrefs({ goalMin: min }); }} />
        </section>
        <HoldToOpenSettings />
        <section class="box">
          <div class="row"><h2 class="grow">Lines on closed feeds</h2>
            <Switch label="Lines on closed feeds" on={prefs.showLines} set={showLines => setPrefs({ showLines })} /></div>
          <p class="muted">One shows where the feed was. One per row.</p>
          {prefs.showLines && <textarea rows={6} aria-label="Lines" value={prefs.lines.join('\n')} onChange={e => setPrefs({ lines: e.currentTarget.value.split('\n').map(l => l.trim()).filter(Boolean).slice(0, 50) })} />}
        </section>
        <section class="box wide">
          <h2>Backup</h2>
          <p class="muted">Rules, sites, presets and Gatekeeper settings in one file. Your AI key and your history stay out of it. Minwise on Android takes the goal and Gatekeeper from the same file.</p>
          <div class="row wrap">
            <button class="btn" onClick={download}>Save backup</button>
            <label class="btn upload">Import backup<input type="file" accept="application/json,.json" onChange={e => void restore(e.currentTarget)} /></label>
          </div>
          {error && <p class="stop" role="alert">{error}</p>}
          {missing && <div class="notice row wrap"><span class="grow">The browser has not given access to every site in this backup.</span>
            <button class="btn main" onClick={async () => setMissing(!(await chrome.permissions.request(origins(data.value.sites))))}>Give access</button></div>}
        </section>
      </div>
    </div>
  );
}
