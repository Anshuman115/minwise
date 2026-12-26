import { useState } from 'preact/hooks';
import type { Rule, Window } from '../engine';
import { regionsOf } from '../sites';
import { change, myHours, newId } from '../store';
import { describe, hhmm, list } from '../words';
import { HoursScale } from './hours-scale';
import { Choice, data, Fav, Head, Icon, say, shutRanges, site, SitePick, sitesOn, Switch } from './kit';
import { Pull, Schedule } from './tape';

const WEEK = [['Mo', 1], ['Tu', 2], ['We', 3], ['Th', 4], ['Fr', 5], ['Sa', 6], ['Su', 0]] as const;
const FULL = ['Sunday', 'Monday', 'Tuesday', 'Wednesday', 'Thursday', 'Friday', 'Saturday'];
const minuteOf = (text: string) => Number(text.slice(0, 2)) * 60 + Number(text.slice(3, 5));

function closedBand(rule: Rule, day: number): [number, number][] {
  if (!rule.on) return [];
  if (rule.when === 'always') return [[0, 1440]];
  const ranges = shutRanges(rule.windows, day);
  if (rule.when === 'during') return ranges;
  const closed: [number, number][] = [];
  let edge = 0;
  for (const [start, end] of ranges.sort(([a], [b]) => a - b)) {
    if (start > edge) closed.push([edge, start]);
    edge = Math.max(edge, end);
  }
  if (edge < 1440) closed.push([edge, 1440]);
  return closed;
}

function Hours({ value, when, set }: { value: Window[]; when: Rule['when']; set: (w: Window[]) => void }) {
  const edit = (i: number, patch: Partial<Window>) => set(value.map((w, j) => (j === i ? { ...w, ...patch } : w)));
  return (
    <div class="stack">
      <HoursScale windows={value} except={when === 'except'} edit={edit} />
      {value.map((w, i) => (
        <div class="window" key={i} role="group" aria-label={`Hours ${i + 1}`}>
          <input type="time" aria-label="From" required value={hhmm(w.start)} onChange={e => e.currentTarget.value && edit(i, { start: minuteOf(e.currentTarget.value) })} />
          <span class="muted">to</span>
          <input type="time" aria-label="To" required value={hhmm(w.end)} onChange={e => e.currentTarget.value && edit(i, { end: minuteOf(e.currentTarget.value) })} />
          <div class="days">
            {WEEK.map(([text, day]) => (
              <label key={day}><input type="checkbox" aria-label={FULL[day]} checked={w.days.includes(day)} onChange={e => edit(i, { days: e.currentTarget.checked ? [...w.days, day] : w.days.filter(d => d !== day) })} /><span aria-hidden="true">{text}</span></label>
            ))}
          </div>
          <button type="button" class="btn plain icon" aria-label={`Remove hours ${i + 1}`} onClick={() => set(value.filter((_, j) => j !== i))}><Icon name="bin" /></button>
          {w.end < w.start && <span class="muted small">Runs into the next day.</span>}
        </div>
      ))}
      <div class="row wrap">
        <button type="button" class="btn" onClick={() => set([...value, { days: [1, 2, 3, 4, 5], start: 540, end: 1020 }])}><Icon name="add" size={18} />Add hours</button>
        <button type="button" class="btn plain" onClick={() => set(myHours)}>Use mornings and evenings</button>
      </div>
    </div>
  );
}

function Editor({ start, isNew }: { start: Rule; isNew: boolean }) {
  const [rule, setRule] = useState(start);
  const [error, setError] = useState('');
  const edit = (patch: Partial<Rule>) => {
    setRule(r => ({ ...r, ...patch }));
    setError('');
  };
  const { sites } = data.value;
  const bare = rule.close === 'feeds' ? sitesOn().filter(s => rule.targets.includes(s.id) && !regionsOf(sites, s).length) : [];
  const save = async (e: Event) => {
    e.preventDefault();
    if (!rule.targets.length) return setError('Pick at least one site.');
    if (rule.when !== 'always' && !rule.windows.length) return setError('Add the hours for this rule.');
    if (rule.when !== 'always' && rule.windows.some(w => !w.days.length)) return setError('Every line of hours needs at least one day.');
    const named = { ...rule, name: rule.name.trim() || list(rule.targets.map(t => site(t)?.title ?? t)), windows: rule.when === 'always' ? [] : rule.windows };
    await change('rules', all => (isNew ? [...all, named] : all.map(r => (r.id === named.id ? named : r))));
    location.hash = 'rules';
    say('Rule saved.');
  };
  const remove = async () => {
    await change('rules', all => all.filter(r => r.id !== start.id));
    location.hash = 'rules';
    say('Rule deleted.', () => void change('rules', all => [...all, start]));
  };
  return (
    <form class="editor" onSubmit={save}>
      <Head title={isNew ? 'New rule' : start.name}>
        {!isNew && <button type="button" class="btn plain danger" onClick={remove}><Icon name="bin" size={18} />Delete</button>}
      </Head>
      <section class="stack"><h2>Sites</h2><SitePick from={sitesOn()} value={rule.targets} set={targets => edit({ targets })} />
        {!sitesOn().length && <p class="muted">No sites yet. <a href="#sites">Add one first.</a></p>}</section>
      <section class="stack"><h2>What closes</h2>
        <Choice label="What closes" value={rule.close} set={close => edit({ close })} of={[['feeds', 'Only the feeds'], ['all', 'The whole site']]} />
        {bare.length > 0 && <p class="notice">{list(bare.map(s => s.title))} has no feed picked yet. Close the whole site, or open it and choose “Pick a part to close” in the toolbar popup.</p>}
      </section>
      <section class="stack"><h2>When</h2>
        <Choice label="When it closes" value={rule.when} of={[['always', 'All the time'], ['during', 'During these hours'], ['except', 'Except these hours']]}
          set={when => edit({ when, windows: when !== 'always' && !rule.windows.length ? [{ days: [1, 2, 3, 4, 5], start: 540, end: 1020 }] : rule.windows })} />
        {rule.when !== 'always' && <Hours value={rule.windows} when={rule.when} set={windows => edit({ windows })} />}
      </section>
      <section class="stack">
        <div class="row"><h2 class="grow">Daily limit</h2><Switch label="Daily limit" on={rule.limitMin !== null} set={on => edit({ limitMin: on ? 30 : null })} /></div>
        {rule.limitMin === null ? <p class="muted">Off. The rule closes as soon as it applies.</p>
          : <><Pull label="Daily limit" value={rule.limitMin} max={180} onInput={limitMin => edit({ limitMin })} />
            <p class="muted">Stays open until this much time is used{rule.targets.length > 1 ? ', shared by all its sites' : ''}. Starts again at midnight.</p></>}
      </section>
      <label class="field"><span>Name</span><input type="text" maxLength={40} value={rule.name} placeholder={list(rule.targets.map(t => site(t)?.title ?? t))} onInput={e => edit({ name: e.currentTarget.value })} /></label>
      <div class="bar row wrap">
        <button class="btn main">Save rule</button><a class="btn" href="#rules">Cancel</a>
        <span class={`grow ${error ? 'stop' : 'muted'}`} role={error ? 'alert' : undefined}>{error || describe(rule)}</span>
      </div>
    </form>
  );
}

export function Rules({ arg }: { arg?: string }) {
  const { rules } = data.value;
  if (arg === 'new') {
    return <Editor isNew start={{ id: newId(), name: '', on: true, targets: [], close: 'feeds', when: 'always', windows: [], limitMin: null }} />;
  }
  const open = rules.find(r => r.id === arg);
  if (open) return <Editor isNew={false} start={open} />;
  return (
    <>
      <Head title="Rules"><a class="btn main" href="#rules/new"><Icon name="add" size={18} />New rule</a></Head>
      {rules.length ? (
        <ul class="register rule-register">
          {rules.map(r => (
            <li key={r.id} class={r.on ? '' : 'inactive'}>
              <a class="rule-link" href={`#rules/${r.id}`}>
                <h3>{r.name}</h3><p class="muted">{describe(r)}</p>
                <span class="icons">{r.targets.map(site).filter(s => s !== undefined).map(s => <Fav key={s.id} of={s} />)}</span>
              </a>
              <Schedule shut={closedBand(r, new Date().getDay())} />
              <Switch label={`${r.name} on`} on={r.on} set={on => void change('rules', all => all.map(x => (x.id === r.id ? { ...x, on } : x)))} />
            </li>
          ))}
        </ul>
      ) : <p class="muted">No rules, so nothing closes. A rule says which sites close, when, and after how much time.</p>}
    </>
  );
}
