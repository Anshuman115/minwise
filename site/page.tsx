import { render, type ComponentChild } from 'preact';
import { useEffect, useRef, useState } from 'preact/hooks';
import { MIN, clockAt, type Window } from '../extension/src/engine';
import { fill, holdSeconds, levelOf, levels, personaOf, personas, quick } from '../extension/src/keeper';
import { pairs } from '../extension/src/tokens';
import { HoldButton } from '../extension/src/ui/hold';
import { HoursScale } from '../extension/src/ui/hours-scale';
import { DayCurve, Dial, MinuteArc, Segments, Strip, Week } from '../extension/src/ui/instruments';
import { dayText, span, timeText } from '../extension/src/words';

const APP = 'Instagram';
const colour = ([accent, glow]: readonly [string, string]) => ({ '--accent': accent, '--glow': glow });
const [pink, , amber, blue, green] = pairs;

/** Minutes the example answers give each quick reply, from the easiest level to the strictest. 0 is a no. */
const granted: Record<string, number[]> = {
  'Reply to a message': [10, 10, 5, 0, 0],
  'Look something up': [10, 5, 5, 0, 0],
  'Just bored': [10, 3, 0, 0, 0],
};

type Said = { from: 'keeper' | 'you'; text: string };
type Stage = { view: 'ask' } | { view: 'chat'; turns: Said[]; noes: number } | { view: 'yes'; minutes: number; line: string } | { view: 'hold' } | { view: 'open'; minutes: number };

/** The gate card, answered by examples instead of a model. */
function Card({ ai, level, voice }: { ai: boolean; level: number; voice: string }) {
  const start: Stage = { view: ai ? 'ask' : 'hold' };
  const [stage, setStage] = useState<Stage>(start);
  const [minutes, setMinutes] = useState(5);
  const card = useRef<HTMLDivElement>(null);
  const moved = useRef(false);
  const persona = personaOf(voice);

  // The button that was pressed is gone, so the keyboard goes on from the next one.
  useEffect(() => {
    if (moved.current) card.current?.querySelector<HTMLElement>('button, [role=slider]')?.focus({ preventScroll: true });
  }, [stage]);
  const go = (next: Stage) => { moved.current = true; setStage(next); };

  const say = (said: string) => {
    const specific = levelOf(level).sample.at(-1)!;
    const give = said === specific.you ? specific.minutes : granted[said]![level - 1]!;
    if (give) {
      setMinutes(give);
      return go({ view: 'yes', minutes: give, line: fill(persona.yes, { n: give }) });
    }
    const before: Said[] = stage.view === 'chat' ? stage.turns : [{ from: 'keeper', text: fill(persona.greet, { app: APP }) }];
    go({ view: 'chat', turns: [...before, { from: 'you', text: said }, { from: 'keeper', text: persona.no }], noes: stage.view === 'chat' ? stage.noes + 1 : 1 });
  };
  const open = () => go({ view: 'open', minutes });
  const again = () => { setMinutes(5); go(start); };
  const no = (label: string) => <button class="no" onClick={again}>{label}</button>;
  const dial = (max: number) => <Dial value={minutes} max={max} unit={minutes === 1 ? 'minute' : 'minutes'} label="Minutes to open" valueText={span(minutes)} onInput={setMinutes} />;
  const extra = levelOf(level).sample.at(-1)!;
  // The two strict levels say no to every quick reply, so they also offer the fuller reason that gets through.
  const replies = level > 3 ? [...quick, extra.you] : quick;

  return (
    <div ref={card} class={`card view-${stage.view}`} role="group" aria-label="Try the gate">
      {stage.view === 'ask' && <>
        <h3>What do you need on {APP}?</h3>
        {quick.map(q => <button key={q} class="pick" onClick={() => say(q)}>{q}</button>)}
        {no('Not now')}
      </>}
      {stage.view === 'chat' && <>
        <p class="chat-name"><strong>{APP}</strong><span>Closed until {timeText(18 * 60)}</span></p>
        <div class="talk" role="log" aria-label="Chat">
          {stage.turns.slice(-4).map((t, i) => <p key={i} class={`bubble ${t.from}`}>{t.text}</p>)}
        </div>
        {stage.noes < 3
          ? <div class="replies">{replies.map(q => <button key={q} class="btn" onClick={() => say(q)}>{q}</button>)}</div>
          : <p class="wait">Three noes pause the chat for {span(levelOf(level).pauseMin)}.</p>}
        {no('Leave it closed')}
      </>}
      {stage.view === 'yes' && <>
        <h3>{stage.line}</h3>
        {dial(stage.minutes)}
        <button class="btn main go" onClick={open}>Open for {minutes} min</button>
        {no('Not now')}
      </>}
      {stage.view === 'hold' && <>
        <h3>How long do you need?</h3>
        {dial(60)}
        <HoldButton seconds={holdSeconds(minutes)} label={`Hold for ${holdSeconds(minutes)} seconds`} onDone={open} />
        {no('Not now')}
      </>}
      {stage.view === 'open' && <>
        <div role="status"><h3>{APP} would now be open for {span(stage.minutes)}.</h3></div>
        <button class="btn main go" onClick={again}>Start over</button>
      </>}
    </div>
  );
}

function Gate() {
  const [ai, setAi] = useState(true);
  const [level, setLevel] = useState(3);
  const [voice, setVoice] = useState('calm');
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
          <div class="levels" role="radiogroup" aria-label="Strictness">
            {levels.map(l => <label key={l.level}><input type="radio" name="level" aria-label={l.name} checked={l.level === level} onChange={() => setLevel(l.level)} /><span><i style={{ height: `${10 + l.level * 7}px` }} /></span></label>)}
          </div>
          <h3>Voice</h3>
          <div class="voices" role="radiogroup" aria-label="Voice">
            {personas.map(p => <label key={p.id}><input type="radio" name="voice" checked={p.id === voice} onChange={() => setVoice(p.id)} /><span>{p.name}</span></label>)}
          </div>
          <p class="muted" aria-live="polite">“{fill(personaOf(voice).greet, { app: APP })}”</p>
          <p class="muted small">The answers here are examples. In the app, your AI writes them.</p>
        </> : <p>Set the minutes and hold the button. The longer the pass, the longer the hold.</p>}
      </div>
      <div class="behind">
        <Card key={`${ai}-${level}-${voice}`} ai={ai} level={level} voice={voice} />
      </div>
    </div>
  );
}

const all = [0, 1, 2, 3, 4, 5, 6];
/** The closed stretches of one window on a day from midnight to midnight. */
const shut = ({ start, end }: Window): [number, number][] => (start < end ? [[start, end]] : [[0, end], [start, 1440]]);

function Tile({ name, pair, word, small, children }: { name: string; pair: readonly [string, string]; word: string; small: string; children: ComponentChild }) {
  return (
    <li class="tile" style={colour(pair)}>
      <span class="head">{name}</span>
      {children}
      <span class="word">{word}</span>
      <small>{small}</small>
    </li>
  );
}

function Rules() {
  const [windows, set] = useState<Window[]>([{ days: [1, 2, 3, 4, 5], start: 540, end: 1080 }]);
  const now = clockAt().minute;
  const work = windows[0]!;
  const night: Window = { days: all, start: 1320, end: 420 };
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
      <Dial value={minutes} min={5} max={120} scale={120} step={5} unit="minutes" label="Focus length" valueText={span(minutes)} onInput={setMinutes} />
      <p>Done at {timeText(clockAt(Date.now() + minutes * MIN).minute)}</p>
    </>
  );
}

const quarters = { 26: 200, 34: 320, 38: 260, 44: 780, 46: 420, 52: 220, 56: 120 };
const week = Object.entries({ Thu: 52, Fri: 71, Sat: 104, Sun: 63, Mon: 80, Tue: 48, Wed: 37 }).map(([name, minutes]) => ({ name, minutes }));

/** Sample figures. */
function Today() {
  return (
    <ul class="tiles three">
      <li class="tile arc-tile" style={colour(pink)}>
        <span class="head">Today</span>
        <MinuteArc used={37} total={90} />
        <p class="minutes">37</p>
        <p class="of">of 90 minutes</p>
      </li>
      <li class="tile" style={colour(['#8fe0dc', '#2f7f83'])}>
        <span class="head">Your day</span>
        <DayCurve quarters={quarters} minute={15 * 60} ticks={[6, 12, 18].map(h => ({ minute: h * 60, text: timeText(h * 60) }))} label="Use through the day, busiest before noon" />
        <span class="word">Quiet since {timeText(14 * 60)}</span>
      </li>
      <li class="tile" style={colour(['#9cc4f5', '#3b5c86'])}>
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
