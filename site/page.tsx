import { render, type ComponentChild } from 'preact';
import { useEffect, useRef, useState } from 'preact/hooks';
import type { Window } from '../extension/src/engine';
import { fill, levelOf, levels, personaOf, personas, snoozeMinutes } from '../extension/src/keeper';
import { Air, Digits, Week } from '../extension/src/ui/horizon';
import { HoursScale } from '../extension/src/ui/hours-scale';
import { focusLight, levelLight, NIGHT, passLight, PAUSED, sky } from '../extension/src/ui/sky';
import { countdown, span } from '../extension/src/words';

const GOOD = 'Sam asked about dinner, 10 min to reply';
/** What a weak reason gets. The third no pauses the chat, as in the app. */
const weak = [
  { you: 'just checking', keeper: 'Not now. Tell me the one thing you want to do there.' },
  { you: 'come on, five minutes', keeper: 'Five minutes of what?' },
  { you: 'just bored', keeper: 'Not now. That was three times no.' },
];

const Reading = ({ text, under }: { text: string | number; under: string }) => <p class="reading"><Digits text={text} /><span>{under}</span></p>;

/** Its light comes up behind the app. The words above it decide where the horizon is. */
function dawn() {
  const copy = document.querySelector<HTMLElement>('.copy')!;
  const shape = () => ({ horizon: copy.offsetHeight + 70, reach: 1100, sun: 7 });
  const view = sky(document.querySelector<HTMLCanvasElement>('.hero > canvas')!, shape());
  new ResizeObserver(() => view.shape(shape())).observe(copy);
  view.set({ at: .5, power: .9 });
}

function Ask() {
  const [noes, setNoes] = useState(1);
  const [minutes, setMinutes] = useState(0);
  const paused = noes === weak.length;
  const restart = () => { setNoes(1); setMinutes(0); };
  return <>
    <Air horizon={236} reach={520} sun={8} below={64} light={minutes ? passLight(minutes, 10) : paused ? PAUSED : NIGHT}
      dial={minutes > 0 && { value: minutes, min: 1, max: 10, label: 'Minutes to open', onInput: setMinutes }}>
      <h3>Instagram feeds are closed right now.</h3>
      {minutes > 0 ? <Reading text={minutes} under="min. Drag the sun." /> : paused && <Reading text="2" under="min until you can go on" />}
    </Air>
    <div class="exchange" aria-live="polite">
      {(minutes ? weak.slice(noes - 1, noes) : weak.slice(0, noes)).map((turn, i, all) => <>
        <p class="you">{turn.you}</p>
        <p class={`keeper ${minutes || i < all.length - 1 ? 'before' : ''}`}>{turn.keeper}</p>
      </>)}
      {minutes > 0 && <><p class="you">{GOOD}</p><p class="keeper">That is clear. Ten minutes to answer Sam.</p></>}
    </div>
    <div class="answers">
      {minutes || paused ? <button class="btn" onClick={restart}>Start over</button> : <>
        <button class="btn main" onClick={() => setMinutes(10)}>{GOOD}</button>
        <button class="btn" onClick={() => setNoes(noes + 1)}>{weak[noes]!.you}</button>
      </>}
      <p class="muted small">Pick a reply. These answers are examples. In the app, your AI writes them.</p>
    </div>
  </>;
}

function Hold() {
  const since = useRef(0);
  const [held, setHeld] = useState<number | null>(null);
  const [opened, setOpened] = useState<number | null>(null);
  const seconds = () => (performance.now() - since.current) / 1000;
  const holding = held !== null;
  const down = () => {
    if (since.current) return;
    since.current = performance.now();
    setHeld(0);
    setOpened(null);
  };
  const up = () => {
    if (!since.current) return;
    setOpened(snoozeMinutes(seconds()));
    since.current = 0;
    setHeld(null);
  };
  useEffect(() => {
    if (!holding) return;
    const timer = setInterval(() => setHeld(seconds()), 100);
    return () => clearInterval(timer);
  }, [holding]);
  const minutes = holding ? snoozeMinutes(held) : opened ?? 0;
  return <>
    <Air horizon={236} reach={520} sun={8} below={64} light={passLight(holding ? Math.max(minutes, held / 5) : minutes)}>
      <h3>No AI? Hold the button</h3>
      {(holding || opened !== null) && <Reading text={minutes} under={minutes ? 'min' : holding ? 'min, keep holding' : 'min, the feed stays closed'} />}
    </Air>
    <p class="keeper">What did you come here for?</p>
    <div class="answers">
      <button class="btn main hold"
        onPointerDown={e => e.button === 0 && down()} onPointerUp={up} onPointerLeave={up} onPointerCancel={up} onBlur={up}
        onContextMenu={e => e.preventDefault()}
        onKeyDown={e => { if (e.key === ' ' || e.key === 'Enter') { e.preventDefault(); down(); } }} onKeyUp={up}
      ><i style={{ transform: `scaleX(${Math.min(1, (held ?? 0) / 5)})` }} /><span>{!holding ? 'Hold to open' : minutes ? `Let go to open for ${span(minutes)}` : 'Keep holding'}</span></button>
      <p class="muted small" role="status">{opened ? `The feed would now be open for ${span(opened)}.` : 'Five seconds opens a feed for one minute. Hold longer for more, up to an hour.'}</p>
    </div>
  </>;
}

function Keeper() {
  const [id, setId] = useState('calm');
  const [strict, setStrict] = useState(3);
  const voice = personaOf(id), level = levelOf(strict);
  return <>
    <Air horizon={230} light={levelLight(strict)}><p class="greeting" aria-live="polite">{fill(voice.greet, { app: 'YouTube' })}</p></Air>
    <div class="cols">
      <div>
        <div class="row"><h3 class="grow">How strict</h3><p>{level.name}. “{level.says}”</p></div>
        <input type="range" min="1" max={levels.length} value={strict} aria-label="How strict" aria-valuetext={level.name}
          style={{ '--part': (strict - 1) / (levels.length - 1) }} onInput={e => setStrict(e.currentTarget.valueAsNumber)} />
        <div class="ends" aria-hidden="true"><span>{levels[0]!.name}</span><span>{levels.at(-1)!.name}</span></div>
        <p class="muted small">Three noes within 10 minutes pause the chat for {span(level.pauseMin)}. There is no daily number of passes.</p>
      </div>
      <div>
        <div class="row"><h3 class="grow">How it talks</h3><p class="muted small">{voice.about}</p></div>
        <div class="voices" role="radiogroup" aria-label="How it talks">
          {personas.map(p => <label key={p.id}><input type="radio" name="voice" checked={p.id === id} onChange={() => setId(p.id)} /><span>{p.name}</span></label>)}
        </div>
      </div>
    </div>
  </>;
}

function Hours() {
  const [windows, set] = useState<Window[]>([{ days: [0, 1, 2, 3, 4, 5, 6], start: 540, end: 1080 }]);
  return <HoursScale windows={windows} except={false} edit={(index, patch) => set(all => all.map((w, i) => (i === index ? { ...w, ...patch } : w)))} />;
}

function Focus() {
  const [minutes, setMinutes] = useState(25);
  return (
    <Air horizon={196} reach={300} sun={8} below={104} light={focusLight(minutes / 120)}
      dial={{ value: minutes, min: 5, max: 120, step: 5, label: 'Length of a round', onInput: setMinutes }}>
      <Reading text={minutes} under="min" />
    </Air>
  );
}

const days = Object.entries({ Mon: 41, Tue: 97, Wed: 63, Thu: 120, Fri: 55, Sat: 78, Sun: 52 }).map(([name, minutes]) => ({ name, minutes }));

/** The sun has gone down after this long. */
const EVENING_MIN = 10;

function Spent() {
  const [seconds, setSeconds] = useState(0);
  useEffect(() => {
    const timer = setInterval(() => document.visibilityState === 'visible' && setSeconds(s => s + 1), 1000);
    return () => clearInterval(timer);
  }, []);
  const left = Math.max(0, 1 - seconds / 60 / EVENING_MIN);
  return (
    <Air horizon={400} sun={7} below={40} light={left ? { at: left, power: .2 + .6 * left } : NIGHT}>
      <h2>This page has an end</h2>
      <p class="reading long" role="timer" aria-label="Time on this page"><Digits text={countdown(seconds * 1000)} /><span>on this page. The sun sets after {EVENING_MIN} minutes.</span></p>
    </Air>
  );
}

const islands: Record<string, () => ComponentChild> = { ask: Ask, hold: Hold, keeper: Keeper, hours: Hours, week: () => <Week days={days} goal={90} />, focus: Focus, spent: Spent };
for (const [id, Island] of Object.entries(islands)) render(<Island />, document.getElementById(id)!);
dawn();
