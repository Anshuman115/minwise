import { signal } from '@preact/signals';
import type { ComponentType } from 'preact';
import { useEffect, useMemo, useRef, useState } from 'preact/hooks';
import { clockAt, dayKey, MY_HOURS, scheduled, stretches, type Rule, type Stretch, type Verdict } from '../engine';
import { builtin } from '../sites';
import { change, newId, quartersNow, type LogEntry } from '../store';
import { DAY_NAMES, span, timeText } from '../words';
import { FocusPage } from './focus';
import { Air, DayCurve, Digits, Measure, Week } from './horizon';
import { KeeperPage } from './keeperpage';
import { Choice, data, dayLeft, Fav, Icon, Mark, minutesOf, mount, now, opening, SitePick, sitesOn, statusOf, Toasts, usage, wide } from './kit';
import { Rules } from './rules';
import { SettingsPage } from './settings';
import { enable, Sites } from './sitespage';
import { passLight } from './sky';

/** The parts of today in which a rule with hours closes something. Rules closed all day would only hide the others. */
function closedToday(rules: Rule[], day: number): Stretch[] {
  const allDay = (r: Rule) => stretches(m => !scheduled(r, day, m)).length === 0;
  const timed = rules.filter(r => r.on && r.limitMin === null && !allDay(r));
  return stretches(m => timed.some(r => scheduled(r, day, m)));
}

function Today() {
  const { prefs, days, rules, log, live } = data.value;
  const goal = prefs.goalMin;
  const used = usage();
  const total = minutesOf(used);
  const { number, under, light } = dayLeft();
  const at = new Date(now.value);
  const { minute } = clockAt(now.value);
  const shut = useMemo(() => closedToday(rules, at.getDay()), [rules, at.getDay()]);
  const week = Array.from({ length: 7 }, (_, i) => {
    const d = new Date(at.getFullYear(), at.getMonth(), at.getDate() - 6 + i);
    return { d, min: i === 6 ? total : minutesOf(days[dayKey(d)] ?? {}) };
  });
  const before = Array.from({ length: 7 }, (_, i) => minutesOf(days[dayKey(new Date(at.getFullYear(), at.getMonth(), at.getDate() - 13 + i))] ?? {})).reduce((a, b) => a + b, 0);
  const weekTotal = week.reduce((a, d) => a + d.min, 0);
  const since = new Date(at.getFullYear(), at.getMonth(), at.getDate() - 6).getTime();
  const recent = log.filter(e => e.at >= since);
  const count = (kind: LogEntry['kind']) => recent.filter(e => e.kind === kind).length;
  const focused = recent.filter(e => e.kind === 'session').reduce((a, e) => a + e.minutes, 0);
  const list = sitesOn().map(s => ({ s, min: (used[s.id] ?? 0) / 60, v: statusOf(s.id) })).sort((a, b) => b.min - a.min);
  const stateOf = (id: string, v: Verdict) => {
    if (v.close === 'none') return v.why === 'pass' ? `Open until ${timeText(clockAt(live.passes[id]!).minute)}` : 'Open';
    const opens = opening(id);
    return `${v.close === 'all' ? 'Closed' : 'Feeds closed'}${opens ? `, opens ${opens}` : ''}`;
  };
  const closed = shut.map(([a, b]) => `${timeText(a)} to ${timeText(b)}`).join(', ');
  return (
    <>
      <Air horizon={wide.value ? 322 : 276} light={light} sun={wide.value ? 5 : 4}>
        <p class="muted">{at.toLocaleDateString('en-GB', { weekday: 'long', day: 'numeric', month: 'long' })}</p>
        <h1 class="reading"><Digits text={number} /><span>{under}</span></h1>
      </Air>
      <div class="land">
        {live.session && <div class="notice row"><p class="grow">A focus session is running.</p><a class="btn" href="session.html">Show session</a></div>}
        <div class="today-grid">
          <section>
            <h2>By site</h2>
            {list.length ? (
              <ul class="uses">
                {list.map(({ s, min, v }) => <li key={s.id}><Fav of={s} size={34} /><span class="grow"><strong>{s.title}</strong><small>{stateOf(s.id, v)}</small></span><span>{span(min)}</span></li>)}
              </ul>
            ) : <p class="muted">No sites yet. <a href="#sites">Add one</a> and its time shows up here.</p>}
          </section>
          <section class="stack">
            <div class="row"><h2 class="grow">Your day</h2><p class="muted small">{total >= 1 ? `${span(total)} in feeds` : 'No time in feeds yet'}</p></div>
            <DayCurve quarters={quartersNow(data.value.today, now.value)} minute={minute} shut={shut} height={wide.value ? 176 : 96}
              label={`${span(total)} today.${closed && ` A rule closes something ${closed}.`}`} />
            {closed && <p class="muted small">Red marks the hours when a rule closes something.</p>}
          </section>
          <section class="stack">
            <h2>Last seven days</h2>
            <Week goal={goal} days={week.map(({ d, min }, i) => ({ name: i === 6 ? 'Today' : DAY_NAMES[d.getDay()]!, minutes: min }))} />
            <p class="muted small">{span(weekTotal)} in total{before > 0 ? `, ${span(Math.abs(weekTotal - before))} ${weekTotal <= before ? 'less' : 'more'} than the week before` : ''}. The dashed line is your goal of {span(goal)}.</p>
          </section>
        </div>
        <dl class="facts">
          <div><dt>turned back at the gate</dt><dd>{count('leave')}</dd></div>
          <div><dt>passes used</dt><dd>{count('pass')}</dd></div>
          <div><dt>of focus</dt><dd><Measure value={focused} /></dd></div>
        </dl>
      </div>
    </>
  );
}

const DAWN = passLight(30);

function Welcome() {
  const [picked, setPicked] = useState<string[]>(['youtube', 'instagram', 'x', 'reddit']);
  const [start, setStart] = useState<'always' | 'during' | 'limit'>('always');
  const [refused, setRefused] = useState(false);
  const go = async () => {
    if (!(await enable(builtin.filter(s => picked.includes(s.id))))) return setRefused(true);
    const rule: Rule = {
      id: newId(), name: 'Feeds', on: true, targets: picked, close: 'feeds',
      when: start === 'during' ? 'during' : 'always', windows: start === 'during' ? MY_HOURS : [], limitMin: start === 'limit' ? 30 : null,
    };
    await change('rules', r => [...r, rule]);
    await change('prefs', p => ({ ...p, welcomed: true }));
    location.hash = start === 'always' ? 'today' : `rules/${rule.id}`;
  };
  return (
    <main class="welcome">
      <Air horizon={300} light={DAWN}>
        <div class="brand"><Mark size={32} /><span>Minwise</span></div>
        <h1>Which feeds do you want closed?</h1><p class="muted">Search, messages and direct links on these sites keep working.</p>
      </Air>
      <div class="land slim">
        <SitePick from={builtin} value={picked} set={setPicked} />
        <section class="stack">
          <h2>When?</h2>
          <Choice label="When feeds close" value={start} set={setStart} of={[['always', 'All the time'], ['during', 'At set hours'], ['limit', 'After 30 min']]} />
        </section>
        {refused && <p class="notice bad" role="alert">The browser did not give access, so nothing was closed. Minwise only runs on the sites you pick here.</p>}
        <div class="row wrap">
          <button class="btn main" disabled={!picked.length} onClick={go}>Close {picked.length === 1 ? 'this feed' : `${picked.length} feeds`}</button>
          <button class="btn plain" onClick={() => change('prefs', p => ({ ...p, welcomed: true }))}>Set up by hand</button>
        </div>
        <p class="muted small">Your browser asks for access to these sites next. Your time and rules stay on this computer.</p>
      </div>
    </main>
  );
}

const pages = {
  today: ['Today', 'today', Today], rules: ['Rules', 'rules', Rules], sites: ['Sites', 'sites', Sites], focus: ['Focus', 'focus', FocusPage],
  keeper: ['Gatekeeper', 'keeper', KeeperPage], settings: ['Settings', 'settings', SettingsPage],
} satisfies Record<string, [string, Parameters<typeof Icon>[0]['name'], ComponentType<{ arg?: string }>]>;

const isPage = (s: string | undefined): s is keyof typeof pages => s !== undefined && s in pages;
const hash = signal(location.hash.slice(1));
addEventListener('hashchange', () => (hash.value = location.hash.slice(1)));

function App() {
  const [name, arg] = hash.value.split('/');
  const here = isPage(name) ? name : 'today';
  const main = useRef<HTMLElement>(null);
  useEffect(() => {
    document.title = `${pages[here][0]} · Minwise`;
    scrollTo(0, 0);
    if (hash.value) main.current?.focus({ preventScroll: true });
  }, [hash.value]);
  if (!data.value.prefs.welcomed) return <Welcome />;
  const Page: ComponentType<{ arg?: string }> = pages[here][2];
  return (
    <div class="shell">
      <aside class="side">
        <div class="brand"><Mark /><span>Minwise</span></div>
        <nav aria-label="Main">
          {Object.entries(pages).map(([id, [title, icon]]) => (
            <a key={id} href={`#${id}`} aria-current={id === here ? 'page' : undefined}><Icon name={icon} /><span>{title}</span></a>
          ))}
        </nav>
      </aside>
      <main ref={main} tabIndex={-1}><Page key={hash.value} arg={arg} /></main>
      <Toasts />
    </div>
  );
}

await mount(() => <App />);
