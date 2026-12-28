import { render, type ComponentChild } from 'preact';
import { useEffect, useRef, useState } from 'preact/hooks';
import { fill, personas, snoozeMinutes } from '../extension/src/keeper';
import { Case, Hang, Measure, Tape } from '../extension/src/ui/tape';
import { countdown, span } from '../extension/src/words';

const GOOD = 'Sam asked about dinner, 10 min to reply';
/** What a weak reason gets. The third no pauses the chat, as in the app. */
const weak = [
  { you: 'just checking', keeper: 'Not now. Tell me the one thing you want to do there.' },
  { you: 'come on, five minutes', keeper: 'Five minutes of what?' },
  { you: 'just bored', keeper: 'Not now. That was three times no.' },
];

function Ask() {
  const [id, setId] = useState('curious');
  const [noes, setNoes] = useState(1);
  const [passed, setPassed] = useState(false);
  const voice = personas.find(p => p.id === id)!;
  const paused = noes === weak.length;
  const restart = () => { setNoes(1); setPassed(false); };
  return <>
    <div class="asker">
      <Case of={`voice-${id}`} />
      <div aria-live="polite">
        <p class="voice">{fill(voice.greet, { app: 'Instagram' })}</p>
        <p class="muted">{voice.name}. {voice.about}</p>
      </div>
    </div>
    <div class="exchange">
      <div class="thread" aria-live="polite">
        {(passed ? weak.slice(noes - 1, noes) : weak.slice(0, noes)).map(turn => <>
          <p class="say you">{turn.you}</p>
          <p class="say">{turn.keeper}</p>
        </>)}
        {passed && <>
          <p class="say you">{GOOD}</p>
          <p class="say">Fair point, that is clear. Ten minutes to answer Sam.</p>
          <div class="pass"><Measure value={10} className="big" /><Tape value={10} max={10} height={32} labels label="A pass of 10 minutes" /></div>
        </>}
        {paused && <p class="stop pause">Paused. You can ask again in 2 min.</p>}
      </div>
      <div class="answers">
        {passed || paused ? <button class="btn" onClick={restart}>Start over</button> : <>
          <button class="btn main" onClick={() => setPassed(true)}>{GOOD}</button>
          <button class="btn" onClick={() => setNoes(noes + 1)}>{weak[noes]!.you}</button>
        </>}
      </div>
      <p class="muted small">Pick a reply. The answers here are examples. In the app, your AI writes them.</p>
    </div>
    <div class="personas" role="radiogroup" aria-label="Voice of the Gatekeeper">
      {personas.map(p => (
        <label key={p.id}>
          <input type="radio" name="voice" checked={p.id === id} onChange={() => setId(p.id)} />
          <Case of={`voice-${p.id}`} /><strong>{p.name}</strong>
        </label>
      ))}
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
  // Short holds would hardly show on a tape of an hour, so it grows with what is pulled out.
  const max = [10, 30].find(m => minutes < m) ?? 60;
  return <>
    <Measure value={minutes} className="huge" />
    <Tape value={minutes} max={max} labels housed label={`${span(minutes)} pulled out`} />
    <div class="snooze">
      <button class="btn main"
        onPointerDown={e => e.button === 0 && down()} onPointerUp={up} onPointerLeave={up} onPointerCancel={up} onBlur={up}
        onContextMenu={e => e.preventDefault()}
        onKeyDown={e => { if (e.key === ' ' || e.key === 'Enter') { e.preventDefault(); down(); } }} onKeyUp={up}
      ><i style={{ transform: `scaleX(${Math.min(1, (held ?? 0) / 5)})` }} /><span>{!holding ? 'Hold to open' : minutes ? `Let go to open for ${span(minutes)}` : 'Keep holding'}</span></button>
      <p class="muted" role="status">{opened === null ? '' : opened ? `The feed would now be open for ${span(opened)}.` : 'Too short. The feed stays closed.'}</p>
    </div>
  </>;
}

const days: [name: string, minutes: number][] = [['Mon', 41], ['Tue', 97], ['Wed', 63], ['Thu', 120], ['Fri', 55], ['Sat', 78], ['Sun', 52]];
const Week = () => (
  <div class="week">
    {days.map(([name, minutes]) => (
      <div class="day" key={name}>
        <Hang value={minutes} max={138} goal={90} label={`${name}, ${span(minutes)}`} />
        <span class="num">{minutes}</span><span>{name}</span>
      </div>
    ))}
  </div>
);

function Spent() {
  const [seconds, setSeconds] = useState(0);
  useEffect(() => {
    const timer = setInterval(() => document.visibilityState === 'visible' && setSeconds(s => s + 1), 1000);
    return () => clearInterval(timer);
  }, []);
  const minutes = seconds / 60;
  return <>
    <p class="num clock" role="timer" aria-label="Time on this page">{countdown(seconds * 1000)}</p>
    <Tape value={minutes} max={[5, 15, 30, 60].find(m => minutes < m) ?? 180} labels housed label="Time on this page" />
  </>;
}

const islands: Record<string, () => ComponentChild> = { ask: Ask, hold: Hold, week: Week, spent: Spent };
for (const [id, Island] of Object.entries(islands)) render(<Island />, document.getElementById(id)!);
