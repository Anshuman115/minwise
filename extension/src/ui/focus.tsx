import { useState } from 'preact/hooks';
import limits from '../../../shared/limits.json';
import { startSession } from '../actions';
import { clockAt, sessionMs, type Plan } from '../engine';
import { change, newId } from '../store';
import { span, timeText } from '../words';
import { Dial } from './instruments';
import { Choice, data, Head, Icon, now, say, SitePick, sitesOn } from './kit';
import { Running } from './running';

const standard: [string, Plan][] = [
  ['25 and 5, four rounds', { focusMin: 25, breakMin: 5, rounds: 4 }],
  ['50 and 10, two rounds', { focusMin: 50, breakMin: 10, rounds: 2 }],
  ['One stretch of 45', { focusMin: 45, breakMin: 5, rounds: 1 }],
];

export function FocusPage() {
  const { presets, live } = data.value;
  const [plan, setPlan] = useState<Plan>(standard[0]![1]);
  const [picked, setPicked] = useState(() => sitesOn().map(s => s.id));
  // A preset can name a site that has been removed since.
  const targets = picked.filter(id => sitesOn().some(s => s.id === id));
  const [name, setName] = useState<string | null>(null);
  if (live.session) {
    return (
      <div class="hero water">
        <Head title="Focus" />
        <Running session={live.session} />
      </div>
    );
  }
  const start = () => void startSession(plan, targets);
  const keep = async (e: Event) => {
    e.preventDefault();
    if (!name?.trim()) return;
    await change('presets', p => [...p, { ...plan, targets, id: newId(), name: name.trim() }]);
    setName(null);
    say('Preset saved.');
  };
  return (
    <>
      <div class="hero water">
        <Head title="Focus" />
        <Dial value={plan.focusMin} min={limits.focusFrom} max={limits.focusTo} scale={limits.focusTo} step={limits.focusStep} unit="minutes" label="Focus length" valueText={span(plan.focusMin)}
          onInput={focusMin => setPlan({ ...plan, focusMin })} />
        <p>Done at {timeText(clockAt(now.value + sessionMs(plan)).minute)}</p>
        <button class="btn main begin" disabled={!targets.length} onClick={start}>Start {span(plan.focusMin)}</button>
      </div>
      <div class="page">
        <div class="tiles forms">
          <section class="box"><h2>Rounds</h2>
            <Choice label="Rounds" value={String(plan.rounds)} set={r => setPlan({ ...plan, rounds: Number(r) })} of={['1', '2', '3', '4', '6'].map(n => [n, n])} /></section>
          <section class="box"><h2>Break</h2>
            {plan.rounds > 1
              ? <Choice label="Break" value={String(plan.breakMin)} set={b => setPlan({ ...plan, breakMin: Number(b) })} of={['3', '5', '10', '15'].map(n => [n, `${n} min`])} />
              : <p class="muted">One round has no break.</p>}</section>
          <section class="box"><h2>Closed while you focus</h2>
            {sitesOn().length ? <SitePick from={sitesOn()} value={targets} set={setPicked} /> : <p class="muted">No sites yet. <a href="#sites">Add one first.</a></p>}</section>
          <section class="box"><h2>Presets</h2>
            <div class="chips">
              {standard.map(([title, p]) => <button key={title} class="btn" aria-pressed={p.focusMin === plan.focusMin && p.rounds === plan.rounds} onClick={() => setPlan(p)}>{title}</button>)}
              {presets.map(p => (
                <span class="preset" key={p.id}>
                  <button class="btn" onClick={() => { setPlan({ focusMin: p.focusMin, breakMin: p.breakMin, rounds: p.rounds }); setPicked(p.targets); }}>{p.name}</button>
                  <button class="btn plain icon" aria-label={`Delete ${p.name}`} onClick={async () => {
                    await change('presets', all => all.filter(x => x.id !== p.id));
                    say(`${p.name} deleted.`, () => void change('presets', all => [...all, p]));
                  }}><Icon name="close" size={16} /></button>
                </span>
              ))}
            </div>
            {name === null ? <button class="btn plain start" onClick={() => setName('')}>Save as preset</button>
              : <form class="row" onSubmit={keep}><input type="text" autoFocus maxLength={24} aria-label="Preset name" placeholder="Preset name" value={name} onInput={e => setName(e.currentTarget.value)} /><button class="btn" disabled={!name.trim()}>Save</button></form>}
          </section>
        </div>
      </div>
    </>
  );
}
