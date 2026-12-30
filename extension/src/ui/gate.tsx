import { useEffect, useRef, useState } from 'preact/hooks';
import { givePass, passesToday, refuse, turnBack } from '../actions';
import { phaseAt } from '../engine';
import { answerOnline, failure, greeting, levelOf, personaOf, quick, snoozeMinutes, usesAi, withNote, type Reply, type Turn } from '../keeper';
import { gateSite, TURNED_BACK } from '../messages';
import { readKey } from '../secret';
import { change } from '../store';
import { countdown, reason, span } from '../words';
import { data, Icon, mount, now, opening, site, Spinner, statusOf } from './kit';
import { Case, Pull } from './tape';

const target = gateSite();
/** A site can see this page's address and put it in a frame of its own. It only opens on the site it is about. */
const framer = location.ancestorOrigins[0];

/** Opens without a reason, for as long as the button was held. */
function Snooze() {
  const { showLines, lines } = data.value.prefs;
  const [line] = useState(() => (showLines && lines[Math.floor(Math.random() * lines.length)]) || '');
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
  const minutes = snoozeMinutes(held ?? 0);
  return (
    <div class="snooze">
      {line && <blockquote>{line}</blockquote>}
      <button
        class="btn main" aria-describedby="snooze-hint"
        onPointerDown={e => e.button === 0 && down()} onPointerUp={up} onPointerLeave={up} onPointerCancel={up} onBlur={up}
        onContextMenu={e => e.preventDefault()}
        onKeyDown={e => (e.key === ' ' || e.key === 'Enter') && down()} onKeyUp={up}
      ><i style={{ transform: `scaleX(${Math.min(1, (held ?? 0) / 5)})` }} /><span>{!holding ? 'Hold to open' : minutes ? `Let go to open for ${span(minutes)}` : 'Keep holding'}</span></button>
      <p class="muted small" id="snooze-hint">The longer you hold, the longer it opens. From 1 min to 1 h.</p>
    </div>
  );
}

function Gate() {
  const { keeper, live, log, rules } = data.value;
  const title = site(target)?.title ?? 'This site';
  const v = statusOf(target);
  const [chat] = useState(() => crypto.randomUUID());
  const [turns, setTurns] = useState<Turn[]>(() => [{ from: 'keeper', text: greeting(keeper, title), action: 'ask', minutes: 0 }]);
  const [busy, setBusy] = useState(false);
  const [text, setText] = useState('');
  const [problem, setProblem] = useState('');
  const [offer, setOffer] = useState<Reply | null>(null);
  const [minutes, setMinutes] = useState(0);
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

  return (
    <div class="gatepage">
      <header class="gatehead graphite">
        <div class="tight">
          <h1>{reason(v, rules, title)}</h1>
          {!session && <p class="muted">{opens ? `Opens ${opens}.` : 'Stays closed until you change the rule.'}</p>}
        </div>
        <Case of={`voice-${personaOf(keeper.persona).id}`} priority />
      </header>
      {session ? (
        <div class="gate-clock stack">
          <p class="num stop" role="timer">{countdown(phaseAt(session, now.value).leftMs)}</p>
          <p class="muted">Left in this round.</p>
        </div>
      ) : !ai ? <Snooze /> : (
        <div class="talk" ref={talk} role="log" aria-label={`Chat with ${keeper.name}`}>
          {turns.map((t, i) => <p key={i} class={`say ${t.from}`}>{t.text}</p>)}
          {busy && !problem && <p class="say" aria-label={`${keeper.name} is writing`}><span class="dots"><i /><i /><i /></span></p>}
          {problem && (
            <div class="notice row wrap" role="alert"><span class="grow">{problem} Nothing opens without an answer.</span>
              <button class="btn" disabled={busy} onClick={() => void ask(turns)}>{busy ? <><Spinner />Trying again</> : 'Try again'}</button></div>
          )}
          {offer && !held && (
            <div class="offer graphite">
              <Pull label="Minutes to open" value={minutes} max={offer.minutes} onInput={setMinutes} />
              <button class="btn main" onClick={open}>Open for {span(minutes)}</button>
            </div>
          )}
          {held && (
            <div class="hold">
              <Case of="side-locked" />
              <div><span class="num big" role="timer">{countdown(holdUntil - Date.now())}</span><p>A short pause after three times no. Then you can go on.</p></div>
            </div>
          )}
        </div>
      )}
      <footer class="gate-controls stack">
        {!session && ai && !held && (
          <>
            {turns.length === 1 && <div class="quick">{quick.map(q => <button key={q} class="btn" onClick={() => send(q)}>{q}</button>)}</div>}
            <form class="ask" onSubmit={e => { e.preventDefault(); void send(text); }}>
              <input ref={field} type="text" value={text} maxLength={300} aria-label="What do you need?" placeholder={offer ? 'Ask for something else' : 'What do you need, and for how long?'} onInput={e => setText(e.currentTarget.value)} />
              <button class={`btn icon ${offer ? '' : 'main'}`} aria-label="Send" disabled={!text.trim() || busy}><Icon name="up" /></button>
            </form>
          </>
        )}
        <div class="gatefoot">
          <button class="btn" onClick={leave}>{session ? 'Back to focus' : 'Not now'}</button>
        </div>
      </footer>
    </div>
  );
}

await mount(() => framer && site(target)?.hosts.includes(new URL(framer).hostname) && <Gate />);
