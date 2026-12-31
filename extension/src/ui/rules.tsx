import { useState } from 'preact/hooks';
import limits from '../../../shared/limits.json';
import { Told } from '../action';
import { clockAt, scheduled, stretches, usedSeconds, WORK_HOURS, type Rule, type Window } from '../engine';
import { regionsOf, withItem } from '../sites';
import { change, newId } from '../store';
import { DAY_NAMES, dayText, describe, hhmm, list, rangeText, span, WEEK } from '../words';
import { say, useAction } from './action';
import { HoursScale } from './hours-scale';
import { Segments, Strip } from './instruments';
import { Act, ActionButton, Choice, data, Fav, Head, Icon, pair, Range, site, SitePick, sitesOn, Switch, usage } from './kit';

const minuteOf = (text: string) => Number(text.slice(0, 2)) * 60 + Number(text.slice(3, 5));

function Hours({ value, when, set }: { value: Window[]; when: Rule['when']; set: (w: Window[]) => void }) {
  const edit = (i: number, patch: Partial<Window>) => set(value.map((w, j) => (j === i ? { ...w, ...patch } : w)));
  return (
    <>
      <HoursScale windows={value} except={when === 'except'} edit={edit} />
      {value.map((w, i) => (
        <div class="window" key={i} role="group" aria-label={`Hours ${i + 1}`}>
          <input type="time" aria-label="From" required value={hhmm(w.start)} onChange={e => e.currentTarget.value && edit(i, { start: minuteOf(e.currentTarget.value) })} />
          <span class="muted">to</span>
          <input type="time" aria-label="To" required value={hhmm(w.end)} onChange={e => e.currentTarget.value && edit(i, { end: minuteOf(e.currentTarget.value) })} />
          <button type="button" class="btn plain icon" aria-label={`Remove hours ${i + 1}`} onClick={() => set(value.filter((_, j) => j !== i))}><Icon name="bin" /></button>
          <div class="days">
            {WEEK.map(day => (
              <label key={day}><input type="checkbox" aria-label={DAY_NAMES[day]} checked={w.days.includes(day)} onChange={e => edit(i, { days: e.currentTarget.checked ? [...w.days, day] : w.days.filter(d => d !== day) })} /><span aria-hidden="true">{DAY_NAMES[day]!.slice(0, 2)}</span></label>
            ))}
          </div>
          {w.end < w.start && <span class="muted small">Runs into the next day.</span>}
        </div>
      ))}
      <button type="button" class="btn start" onClick={() => set([...value, WORK_HOURS])}><Icon name="add" />Add hours</button>
    </>
  );
}

function Editor({ start, isNew }: { start: Rule; isNew: boolean }) {
  const [rule, setRule] = useState(start);
  const save = useAction(async () => {
    if (!rule.targets.length) throw new Told('Pick at least one site.');
    if (rule.when !== 'always' && !rule.windows.length) throw new Told('Add the hours for this rule.');
    if (rule.when !== 'always' && rule.windows.some(w => !w.days.length)) throw new Told('Every line of hours needs at least one day.');
    const named = { ...rule, name: rule.name.trim() || list(rule.targets.map(t => site(t)?.title ?? t)), windows: rule.when === 'always' ? [] : rule.windows };
    await change('rules', all => (isNew ? withItem(all, named) : all.map(r => (r.id === named.id ? named : r))));
  }, {
    once: true, inline: true, failed: 'The rule could not be saved.',
    done: () => {
      location.hash = 'rules';
      say('Rule saved.');
    },
  });
  const error = save.phase.is === 'error' && save.phase.why;
  const edit = (patch: Partial<Rule>) => {
    setRule(r => ({ ...r, ...patch }));
    if (error) save.reset();
  };
  const { sites } = data.value;
  const bare = rule.close === 'feeds' ? sitesOn().filter(s => rule.targets.includes(s.id) && !regionsOf(sites, s).length) : [];
  return (
    <form class="page editor" onSubmit={e => { e.preventDefault(); save.run(); }}>
      <Head title={isNew ? 'New rule' : start.name}>
        {!isNew && <Act class="btn plain danger" once failed="The rule could not be deleted." work={() => change('rules', all => all.filter(r => r.id !== start.id))}
          done={() => { location.hash = 'rules'; say('Rule deleted.', () => change('rules', all => withItem(all, start))); }}><Icon name="bin" />Delete</Act>}
      </Head>
      <div class="tiles forms">
        <section class="box wide"><h2>Sites</h2><SitePick from={sitesOn()} value={rule.targets} set={targets => edit({ targets })} />
          {!sitesOn().length && <p class="muted">No sites yet. <a href="#sites">Add one first.</a></p>}</section>
        <section class="box"><h2>What closes</h2>
          <Choice label="What closes" value={rule.close} set={close => edit({ close })} of={[['feeds', 'Only the feeds'], ['all', 'The whole site']]} />
          {bare.length > 0 && <p class="notice">{list(bare.map(s => s.title))} has no feed picked yet. Close the whole site, or open it and choose “Pick a part to close” in the toolbar popup.</p>}
        </section>
        <section class="box">
          <div class="row"><h2 class="grow">Daily limit</h2><Switch label="Daily limit" on={rule.limitMin !== null} set={on => edit({ limitMin: on ? limits.limit : null })} /></div>
          <p class="muted">{rule.limitMin === null ? 'Off. The rule closes as soon as it applies.'
            : `Open until this much time is used${rule.targets.length > 1 ? ', shared by its sites' : ''}. Starts again at midnight.`}</p>
          {rule.limitMin !== null && <Range label="Daily limit" value={rule.limitMin} min={limits.limitFrom} max={limits.limitTo} onInput={limitMin => edit({ limitMin })} />}
        </section>
        <section class="box wide"><h2>When</h2>
          <Choice label="When it closes" value={rule.when} of={[['always', 'All the time'], ['during', 'At set hours'], ['except', 'Outside set hours']]}
            set={when => edit({ when, windows: when !== 'always' && !rule.windows.length ? [WORK_HOURS] : rule.windows })} />
          {rule.when !== 'always' && <Hours value={rule.windows} when={rule.when} set={windows => edit({ windows })} />}
        </section>
        <section class="box wide"><label class="field"><span>Name</span><input type="text" maxLength={40} value={rule.name} placeholder={list(rule.targets.map(t => site(t)?.title ?? t))} onInput={e => edit({ name: e.currentTarget.value })} /></label></section>
      </div>
      <div class="dock">
        <span class={`grow summary ${error ? 'stop' : ''}`} role={error ? 'alert' : undefined}>{error || describe(rule)}</span>
        <a class="btn" href="#rules">Cancel</a><ActionButton class="btn main" of={save}>Save rule</ActionButton>
      </div>
    </form>
  );
}

/** What a rule does, as the big words of its tile and the line under them. */
function words(rule: Rule, used: number): [string, string] {
  const sameDays = rule.windows.every(w => dayText(w.days) === dayText(rule.windows[0]!.days));
  const ranges = list(rule.windows.map(rangeText));
  const days = rule.when === 'always' || !rule.windows.length ? '' : sameDays ? dayText(rule.windows[0]!.days) : 'Days differ';
  if (rule.limitMin !== null) return [`${span(rule.limitMin)} a day`, [`${Math.round(used)} used`, days].filter(Boolean).join(', ')];
  const closed = rule.close === 'all' ? 'Closed' : 'Feeds closed';
  if (rule.when === 'always') return [`${closed} all day`, 'Every day'];
  if (!rule.windows.length) return ['No hours set', ''];
  return [`${closed} ${rule.when === 'except' ? 'except ' : ''}${sameDays ? ranges : 'at set hours'}`, days];
}

/** Rules take green, amber, blue, violet, pink, coral. */
const colours = [4, 2, 3, 5, 0, 1];

function RuleTile({ rule, position }: { rule: Rule; position: number }) {
  const { day, minute } = clockAt();
  const used = usedSeconds(rule, usage()) / 60;
  const [word, small] = words(rule, used);
  return (
    <li class={`tile rule${rule.on ? '' : ' off'}`} style={pair(colours[position % colours.length]!)}>
      <a href={`#rules/${rule.id}`}>
        <span class="head"><h2 class="grow">{rule.name}</h2>
          <span class="logos">{rule.targets.map(site).filter(s => s !== undefined).map(s => <Fav key={s.id} of={s} />)}</span></span>
        {rule.limitMin !== null ? <Segments used={used} total={rule.limitMin} />
          : <Strip shut={stretches(m => scheduled(rule, day, m))} now={minute} />}
        <span class="word">{rule.on ? word : 'Off'}</span>
        <small>{rule.on ? small : word}</small>
      </a>
      <Switch label={`${rule.name} on`} on={rule.on} set={on => change('rules', all => all.map(x => (x.id === rule.id ? { ...x, on } : x)))} />
    </li>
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
    <div class="page">
      <Head title="Rules" />
      {rules.length ? (
        <ul class="tiles rulelist">{rules.map((r, i) => <RuleTile key={r.id} rule={r} position={i} />)}</ul>
      ) : <p class="box">No rules, so nothing closes. A rule says which sites close, when, and after how much time.</p>}
    </div>
  );
}
