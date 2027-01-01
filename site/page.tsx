import { render, type ComponentChild } from 'preact';
import { useEffect, useRef, useState } from 'preact/hooks';
import { clockAt, inWindows, MIN, stretches, WORK_HOURS, type Window } from '../extension/src/engine';
import { fill, greeting, holdSays, holdSeconds, holdTimes, levelOf, quick } from '../extension/src/keeper';
import { dayPair, inPair, pairs, weekPair } from '../extension/src/tokens';
import { HoldButton } from '../extension/src/ui/hold';
import { HoursScale } from '../extension/src/ui/hours-scale';
import { DayCurve, Dial, MinuteArc, Segments, Strip, Week } from '../extension/src/ui/instruments';
import { Levels } from '../extension/src/ui/levels';
import { dayText, minutesUnit, span, timeText, WEEK } from '../extension/src/words';
import limits from '../shared/limits.json';

const APP = 'Instagram';
/** The demo holds as a new install does. */
const HOLD = holdTimes({});
const [pink, , amber, blue, green] = pairs;

/** A task without a detail gets a question the first time, as the Gatekeeper is told to do. */
const asks: Record<string, string> = {
  'Reply to a message': 'Who is it for, and how long?',
  'Look something up': 'What exactly, and how long?',
};

type Said = { from: 'keeper' | 'you'; text: string };
type Stage = { view: 'ask' } | { view: 'chat'; turns: Said[]; noes: number } | { view: 'yes'; minutes: number; line: string } | { view: 'hold' } | { view: 'open'; minutes: number };

/** The gate card, answered by examples instead of a model. */
function Card({ ai, level: chosen }: { ai: boolean; level: number }) {
  const start: Stage = { view: ai ? 'ask' : 'hold' };
  const [stage, setStage] = useState<Stage>(start);
  const [minutes, setMinutes] = useState(limits.firstPass);
  const card = useRef<HTMLDivElement>(null);
  const moved = useRef(false);
  const level = levelOf(chosen);
  const fuller = level.sample.at(-1)!;

  // The button that was pressed is gone, so the keyboard goes on from the next one.
  useEffect(() => {
    if (moved.current) card.current?.querySelector<HTMLElement>('button, [role=slider]')?.focus({ preventScroll: true });
  }, [stage]);
  const go = (next: Stage) => { moved.current = true; setStage(next); };

  const say = (said: string) => {
    const give = said === fuller.you ? fuller.minutes : 0;
    if (give) {
      setMinutes(give);
      return go({ view: 'yes', minutes: give, line: fill(level.yes, { n: give }) });
    }
    const { turns, noes } = stage.view === 'chat' ? stage : { turns: [{ from: 'keeper', text: greeting(level, APP) } satisfies Said], noes: 0 };
    const ask = turns.some(t => t.text === said) ? undefined : asks[said];
    go({ view: 'chat', turns: [...turns, { from: 'you', text: said }, { from: 'keeper', text: ask ?? level.no }], noes: ask ? noes : noes + 1 });
  };
  const open = () => go({ view: 'open', minutes });
  const holdFor = holdSeconds(minutes, HOLD);
  const again = () => { setMinutes(limits.firstPass); go(start); };
  const no = (label: string) => <button class="no" onClick={again}>{label}</button>;
  const dial = (max: number) => <Dial value={minutes} max={max} unit={minutesUnit(minutes)} label="Minutes to open" valueText={span(minutes)} onInput={setMinutes} />;
  const replies = new Set([...quick, fuller.you]);

  return (
    <div ref={card} class="card asking" role="group" aria-label="Try the gate">
      {stage.view === 'ask' && <>
        <h3>What do you need on {APP}?</h3>
        <div class="options">{quick.map(q => <button key={q} class="pick" onClick={() => say(q)}>{q}</button>)}</div>
        {no('Not now')}
      </>}
      {stage.view === 'chat' && <>
        <p class="chat-head"><strong>{APP}</strong><span>Closed until {timeText(18 * 60)}</span></p>
        <div class="talk" role="log" aria-label="Chat">
          {stage.turns.slice(-4).map((t, i) => <p key={i} class={`bubble ${t.from}`}>{t.text}</p>)}
        </div>
        {stage.noes < limits.noes
          ? <div class="replies">{[...replies].map(q => <button key={q} class="btn" onClick={() => say(q)}>{q}</button>)}</div>
          : <p class="wait">{limits.noes} noes pause the chat for {span(level.pauseMin)}.</p>}
        {no('Leave it closed')}
      </>}
      {stage.view === 'yes' && <>
        <h3>{stage.line}</h3>
        {dial(stage.minutes)}
        <button class="btn main" onClick={open}>Open for {minutes} min</button>
        {no('Not now')}
      </>}
      {stage.view === 'hold' && <>
        <h3>How long do you need?</h3>
        {dial(limits.maxPass)}
        <HoldButton seconds={holdFor} label={`Hold for ${holdFor} seconds`} onDone={open} />
        {no('Not now')}
      </>}
      {stage.view === 'open' && <>
        <div role="status"><h3>{APP} would now be open for {span(stage.minutes)}.</h3></div>
        <button class="btn main" onClick={again}>Start over</button>
      </>}
    </div>
  );
}

function Gate() {
  const [ai, setAi] = useState(true);
  const [level, setLevel] = useState(limits.level);
  const chosen = levelOf(level);
  return (
    <div class="gate-demo">
      <div class="stack loose">
        <div class="choice" role="radiogroup" aria-label="Who decides">
          {([['An AI decides', true], ['No AI', false]] as const).map(([name, on]) => (
            <label key={name}><input type="radio" name="ai" checked={ai === on} onChange={() => setAi(on)} /><span>{name}</span></label>
          ))}
        </div>
        {ai ? <>
          <div class="row"><h3 class="grow">Strictness</h3><strong>{chosen.name}</strong></div>
          <Levels value={level} set={setLevel} />
          <p class="muted" aria-live="polite">“{greeting(chosen, APP)}”</p>
          <p class="muted small">The answers here are examples. In the app, your AI writes them.</p>
        </> : <p>Set the minutes and hold the button. The longer the pass, the longer the hold: {holdSays(HOLD)}</p>}
      </div>
      <div class="behind">
        <Card key={`${ai}-${level}`} ai={ai} level={level} />
      </div>
    </div>
  );
}

/** The closed stretches of one window, on a day that has it and follows one that has it. */
const shut = (w: Window) => stretches(minute => inWindows([{ ...w, days: WEEK }], 0, minute));

function Tile({ name, pair, word, small, children }: { name: string; pair: readonly [string, string]; word: string; small: string; children: ComponentChild }) {
  return (
    <li class="tile" style={inPair(pair)}>
      <span class="head">{name}</span>
      {children}
      <span class="word">{word}</span>
      <small>{small}</small>
    </li>
  );
}

function Rules() {
  const [windows, set] = useState<Window[]>([WORK_HOURS]);
  const now = clockAt().minute;
  const work = windows[0]!;
  const night: Window = { days: WEEK, start: 1320, end: 420 };
  const range = (w: Window) => `Closed ${timeText(w.start)} to ${timeText(w.end)}`;
  return (
    <>
      <div class="box scale"><HoursScale windows={windows} except={false} edit={(index, patch) => set(list => list.map((w, i) => (i === index ? { ...w, ...patch } : w)))} /></div>
      <ul class="tiles three">
        <Tile name="Work" pair={green} word={range(work)} small={dayText(work.days)}><Strip shut={shut(work)} now={now} /></Tile>
        <Tile name="Videos" pair={amber} word="30 min a day" small="12 used"><Segments used={12} total={30} /></Tile>
        <Tile name="Night" pair={blue} word={range(night)} small={dayText(night.days)}><Strip shut={shut(night)} now={now} /></Tile>
      </ul>
    </>
  );
}

function Focus() {
  const [minutes, setMinutes] = useState(25);
  return (
    <>
      <Dial value={minutes} min={limits.focusFrom} max={limits.focusTo} scale={limits.focusTo} step={limits.focusStep} unit="minutes" label="Focus length" valueText={span(minutes)} onInput={setMinutes} />
      <p>Done at {timeText(clockAt(Date.now() + minutes * MIN).minute)}</p>
    </>
  );
}

const quarters = { 26: 200, 34: 320, 38: 260, 44: 780, 46: 420, 52: 220, 56: 120 };
const week = Object.entries({ Thu: 52, Fri: 71, Sat: 104, Sun: 63, Mon: 80, Tue: 48, Wed: 37 }).map(([name, minutes]) => ({ name, minutes }));

function Today() {
  return (
    <ul class="tiles three">
      <li class="tile arc-tile" style={inPair(pink)}>
        <span class="head">Today</span>
        <MinuteArc used={37} total={90} />
        <p class="minutes">37</p>
        <p class="of">of 90 minutes</p>
      </li>
      <li class="tile" style={inPair(dayPair)}>
        <span class="head">Your day</span>
        <DayCurve quarters={quarters} minute={15 * 60} label="Use through the day, busiest before noon" />
        <span class="word">Quiet since {timeText(14 * 60)}</span>
      </li>
      <li class="tile" style={inPair(weekPair)}>
        <span class="head">This week</span>
        <Week days={week} goal={90} />
        <span class="word">65 min</span>
        <small>on a usual day</small>
      </li>
    </ul>
  );
}

const islands: Record<string, () => ComponentChild> = { gate: Gate, rules: Rules, focus: Focus, today: Today };
for (const [id, Island] of Object.entries(islands)) render(<Island />, document.getElementById(id)!);
