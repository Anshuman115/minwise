import { useEffect, useRef, useState } from 'preact/hooks';
import { givePass, passesToday, refuse, turnBack } from '../actions';
import { clockAt, MIN, phaseAt } from '../engine';
import { answerOnline, failure, greeting, levelOf, quick, snoozeMinutes, usesAi, withNote, type Reply, type Turn } from '../keeper';
import { gateSite, TURNED_BACK } from '../messages';
import { readKey } from '../secret';
import { change } from '../store';
import { countdown, reason, span, timeText } from '../words';
import { data, Fav, Icon, mount, now, opening, site, Spinner, statusOf, tall } from './kit';
import { Air, Digits } from './horizon';
import { focusLight, NIGHT, passLight, PAUSED } from './sky';

const target = gateSite();
/** A site can see this page's address and put it in a frame of its own. It only opens on the site it is about. */
const framer = location.ancestorOrigins[0];

/** Opens without a reason, for as long as the button was held. */
function useHold() {
  const since = useRef(0);
  const [held, setHeld] = useState<number | null>(null);
  const seconds = () => (performance.now() - since.current) / 1000;
  const down = () => {
    if (since.current) return;
    since.current = performance.now();
    setHeld(0);
  };
  const up = () => {
    if (!since.current) return;
    const minutes = snoozeMinutes(seconds());
    since.current = 0;
    setHeld(null);
    if (minutes) void givePass(target, minutes);
  };
  const holding = held !== null;
  useEffect(() => {
    if (!holding) return;
    const timer = setInterval(() => setHeld(seconds()), 100);
    return () => clearInterval(timer);
  }, [holding]);
  return {
    held, minutes: snoozeMinutes(held ?? 0),
    button: {
      onPointerDown: (e: PointerEvent) => e.button === 0 && down(), onPointerUp: up, onPointerLeave: up, onPointerCancel: up, onBlur: up,
      onContextMenu: (e: Event) => e.preventDefault(),
      onKeyDown: (e: KeyboardEvent) => (e.key === ' ' || e.key === 'Enter') && down(), onKeyUp: up,
    },
  };
}

function Gate() {
  const { keeper, live, log, rules, prefs } = data.value;
  const title = site(target)?.title ?? 'This site';
  const v = statusOf(target);
  const [chat] = useState(() => crypto.randomUUID());
  const [turns, setTurns] = useState<Turn[]>(() => [{ from: 'keeper', text: greeting(keeper, title), action: 'ask', minutes: 0 }]);
  const [busy, setBusy] = useState(false);
  const [text, setText] = useState('');
  const [problem, setProblem] = useState('');
  const [offer, setOffer] = useState<Reply | null>(null);
  const [minutes, setMinutes] = useState(0);
  const [line] = useState(() => (prefs.showLines && prefs.lines[Math.floor(Math.random() * prefs.lines.length)]) || '');
  const hold = useHold();
  const talk = useRef<HTMLDivElement>(null);
  const field = useRef<HTMLInputElement>(null);

  const holdUntil = live.holds[target] ?? 0;
  const held = holdUntil > now.value;
  const ai = usesAi(keeper);
  const session = v.why === 'session' ? live.session : null;
  const opens = opening(target);

  useEffect(() => field.current?.focus(), [held]);
  useEffect(() => talk.current?.scrollTo({ top: talk.current.scrollHeight }), [turns, busy, offer, problem]);

  const send = async (said: string) => {
    const mine = said.trim();
    if (!mine || busy) return;
    setText('');
    setProblem('');
    await ask([...turns, { from: 'you', text: mine }]);
    field.current?.focus();
  };

  /** Also tries again after a failure, which stays in view until there is an answer. */
  const ask = async (next: Turn[]) => {
    setTurns(next);
    setBusy(true);
    setOffer(null);
    let reply: Reply;
    try {
      reply = await answerOnline(keeper, await readKey(), chat, next, {
        app: title, because: reason(v, rules, title), passesToday: passesToday(log), at: new Date(),
      });
    } catch (error) {
      return setProblem(failure(error));
    } finally {
      setBusy(false);
    }
    setProblem('');
    setTurns([...next, { from: 'keeper', text: reply.say, action: reply.action, minutes: reply.minutes }]);
    const { remember } = reply;
    if (remember) await change('keeper', k => withNote(k, remember));
    if (reply.action === 'pass') {
      setOffer(reply);
      setMinutes(reply.minutes);
    } else if (reply.action === 'hold') {
      await refuse(target, levelOf(keeper.level).pauseMin, next.at(-1)!.text);
    }
  };

  const open = () => void givePass(target, minutes, turns.find(t => t.from === 'you')?.text);
  const leave = async () => {
    await turnBack(target);
    parent.postMessage(TURNED_BACK, '*');
  };

  const here = site(target)!;
  const reading = session ? { text: countdown(phaseAt(session, now.value).leftMs), under: 'left in this round', long: true }
    : held ? { text: countdown(holdUntil - Date.now()), under: 'until you can go on', long: true }
    : offer ? { text: minutes, under: `min, until ${timeText(clockAt(now.value + minutes * MIN).minute)}` }
    : hold.held !== null ? { text: hold.minutes, under: hold.minutes ? 'min' : 'min, keep holding' }
    : null;
  const light = session ? focusLight(phaseAt(session, now.value).leftMs / MIN / session.focusMin)
    : held ? PAUSED
    : offer ? passLight(minutes, offer.minutes)
    // Before the first minute is earned the light is already coming up.
    : hold.held !== null ? passLight(Math.max(hold.minutes, hold.held / 5))
    : NIGHT;
  return (
    <div class="gatepage">
      <Air horizon={Math.round(Math.max(tall.value < 560 ? 216 : 292, Math.min(396, tall.value * .45)))} light={light} reach={620} sun={8} below={tall.value < 560 ? 44 : 64}
        dial={!!offer && !held && !session && offer.minutes > 1 && { value: minutes, min: 1, max: offer.minutes, label: 'Minutes to open', onInput: setMinutes }}>
        <Fav of={here} size={48} />
        <h1>{reason(v, rules, title)}</h1>
        {!session && <p class="muted small">{opens ? `Opens ${opens}.` : 'Stays closed until you change the rule.'}</p>}
        {reading && (
          <div class="set">
            {offer && !held && <button class="round" aria-label="One minute less" disabled={minutes <= 1} onClick={() => setMinutes(minutes - 1)}><Icon name="less" /></button>}
            <p class={`reading ${reading.long ? 'long' : ''}`} role={reading.long ? 'timer' : undefined}><Digits text={reading.text} /><span>{reading.under}</span></p>
            {offer && !held && <button class="round" aria-label="One minute more" disabled={minutes >= offer.minutes} onClick={() => setMinutes(minutes + 1)}><Icon name="add" /></button>}
          </div>
        )}
      </Air>
      {ai && !session ? (
        <div class="talk" ref={talk} role="log" aria-label={`Chat with ${keeper.name}`}>
          {turns.map((t, i) => <p key={i} class={`${t.from}${turns.some((later, j) => j > i && later.from === 'keeper') ? ' before' : ''}`}>{t.text}</p>)}
          {busy && !problem && <p class="keeper" aria-label={`${keeper.name} is writing`}><span class="dots"><i /><i /><i /></span></p>}
          {problem && (
            <div class="notice bad row wrap" role="alert"><span class="grow">{problem} Nothing opens without an answer.</span>
              <button class="btn" disabled={busy} onClick={() => void ask(turns)}>{busy ? <><Spinner />Trying again</> : 'Try again'}</button></div>
          )}
          {held && <p class="muted">A short pause after three times no. Then you can go on.</p>}
        </div>
      ) : <div class="talk">{!session && line && <blockquote class="keeper">{line}</blockquote>}</div>}
      <footer class="gate-controls">
        {!session && !ai && (
          <>
            <button class="btn main hold" aria-describedby="hold-hint" {...hold.button}><i style={{ transform: `scaleX(${Math.min(1, (hold.held ?? 0) / 5)})` }} /><span>{hold.held === null ? 'Hold to open' : hold.minutes ? `Let go to open for ${span(hold.minutes)}` : 'Keep holding'}</span></button>
            <p class="muted small" id="hold-hint">The longer you hold, the longer it opens. From 1 min to 1 h.</p>
          </>
        )}
        {!session && ai && !held && (
          <>
            {turns.length === 1 && !busy && <div class="quick">{quick.map(q => <button key={q} class="btn" onClick={() => send(q)}>{q}</button>)}</div>}
            <form class="ask" onSubmit={e => { e.preventDefault(); void send(text); }}>
              <input ref={field} type="text" value={text} maxLength={300} aria-label="What do you need?" placeholder={offer ? 'Ask for something else' : 'What do you need, and for how long?'} onInput={e => setText(e.currentTarget.value)} />
              <button class="btn icon" aria-label="Send" disabled={!text.trim() || busy}><Icon name="up" /></button>
            </form>
            {offer && <button class="btn main" onClick={open}>Open for {span(minutes)}</button>}
          </>
        )}
        <button class={session ? 'btn main' : 'btn plain'} onClick={leave}>{session ? 'Back to focus' : 'Not now'}</button>
      </footer>
    </div>
  );
}

await mount(() => framer && site(target)?.hosts.includes(new URL(framer).hostname) && <Gate />);
