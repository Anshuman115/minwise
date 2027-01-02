import { useState } from 'preact/hooks';
import limits from '../../../shared/limits.json';
import { startSession } from '../actions';
import { clockAt, sessionMs, type Plan } from '../engine';
import { withItem } from '../sites';
import { change, newId } from '../store';
import { span, timeText } from '../words';
import { say, useAction } from './action';
import { Dial } from './instruments';
import { Act, ActionButton, Choice, data, Head, Icon, now, SitePick, sitesOn } from './kit';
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
  /** The preset being named. Its id is set once, so that trying again saves the same one. */
  const [naming, setNaming] = useState<{ id: string; name: string } | null>(null);
  const keep = useAction<[string, string]>((_, id, name) => change('presets', all => withItem(all, { ...plan, targets, id, name })), {
    failed: 'The preset could not be saved.',
    done: () => {
      setNaming(null);
      say('Preset saved.');
    },
  });
  if (live.session) {
    return (
      <div class="hero water">
        <Head title="Focus" />
        <Running session={live.session} />
      </div>
    );
  }
  return (
    <>
      <div class="hero water">
        <Head title="Focus" />
        <Dial value={plan.focusMin} min={limits.focusFrom} max={limits.focusTo} scale={limits.focusTo} step={limits.focusStep} unit="minutes" label="Focus length" valueText={span(plan.focusMin)}
          onInput={focusMin => setPlan({ ...plan, focusMin })} />
        <p>Done at {timeText(clockAt(now.value + sessionMs(plan)).minute)}</p>
        <Act class="btn main begin" disabled={!targets.length} once failed="The session could not be started." work={() => startSession(plan, targets)}>Start {span(plan.focusMin)}</Act>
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
              {standard.map(([title, p]) => <button key={title} class="btn" aria-pressed={p.focusMin === plan.focusMin && p.breakMin === plan.breakMin && p.rounds === plan.rounds} onClick={() => setPlan(p)}>{title}</button>)}
              {presets.map(p => (
                <span class="preset" key={p.id}>
                  <button class="btn" onClick={() => { setPlan({ focusMin: p.focusMin, breakMin: p.breakMin, rounds: p.rounds }); setPicked(p.targets); }}>{p.name}</button>
                  <Act class="btn plain icon" aria-label={`Delete ${p.name}`} busy={null} failed={`${p.name} could not be deleted.`}
                    work={() => change('presets', all => all.filter(x => x.id !== p.id))}
                    done={() => say(`${p.name} deleted.`, () => change('presets', all => withItem(all, p)))}><Icon name="close" size="sm" /></Act>
                </span>
              ))}
            </div>
            {!naming ? <button class="btn plain start" onClick={() => setNaming({ id: newId(), name: '' })}>Save as preset</button>
              : <form class="row" onSubmit={e => { e.preventDefault(); if (naming.name.trim()) keep.run(naming.id, naming.name.trim()); }}>
                  <input type="text" autoFocus maxLength={24} aria-label="Preset name" placeholder="Preset name" value={naming.name} onInput={e => setNaming({ ...naming, name: e.currentTarget.value })} />
                  <ActionButton of={keep} disabled={!naming.name.trim()}>Save</ActionButton>
                </form>}
          </section>
        </div>
      </div>
    </>
  );
}
