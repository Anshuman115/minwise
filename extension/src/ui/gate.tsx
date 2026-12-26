import { render } from 'preact';
import { useEffect, useRef, useState } from 'preact/hooks';
import { clock, MIN, phaseAt } from '../engine';
import { answer, greeting, personaOf, type Reply, type Turn } from '../keeper';
import { readKey } from '../secret';
import { change, passesToday, record } from '../store';
import { countdown, opensAt, reason, span } from '../words';
import { connect, data, Icon, now, site, statusOf } from './kit';
import { Case, Pull } from './tape';

const target = new URLSearchParams(location.search).get('site') ?? '';
/** A site can see this page's address and put it in a frame of its own. It only opens on the site it is about. */
const framer = location.ancestorOrigins[0];
const stay = () => parent.postMessage('minwise:stay', '*');
const QUICK = ['Reply to a message', 'Look something up', 'Just bored'];

export function Emergency({ onDone }: { onDone?: () => void }) {
  const [open, setOpen] = useState(false);
  const [min, setMin] = useState<number | null>(null);
  const start = async (minutes: number) => {
    await record({ kind: 'emergency', target, minutes });
    await change('live', l => ({ ...l, session: null, emergencyUntil: Date.now() + minutes * MIN }));
    onDone?.();
  };
  if (!open) return <button class="btn plain" onClick={() => setOpen(true)}>Emergency pass</button>;
  return (
    <div class="emergency row wrap" role="group" aria-label="Emergency pass">
      {min === null
        ? [30, 60, 240, 1440].map(m => <button key={m} class="btn" onClick={() => setMin(m)}>{span(m)}</button>)
        : <button class="btn main" onClick={() => start(min)}>Open everything for {span(min)}</button>}
      <button class="btn plain" onClick={() => { setOpen(false); setMin(null); }}>Cancel</button>
    </div>
  );
}

function Gate() {
  const { keeper, live, log, rules } = data.value;
  const title = site(target)?.title ?? 'This site';
  const v = statusOf(target);
  const [turns, setTurns] = useState<Turn[]>(() => [{ from: 'keeper', text: greeting(keeper, title) }]);
  const [busy, setBusy] = useState(false);
  const [text, setText] = useState('');
  const [offer, setOffer] = useState<Reply | null>(null);
  const [minutes, setMinutes] = useState(0);
  const talk = useRef<HTMLDivElement>(null);
  const field = useRef<HTMLInputElement>(null);

  const holdUntil = live.holds[target] ?? 0;
  const held = holdUntil > now.value;
  const session = v.why === 'session' ? live.session : null;
  const opens = opensAt(v, rules, clock(new Date(now.value)));

  useEffect(() => field.current?.focus(), [held]);
  useEffect(() => talk.current?.scrollTo({ top: talk.current.scrollHeight }), [turns, busy, offer]);

  const send = async (said: string) => {
    const mine = said.trim();
    if (!mine || busy) return;
    const next: Turn[] = [...turns, { from: 'you', text: mine }];
    setTurns(next);
    setText('');
    setBusy(true);
    setOffer(null);
    const ready = { ...keeper, ai: { ...keeper.ai, key: keeper.aiOn ? await readKey() : '' } };
    const reply = await answer(ready, next, {
      app: title, because: reason(v, rules, title), passesToday: passesToday(log), at: new Date(),
    });
    setTurns([...next, { from: 'keeper', text: reply.say }]);
    setBusy(false);
    if (reply.remember) await change('keeper', k => ({ ...k, memory: [...k.memory.filter(m => m !== reply.remember), reply.remember!].slice(-20) }));
    if (reply.action === 'pass') {
      setOffer(reply);
      setMinutes(reply.minutes);
    } else if (reply.action === 'hold') {
      await record({ kind: 'hold', target, minutes: reply.minutes, why: mine.slice(0, 80) });
      await change('live', l => ({ ...l, holds: { ...l.holds, [target]: Date.now() + reply.minutes * MIN } }));
    }
    field.current?.focus();
  };

  const open = async () => {
    const why = turns.find(t => t.from === 'you')?.text.slice(0, 80);
    await record({ kind: 'pass', target, minutes, why });
    await change('live', l => ({ ...l, passes: { ...l.passes, [target]: Date.now() + minutes * MIN } }));
  };
  const leave = async () => {
    await record({ kind: 'leave', target, minutes: 0 });
    stay();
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
          <p class="num stop" role="timer">{countdown(phaseAt(session, now.value - session.startedAt).leftMs)}</p>
          <p class="muted">Left in this round.</p>
        </div>
      ) : (
        <div class="talk" ref={talk} role="log" aria-label={`Check in with ${keeper.name}`}>
          {turns.map((t, i) => <p key={i} class={`say ${t.from}`}>{t.text}</p>)}
          {busy && <p class="say" aria-label={`${keeper.name} is writing`}><span class="dots"><i /><i /><i /></span></p>}
          {offer && !held && (
            <div class="offer graphite">
              <Pull label="Minutes to open" value={minutes} max={offer.minutes} onInput={setMinutes} />
              <button class="btn main" onClick={open}>Open for {span(minutes)}</button>
            </div>
          )}
          {held && (
            <div class="hold">
              <Case of="side-locked" />
              <div><span class="num big" role="timer">{countdown(holdUntil - now.value)}</span><p>You can ask again after this.</p></div>
            </div>
          )}
        </div>
      )}
      <footer class="gate-controls stack">
        {!session && !held && (
          <>
            {turns.length === 1 && <div class="quick">{QUICK.map(q => <button key={q} class="btn" onClick={() => send(q)}>{q}</button>)}</div>}
            <form class="ask" onSubmit={e => { e.preventDefault(); void send(text); }}>
              <input ref={field} type="text" value={text} maxLength={300} aria-label="What do you need?" placeholder={offer ? 'Ask for something else' : 'What do you need, and for how long?'} onInput={e => setText(e.currentTarget.value)} />
              <button class={`btn icon ${offer ? '' : 'main'}`} aria-label="Send" disabled={!text.trim() || busy}><Icon name="up" /></button>
            </form>
          </>
        )}
        <div class="gatefoot">
          <button class="btn" onClick={leave}>{session ? 'Back to focus' : 'Not now'}</button>
          <Emergency />
        </div>
      </footer>
    </div>
  );
}

await connect();
if (framer && site(target)?.hosts.includes(new URL(framer).hostname)) render(<Gate />, document.getElementById('root')!);
