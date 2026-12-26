import { signal } from '@preact/signals';
import { render, type ComponentType } from 'preact';
import { useEffect, useMemo, useRef, useState } from 'preact/hooks';
import { dayKey, scheduled, type Rule } from '../engine';
import { builtin } from '../sites';
import { change, myHours, newId } from '../store';
import { countdown, span, timeText } from '../words';
import { FocusPage } from './focus';
import { KeeperPage } from './keeperpage';
import { Choice, connect, data, Fav, Icon, Mark, now, SitePick, sitesOn, statusOf, Toasts, usage } from './kit';
import { Rules } from './rules';
import { SettingsPage } from './settings';
import { enable, Sites } from './sitespage';
import { Case, Hang, Measure, Tape } from './tape';

const DAY = ['Sun', 'Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat'];
const sum = (use: Record<string, number>) => Object.values(use).reduce((a, b) => a + b, 0) / 60;

/** The parts of today in which a rule with hours closes something. Rules closed all day would only hide the others. */
function closedToday(rules: Rule[], day: number): [number, number][] {
  const minutes = Array.from({ length: 1440 }, (_, m) => m);
  const timed = rules.filter(r => r.on && r.when !== 'always' && r.limitMin === null && r.windows.length && !minutes.every(m => scheduled(r, day, m)));
  const out: [number, number][] = [];
  for (const m of minutes) {
    if (!timed.some(r => scheduled(r, day, m))) continue;
    const last = out.at(-1);
    if (last?.[1] === m) last[1] = m + 1;
    else out.push([m, m + 1]);
  }
  return out;
}

function Today() {
  const { prefs, days, rules, log, live } = data.value;
  const goal = prefs.goalMin;
  const used = usage();
  const total = sum(used);
  const at = new Date(now.value);
  const shut = useMemo(() => closedToday(rules, at.getDay()), [rules, at.getDay()]);
  const week = Array.from({ length: 7 }, (_, i) => {
    const d = new Date(at.getFullYear(), at.getMonth(), at.getDate() - 6 + i);
    return { d, min: i === 6 ? total : sum(days[dayKey(d)] ?? {}) };
  });
  const before = Array.from({ length: 7 }, (_, i) => sum(days[dayKey(new Date(at.getFullYear(), at.getMonth(), at.getDate() - 13 + i))] ?? {})).reduce((a, b) => a + b, 0);
  const weekTotal = week.reduce((a, d) => a + d.min, 0);
  const since = new Date(at.getFullYear(), at.getMonth(), at.getDate() - 6).getTime();
  const recent = log.filter(e => e.at >= since);
  const count = (kind: string) => recent.filter(e => e.kind === kind).length;
  const focused = recent.filter(e => e.kind === 'session').reduce((a, e) => a + e.minutes, 0);
  const list = sitesOn().map(s => ({ s, min: (used[s.id] ?? 0) / 60, v: statusOf(s.id) })).sort((a, b) => b.min - a.min);
  const most = Math.max(goal, total) * 1.1;
  const tallest = Math.max(goal, ...week.map(d => d.min)) * 1.15;
  return (
    <>
      <section class="meter graphite" aria-label="Time used today">
        <div class="reading">
          <div>
            <h1><span class="vh">Today </span><Measure value={total} className="elapsed"/></h1>
            <p class="muted">{total <= goal ? `${span(goal - total)} left of ${span(goal)}` : `${span(total - goal)} over ${span(goal)}`}</p>
          </div>
          {live.session && <a class="btn main" href="session.html">Show session</a>}
        </div>
        <Tape value={total} max={most} goal={goal} labels housed label={`${span(total)} used, goal ${span(goal)}`} />
      </section>
      {live.emergencyUntil > now.value && (
        <div class="notice row"><span class="grow">Everything is open for {countdown(live.emergencyUntil - now.value)}.</span>
          <button class="btn" onClick={() => change('live', l => ({ ...l, emergencyUntil: 0 }))}>End it now</button></div>
      )}
      <div class="today-grid">
        <div class="today-ledger">
          <section class="stack">
            <h2>By site</h2>
            {list.length ? (
              <ul class="uses">
                {list.map(({ s, min, v }) => (
                  <li key={s.id}>
                    <span class="name"><Fav of={s} /><span>{s.title}</span>{v.close !== 'none' && <span class="stop" title={v.close === 'all' ? 'Closed now' : 'Feeds closed now'}><Icon name="lock" size={14} /><span class="vh">closed now</span></span>}</span>
                    <Tape value={min} max={most} height={20} /><span class="val">{span(min)}</span>
                  </li>
                ))}
              </ul>
            ) : <p class="muted">No sites yet. <a href="#sites">Add one</a> and its time shows up here.</p>}
          </section>
          {shut.length > 0 && (
            <section class="stack day-scale">
              <div class="tight"><h2>The day, {timeText(at.getHours() * 60 + at.getMinutes())}</h2><p class="muted">Red marks the hours when a rule closes something.</p></div>
              <Tape value={at.getHours() * 60 + at.getMinutes()} max={1440} height={32} labels shut={shut} label={`Closed ${shut.map(([a, b]) => `${timeText(a)} to ${timeText(b)}`).join(', ')}`} />
            </section>
          )}
        </div>
        <section class="history">
          <div class="tight">
            <h2>Last seven days</h2>
            <p class="muted">{span(weekTotal)} in total{before > 0 ? `, ${span(Math.abs(weekTotal - before))} ${weekTotal <= before ? 'less' : 'more'} than the week before` : ''}. The dashed line is your goal.</p>
          </div>
          <div class="week">
            {week.map(({ d, min }, i) => (
              <div class={`day ${i === 6 ? 'now' : ''}`} key={i}>
                <Hang value={min} max={tallest} goal={goal} label={`${span(min)}`} />
                <span class="num" style={{ fontSize: '20px' }}>{Math.round(min) || '0'}</span>
                <span>{i === 6 ? 'Today' : DAY[d.getDay()]}</span>
              </div>
            ))}
          </div>
        </section>
      </div>
      <dl class="facts">
        <div><dt>turned back at the gate</dt><dd class="num">{count('leave')}</dd></div>
        <div><dt>passes used</dt><dd class="num">{count('pass')}</dd></div>
        <div><dt>of focus</dt><dd><Measure value={focused}/></dd></div>
      </dl>
    </>
  );
}

function Welcome() {
  const [picked, setPicked] = useState<string[]>(['youtube', 'instagram', 'x', 'reddit']);
  const [start, setStart] = useState<'always' | 'during' | 'limit'>('always');
  const [refused, setRefused] = useState(false);
  const go = async () => {
    if (!(await enable(builtin.filter(s => picked.includes(s.id))))) return setRefused(true);
    const rule: Rule = {
      id: newId(), name: 'Feeds', on: true, targets: picked, close: 'feeds',
      when: start === 'during' ? 'during' : 'always', windows: start === 'during' ? myHours : [], limitMin: start === 'limit' ? 30 : null,
    };
    await change('rules', r => [...r, rule]);
    await change('prefs', p => ({ ...p, welcomed: true }));
    location.hash = start === 'always' ? 'today' : `rules/${rule.id}`;
  };
  return (
    <main class="welcome">
      <header class="intro graphite">
        <div class="brand"><Mark size={32} /><span>Minwise</span></div>
        <div class="stack"><h1>Which feeds do you want closed?</h1><p class="muted">Search, messages and direct links on these sites keep working.</p></div>
        <div class="intro-case"><Case of="hero" priority /></div>
      </header>
      <div class="welcome-form">
        <SitePick from={builtin} value={picked} set={setPicked} />
        <section class="stack">
          <h2>When?</h2>
          <Choice label="When feeds close" value={start} set={setStart} of={[['always', 'All the time'], ['during', 'At set hours'], ['limit', 'After 30 min a day']]} />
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
      <aside class="side graphite">
        <div class="brand"><Mark /><span>Minwise</span></div>
        <nav aria-label="Main">
          {Object.entries(pages).map(([id, [title, icon]]) => (
            <a key={id} href={`#${id}`} aria-current={id === here ? 'page' : undefined}><Icon name={icon} /><span>{title}</span></a>
          ))}
        </nav>
      </aside>
      <main class={`deck deck-${here}`} ref={main} tabIndex={-1}><Page key={hash.value} arg={arg} /></main>
      <Toasts />
    </div>
  );
}

await connect();
render(<App />, document.getElementById('root')!);
