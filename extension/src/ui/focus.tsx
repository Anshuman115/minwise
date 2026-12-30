import { useState } from 'preact/hooks';
import { startSession } from '../actions';
import { clockAt, MIN, phaseAt, sessionMs, type Plan } from '../engine';
import { change, newId } from '../store';
import { countdown, span, timeText } from '../words';
import { Air, Digits } from './horizon';
import { Choice, data, Icon, now, say, SitePick, sitesOn, wide } from './kit';
import { focusLight } from './sky';

const LONGEST = 120;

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
  const horizon = wide.value ? 340 : 316;
  if (live.session) {
    const { leftMs, phase } = phaseAt(live.session, now.value);
    const part = leftMs / MIN / (phase === 'break' ? live.session.breakMin : live.session.focusMin);
    return (
      <Air horizon={horizon} light={phase === 'break' ? { ...focusLight(part), tone: 'warm' } : focusLight(part)} reach={720} sun={8} below={120}>
        <h1>Focus is on</h1>
        <p class="reading long" role="timer"><Digits text={countdown(leftMs)} /><span>{phase === 'break' ? 'left in this break' : 'left in this round'}</span></p>
        <a class="btn main" href="session.html">Show session</a>
      </Air>
    );
  }
  const start = async () => {
    await startSession(plan, targets);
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
      <Air horizon={horizon} light={focusLight(plan.focusMin / LONGEST)} reach={720} sun={8} below={72}
        dial={{ value: plan.focusMin, min: 5, max: LONGEST, step: 5, label: 'Focus length', onInput: focusMin => setPlan({ ...plan, focusMin }) }}>
        <h1>Focus</h1>
        <p class="reading"><Digits text={plan.focusMin} /><span>min, until {timeText(clockAt(now.value + plan.focusMin * MIN).minute)}</span></p>
      </Air>
      <div class="land slim">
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
        <span class="muted grow">{span(sessionMs(plan) / MIN)} in all, done at {timeText(clockAt(now.value + sessionMs(plan)).minute)}.</span>
        {name === null ? <button class="btn plain" onClick={() => setName('')}>Save as preset</button>
          : <form class="row" onSubmit={keep}><input type="text" autoFocus maxLength={24} aria-label="Preset name" placeholder="Preset name" value={name} onInput={e => setName(e.currentTarget.value)} /><button class="btn" disabled={!name.trim()}>Save</button></form>}
      </div>
      </div>
    </>
  );
}
