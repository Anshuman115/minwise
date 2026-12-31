import { signal } from '@preact/signals';
import type { ComponentType } from 'preact';
import { useEffect, useRef, useState } from 'preact/hooks';
import limits from '../../../shared/limits.json';
import { clockAt, dayKey, flipIn, MIN, scheduled, stretches, usedSeconds, verdict, WORK_HOURS, type Rule } from '../engine';
import { builtin, withItem, type Site } from '../sites';
import { change, newId, quartersNow, update } from '../store';
import { dayPair, inPair, places, weekPair } from '../tokens';
import { DAY_NAMES, moment, span, timeText, until } from '../words';
import { useAction } from './action';
import { FocusPage } from './focus';
import { DayCurve, MinuteArc, Segments, Strip, Week } from './instruments';
import { KeeperPage } from './keeperpage';
import { Act, ActionButton, Choice, data, Fav, Icon, Mark, minutesOf, mount, now, opensFor, SitePick, sitePair, sitesOn, statusOf, usage } from './kit';
import { Rules } from './rules';
import { SettingsPage } from './settings';
import { enable, Sites } from './sitespage';

/** When an open site next closes by the clock: a pass runs out or the hours of a rule begin. Limits depend on use, so they are not foreseen. */
function closesAt(id: string): number | null {
  const { rules, live } = data.value;
  const { day, minute } = clockAt(now.value);
  const flips = rules.filter(r => r.on && r.targets.includes(id) && r.when !== 'always')
    .map(r => flipIn(r.windows, day, minute))
    .flatMap(wait => (wait === null ? [] : [now.value - now.value % MIN + wait * MIN]));
  const pass = live.passes[id] ?? 0;
  const times = (pass > now.value ? [pass, ...flips] : flips).sort((a, b) => a - b);
  const today = dayKey(new Date(now.value));
  // Limits start again at midnight.
  return times.find(t => verdict(id, rules, dayKey(new Date(t)) === today ? usage() : {}, live, clockAt(t)).close !== 'none') ?? null;
}

/** The next thing that opens, else the next that closes. */
function nextLine(sites: Site[]): string {
  const first = (when: (s: Site) => number | null, word: string) => {
    const found = sites.flatMap(s => {
      const at = when(s);
      return at === null ? [] : [{ at, title: s.title }];
    }).sort((a, b) => a.at - b.at)[0];
    return found ? `${found.title} ${word} ${moment(found.at, now.value)}.` : '';
  };
  return first(s => opensFor(s.id), 'opens') || first(s => (statusOf(s.id).close === 'none' ? closesAt(s.id) : null), 'closes');
}

function titleFor(used: number, goal: number): string {
  if (!used) return 'All yours';
  if (used > goal) return `${used - goal} min over`;
  if (used === goal) return `That is the ${span(goal)}`;
  if (used < goal * .5) return 'Plenty left';
  return used < goal * .8 ? 'More than half used' : `${goal - used} min left`;
}

function dayWord(quarters: Record<string, number>, total: number): string {
  const used = Object.entries(quarters).filter(([, seconds]) => seconds > 0).map(([q, seconds]) => [Number(q), seconds] as const);
  if (!used.length) return total ? `${span(total)} so far` : 'Nothing yet';
  const last = Math.max(...used.map(([q]) => q));
  if (Math.floor(clockAt(now.value).minute / 15) - last > 4) return `Quiet since ${timeText((last + 1) * 15)}`;
  const hours = new Map<number, number>();
  for (const [q, seconds] of used) hours.set(Math.floor(q / 4), (hours.get(Math.floor(q / 4)) ?? 0) + seconds);
  const [busiest] = [...hours].sort((a, b) => b[1] - a[1])[0]!;
  return `Busiest around ${timeText(busiest * 60)}`;
}

function SiteTile({ of }: { of: Site }) {
  const { rules, live } = data.value;
  const { day, minute } = clockAt(now.value);
  const used = usage();
  const v = statusOf(of.id);
  const mine = rules.filter(r => r.on && r.targets.includes(of.id));
  const limits = mine.filter(r => r.limitMin !== null && scheduled(r, day, minute))
    .map(r => ({ limit: r.limitMin!, spent: usedSeconds(r, used) / 60 }))
    .sort((a, b) => (a.limit - a.spent) - (b.limit - b.spent));
  const tight = limits[0];
  const shut = stretches(m => mine.some(r => r.limitMin === null && scheduled(r, day, m)));
  const opens = v.close === 'none' ? null : opensFor(of.id);

  let word: string, small: string;
  if (v.close !== 'none') {
    word = v.close === 'all' ? 'Closed' : 'Feeds closed';
    small = opens === null ? '' : `until ${until(opens, now.value)}`;
  } else if (v.why === 'pass') {
    word = 'Open';
    small = `until ${timeText(clockAt(live.passes[of.id]!).minute)}`;
  } else if (tight) {
    word = `${Math.max(1, Math.ceil(tight.limit - tight.spent))} min left`;
    small = `of ${tight.limit} today`;
  } else {
    word = 'Open';
    small = `${span((used[of.id] ?? 0) / 60)} so far`;
  }
  return (
    <a class="tile" href={`#sites/${encodeURIComponent(of.id)}`} style={sitePair(of.id)}>
      <span class="head"><Fav of={of} />{of.title}</span>
      {tight && (v.why === 'limit' || !shut.length) ? <Segments used={tight.spent} total={tight.limit} /> : shut.length ? <Strip shut={shut} now={minute} /> : null}
      <span class="word">{word}</span>
      <small>{small}</small>
    </a>
  );
}

function Today() {
  const { prefs, days, live, today } = data.value;
  const goal = prefs.goalMin;
  const total = minutesOf(usage());
  const used = Math.round(total);
  const at = new Date(now.value);
  const { minute } = clockAt(now.value);
  // The day before moves into `days` with the first use of a new one.
  const recorded = { ...days, [today.key]: today.usage };
  const week = Array.from({ length: 7 }, (_, i) => {
    const d = new Date(at.getFullYear(), at.getMonth(), at.getDate() - 6 + i);
    const record = i === 6 ? undefined : recorded[dayKey(d)];
    return { name: i === 6 ? 'Today' : DAY_NAMES[d.getDay()]!, minutes: i === 6 ? total : minutesOf(record ?? {}), known: !!record };
  });
  const past = week.filter(d => d.known);
  const usual = past.length ? past.reduce((a, d) => a + d.minutes, 0) / past.length : total;
  const sites = sitesOn();
  const line = live.session ? '' : nextLine(sites);
  const quarters = quartersNow(today, now.value);
  const word = dayWord(quarters, total);
  return (
    <>
      <div class="hero peak">
        <header class="top">
          <p>{at.toLocaleDateString('en-GB', { weekday: 'long' })}</p>
          <a class="btn plain icon narrow" href="#sites" aria-label="Sites"><Icon name="sites" size="lg" /></a>
          <a class="btn plain icon narrow" href="#settings" aria-label="Settings"><Icon name="settings" size="lg" /></a>
        </header>
        <MinuteArc used={total} total={goal} />
        <p class="minutes">{used}</p>
        <p class="of">of {goal} minutes</p>
        <h1>{titleFor(used, goal)}</h1>
        {line && <p>{line}</p>}
        {live.session && <a class="btn" href="session.html">Show focus session</a>}
      </div>
      <div class="page">
        <div class="tiles">
          <section class="tile half" style={inPair(dayPair)}>
            <h2 class="head">Your day</h2>
            <DayCurve quarters={quarters} minute={minute} label={`${span(total)} today. ${word}.`} />
            <p class="word">{word}</p>
          </section>
          {sites.map(s => <SiteTile key={s.id} of={s} />)}
          {!sites.length && (
            <a class="tile" href="#sites"><span class="head">Sites</span><span class="word">No sites yet</span><small>Add one to see its time</small></a>
          )}
          <section class="tile" style={inPair(weekPair)}>
            <h2 class="head">This week</h2>
            <Week days={week} goal={goal} />
            <p class="word">{span(usual)}</p>
            <small>on a usual day</small>
          </section>
        </div>
      </div>
    </>
  );
}

function Welcome() {
  const [picked, setPicked] = useState<string[]>(['youtube', 'instagram', 'x', 'reddit']);
  const [close, setClose] = useState<Rule['close']>('feeds');
  const [start, setStart] = useState<'always' | 'during' | 'limit'>('always');
  /** Set once, so that trying again saves the same rule. */
  const [id] = useState(newId);
  const thing = close === 'all' ? 'site' : 'feed';
  const go = useAction(async job => {
    await enable(job, builtin.filter(s => picked.includes(s.id)));
    const rule: Rule = {
      id, name: close === 'all' ? 'Sites' : 'Feeds', on: true, targets: picked, close,
      when: start === 'during' ? 'during' : 'always', windows: start === 'during' ? [WORK_HOURS] : [], limitMin: start === 'limit' ? limits.limit : null,
    };
    await update(['rules', 'prefs'], ({ rules, prefs }) => ({ rules: withItem(rules, rule), prefs: { ...prefs, welcomed: true } }));
  }, {
    once: true, inline: true, failed: 'Your choices could not be saved.',
    done: () => {
      location.hash = start === 'always' ? 'today' : `rules/${id}`;
    },
  });
  return (
    <main class="welcome">
      <div class="hero peak">
        <p class="brand"><Mark />Minwise</p>
        <h1>Which sites take your time?</h1>
        <p>Close only their feeds, or the whole site.</p>
      </div>
      <div class="page">
        <div class="tiles forms">
          <section class="box wide"><h2>Sites</h2><SitePick from={builtin} value={picked} set={setPicked} /></section>
          <section class="box wide"><h2>What closes</h2>
            <Choice label="What closes" value={close} set={setClose} of={[['feeds', 'Only the feeds'], ['all', 'The whole site']]} />
            <p class="muted">{close === 'all' ? 'The site does not open at all without a pass.' : 'Search, messages and direct links keep working.'}</p>
          </section>
          <section class="box wide"><h2>When</h2>
            <Choice label="When it closes" value={start} set={setStart} of={[['always', 'All the time'], ['during', 'At set hours'], ['limit', `After ${limits.limit} min`]]} />
          </section>
        </div>
        {go.phase.is === 'error' && <p class="notice bad" role="alert">{go.phase.why} Nothing was closed. Minwise only runs on the sites you pick here.</p>}
        <ActionButton class="btn main" disabled={!picked.length} of={go} press={() => go.run()}>Close {picked.length === 1 ? `this ${thing}` : `${picked.length} ${thing}s`}</ActionButton>
        <Act class="btn plain" once failed="Minwise could not be set up." work={() => change('prefs', p => ({ ...p, welcomed: true }))}>Set up by hand</Act>
        <p class="muted small">Your browser asks for access to these sites next. Your time and rules stay on this computer.</p>
      </div>
    </main>
  );
}

const pages = {
  today: { title: 'Today', short: 'Today', place: 'today', Page: Today },
  rules: { title: 'Rules', short: 'Rules', place: 'rules', Page: Rules },
  sites: { title: 'Sites', short: '', place: 'today', Page: Sites },
  focus: { title: 'Focus', short: 'Focus', place: 'focus', Page: FocusPage },
  keeper: { title: 'Gatekeeper', short: 'Keeper', place: 'keeper', Page: KeeperPage },
  settings: { title: 'Settings', short: '', place: 'today', Page: SettingsPage },
} satisfies Record<string, { title: string; short: string; place: keyof typeof places; Page: ComponentType<{ arg?: string }> }>;

type Name = keyof typeof pages;
const isPage = (s: string | undefined): s is Name => s !== undefined && s in pages;
const hash = signal(location.hash.slice(1));
addEventListener('hashchange', () => (hash.value = location.hash.slice(1)));

function App() {
  const [name, arg] = hash.value.split('/');
  const here: Name = isPage(name) ? name : 'today';
  const { welcomed } = data.value.prefs;
  const main = useRef<HTMLElement>(null);
  useEffect(() => {
    document.title = `${pages[here].title} · Minwise`;
    scrollTo(0, 0);
    if (hash.value) main.current?.focus({ preventScroll: true });
  }, [hash.value]);
  useEffect(() => {
    document.documentElement.className = `app ${welcomed ? pages[here].place : 'today'}`;
  }, [here, welcomed]);
  if (!welcomed) return <Welcome />;
  const Page: ComponentType<{ arg?: string }> = pages[here].Page;
  const plus = (here === 'today' || here === 'rules') && !arg;
  return (
    <>
      <nav class={`nav${plus ? ' beside' : ''}`} aria-label="Main">
        <p class="brand"><Mark />Minwise</p>
        {Object.entries(pages).map(([id, { title, short }]) => (
          <a key={id} class={short ? '' : 'wide-only'} href={`#${id}`} aria-current={id === here ? 'page' : undefined}>
            <Icon name={id as Name} />
            {short && short !== title ? <><span class="wide-only">{title}</span><span class="narrow">{short}</span></> : <span>{title}</span>}
          </a>
        ))}
      </nav>
      <main ref={main} tabIndex={-1}><Page key={hash.value} arg={arg} /></main>
      {plus && <a class="plus" href="#rules/new" aria-label="New rule"><Icon name="add" size="lg" /></a>}
    </>
  );
}

await mount(() => <App />);
