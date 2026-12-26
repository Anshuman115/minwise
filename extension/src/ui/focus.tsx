import { useState } from 'preact/hooks';
import { MIN, sessionMs } from '../engine';
import { change, newId, type Preset } from '../store';
import { span, timeText } from '../words';
import { Choice, data, Head, Icon, now, say, SitePick, sitesOn } from './kit';
import { Case, Pull } from './tape';

type Plan = Pick<Preset, 'focusMin' | 'breakMin' | 'rounds'>;
const standard: [string, Plan][] = [
  ['25 and 5, four rounds', { focusMin: 25, breakMin: 5, rounds: 4 }],
  ['50 and 10, two rounds', { focusMin: 50, breakMin: 10, rounds: 2 }],
  ['One stretch of 45', { focusMin: 45, breakMin: 5, rounds: 1 }],
];

export function FocusPage() {
  const { presets, live } = data.value;
  const [plan, setPlan] = useState<Plan>(standard[0]![1]);
  const [targets, setTargets] = useState(() => sitesOn().map(s => s.id));
  const [name, setName] = useState<string | null>(null);
  const end = new Date(now.value + sessionMs(plan));
  if (live.session) {
    return <><Head title="Focus" /><section class="running graphite"><Case of="hero" /><p>A session is running.</p><a class="btn main" href="session.html">Show session</a></section></>;
  }
  const start = async () => {
    await change('live', l => ({ ...l, session: { ...plan, targets, startedAt: Date.now() } }));
    location.href = 'session.html';
  };
  const keep = async (e: Event) => {
    e.preventDefault();
    if (!name?.trim()) return;
    await change('presets', p => [...p, { ...plan, targets, id: newId(), name: name.trim() }]);
    setName(null);
    say('Preset saved.');
  };
  return (
    <>
      <Head title="Focus" />
      <div class="presets row wrap">
        {standard.map(([title, p]) => <button key={title} class="btn" aria-pressed={p.focusMin === plan.focusMin && p.rounds === plan.rounds} onClick={() => setPlan(p)}>{title}</button>)}
        {presets.map(p => (
          <span class="row" key={p.id} style={{ gap: 0 }}>
            <button class="btn" onClick={() => { setPlan({ focusMin: p.focusMin, breakMin: p.breakMin, rounds: p.rounds }); setTargets(p.targets); }}>{p.name}</button>
            <button class="btn plain icon" aria-label={`Delete ${p.name}`} onClick={async () => {
              await change('presets', all => all.filter(x => x.id !== p.id));
              say(`${p.name} deleted.`, () => void change('presets', all => [...all, p]));
            }}><Icon name="close" size={16} /></button>
          </span>
        ))}
      </div>
      <section class="pull-bench graphite"><Pull label="Focus length" value={plan.focusMin} max={120} min={5} onInput={focusMin => setPlan({ ...plan, focusMin })} /></section>
      <div class="cols">
        <section class="stack"><h2>Rounds</h2>
          <Choice label="Rounds" value={String(plan.rounds)} set={r => setPlan({ ...plan, rounds: Number(r) })} of={['1', '2', '3', '4', '6'].map(n => [n, n])} /></section>
        {plan.rounds > 1 && <section class="stack"><h2>Break between</h2>
          <Choice label="Break" value={String(plan.breakMin)} set={b => setPlan({ ...plan, breakMin: Number(b) })} of={['3', '5', '10', '15'].map(n => [n, `${n} min`])} /></section>}
      </div>
      <section class="stack"><h2>Closed while you focus</h2>
        {sitesOn().length ? <SitePick from={sitesOn()} value={targets} set={setTargets} /> : <p class="muted">No sites yet. <a href="#sites">Add one first.</a></p>}</section>
      <div class="bar row wrap">
        <button class="btn main" disabled={!targets.length} onClick={start}>Start {span(plan.focusMin)}</button>
        <span class="muted grow">{span(sessionMs(plan) / MIN)} in all, done at {timeText(end.getHours() * 60 + end.getMinutes())}.</span>
        {name === null ? <button class="btn plain" onClick={() => setName('')}>Save as preset</button>
          : <form class="row" onSubmit={keep}><input type="text" autoFocus maxLength={24} aria-label="Preset name" placeholder="Preset name" value={name} onInput={e => setName(e.currentTarget.value)} /><button class="btn" disabled={!name.trim()}>Save</button></form>}
      </div>
    </>
  );
}
