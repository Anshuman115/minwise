import { useState } from 'preact/hooks';
import { fromBackup, toBackup } from '../backup';
import { originsOf } from '../sites';
import { change, save } from '../store';
import { Range } from './horizon';
import { data, Head, say, sitesOn, Switch } from './kit';

export function SettingsPage() {
  const { prefs } = data.value;
  const [goal, setGoal] = useState(prefs.goalMin);
  const [error, setError] = useState('');
  const [missing, setMissing] = useState(false);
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
      setMissing(!(await chrome.permissions.contains({ origins: sitesOn().flatMap(originsOf) })));
      say('Backup imported.', () => void save({ rules, sites, presets, keeper, prefs }));
    } catch (e) {
      setError(e instanceof Error ? e.message : String(e));
    }
  };
  return (
    <>
      <Head slim title="Settings" />
      <div class="land slim">
      <section class="stack">
        <div class="tight"><h2>Daily goal</h2><p class="muted">For all your sites together. Today counts down from it. Rules do the closing.</p></div>
        <Range label="Daily goal" value={goal} max={240} min={5} onInput={min => { setGoal(min); setPrefs({ goalMin: min }); }} />
      </section>
      <section class="stack">
        <div class="row"><div class="grow tight"><h2>Lines on closed feeds</h2><p class="muted">One of these shows where the feed was. One per row.</p></div>
          <Switch label="Lines on closed feeds" on={prefs.showLines} set={showLines => setPrefs({ showLines })} /></div>
        {prefs.showLines && <textarea rows={5} aria-label="Lines" value={prefs.lines.join('\n')} onChange={e => setPrefs({ lines: e.currentTarget.value.split('\n').map(l => l.trim()).filter(Boolean).slice(0, 50) })} />}
      </section>
      <section class="stack">
        <div class="tight"><h2>Backup</h2><p class="muted">Rules, sites, presets and Gatekeeper settings in one file. Your AI key and your history stay out of it. Minwise on Android reads the same file and takes the goal and Gatekeeper from it.</p></div>
        <div class="row wrap">
          <button class="btn" onClick={download}>Save backup</button>
          <label class="btn" style={{ position: 'relative' }}>Import backup<input type="file" accept="application/json,.json" style={{ position: 'absolute', inset: 0, opacity: 0, cursor: 'pointer' }} onChange={e => void restore(e.currentTarget)} /></label>
        </div>
        {error && <p class="stop" role="alert">{error}</p>}
        {missing && <div class="notice row wrap"><span class="grow">The browser has not given access to every site in this backup.</span>
          <button class="btn main" onClick={async () => setMissing(!(await chrome.permissions.request({ origins: sitesOn().flatMap(originsOf) })))}>Give access</button></div>}
      </section>
      </div>
    </>
  );
}
