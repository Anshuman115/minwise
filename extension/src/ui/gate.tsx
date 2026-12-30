import { useEffect, useRef, useState } from 'preact/hooks';
import { givePass, passesToday, refuse, turnBack } from '../actions';
import { phaseAt } from '../engine';
import { answerOnline, failure, greeting, holdSeconds, levelOf, quick, usesAi, withNote, type Reply, type Turn } from '../keeper';
import { gateSite, TURNED_BACK } from '../messages';
import { readKey } from '../secret';
import { change } from '../store';
import { countdown, reason, until } from '../words';
import { HoldButton } from './hold';
import { Dial } from './instruments';
import { data, Fav, Icon, mount, now, opensFor, site, Spinner, statusOf } from './kit';

const target = gateSite();
/** A site can see this page's address and put it in a frame of its own. It only opens on the site it is about. */
const framer = location.ancestorOrigins[0];

const unit = (minutes: number) => (minutes === 1 ? 'minute' : 'minutes');

function Gate() {
  const { keeper, live, log, rules } = data.value;
  const here = site(target)!;
  const title = here.title;
  const v = statusOf(target);
  const [chat] = useState(() => crypto.randomUUID());
  const [turns, setTurns] = useState<Turn[]>(() => [{ from: 'keeper', text: greeting(keeper, title), action: 'ask', minutes: 0 }]);
  const [busy, setBusy] = useState(false);
  const [text, setText] = useState('');
  const [problem, setProblem] = useState('');
  const [offer, setOffer] = useState<Reply | null>(null);
  const [minutes, setMinutes] = useState(5);
  const talk = useRef<HTMLDivElement>(null);
  const field = useRef<HTMLInputElement>(null);

  const holdUntil = live.holds[target] ?? 0;
  const held = holdUntil > now.value;
  const ai = usesAi(keeper);
  const session = v.why === 'session' ? live.session : null;
  const view = session ? 'focus' : !ai ? 'hold' : offer ? 'yes' : held || turns.length > 1 ? 'chat' : 'ask';

  useEffect(() => field.current?.focus(), [view, held, turns]);
  useEffect(() => talk.current?.scrollTo({ top: talk.current.scrollHeight }), [turns, busy, problem]);

  const send = async (said: string) => {
    const mine = said.trim();
    if (!mine || busy) return;
    setText('');
    setProblem('');
    await ask([...turns, { from: 'you', text: mine }]);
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

  const reply = (label: string) => (
    <form class="ask" onSubmit={e => { e.preventDefault(); void send(text); }}>
      <input ref={field} type="text" value={text} maxLength={300} aria-label={label} placeholder={label} onInput={e => setText(e.currentTarget.value)} />
      <button class="send" aria-label="Send" disabled={!text.trim() || busy}><Icon name="up" /></button>
    </form>
  );
  const dial = (max: number) => (
    <Dial value={minutes} max={max} unit={unit(minutes)} label="Minutes to open" valueText={`${minutes} ${unit(minutes)}`} autoFocus onInput={setMinutes} />
  );
  const no = (label: string) => <button class="no" onClick={leave}>{label}</button>;
  const opens = opensFor(target);

  return (
    <div class="stage">
      <div class={`card view-${view}`} role="dialog" aria-modal="true" aria-label={view === 'chat' ? title : undefined} aria-labelledby={view === 'chat' ? undefined : 'question'}>
        {view === 'focus' && (
          <>
            <Fav of={here} size={44} />
            <h1 id="question">Focus is on</h1>
            <p class="count" role="timer">{countdown(phaseAt(session!, now.value).leftMs)}</p>
            <button class="btn main go" onClick={leave}>Back to focus</button>
          </>
        )}
        {view === 'hold' && (
          <>
            <Fav of={here} size={44} />
            <h1 id="question">How long do you need?</h1>
            {dial(60)}
            <HoldButton seconds={holdSeconds(minutes)} label={`Hold for ${holdSeconds(minutes)} seconds`} onDone={() => void givePass(target, minutes)} />
            {no('Not now')}
          </>
        )}
        {view === 'ask' && (
          <>
            <Fav of={here} size={44} />
            <h1 id="question">What do you need on {title}?</h1>
            {quick.map(q => <button key={q} class="pick" onClick={() => send(q)}>{q}<Icon name="next" /></button>)}
            {reply('Something else')}
            {no('Not now')}
          </>
        )}
        {view === 'yes' && (
          <>
            <h1 id="question">{offer!.say}</h1>
            {dial(offer!.minutes)}
            <button class="btn main go" onClick={open}>Open for {minutes} min</button>
            {no('Not now')}
          </>
        )}
        {view === 'chat' && (
          <>
            <header class="chat-head">
              <Fav of={here} size={30} /><strong>{title}</strong>
              <span>{opens === null ? 'Closed' : `Closed until ${until(opens, now.value)}`}</span>
            </header>
            <div class="talk" ref={talk} role="log" aria-label={`Chat with ${keeper.name}`}>
              {turns.map((t, i) => <p key={i} class={`bubble ${t.from}`}>{t.text}</p>)}
              {busy && !problem && <p class="bubble keeper" aria-label={`${keeper.name} is writing`}><span class="dots"><i /><i /><i /></span></p>}
              {problem && (
                <div class="failed" role="alert">
                  <p>{problem} Nothing opens without an answer.</p>
                  <button class="btn" disabled={busy} onClick={() => void ask(turns)}>{busy ? <><Spinner />Trying again</> : 'Try again'}</button>
                </div>
              )}
            </div>
            {held ? <p class="wait">You can go on in {countdown(holdUntil - Date.now())}</p> : reply('Reply')}
            {no('Leave it closed')}
          </>
        )}
      </div>
    </div>
  );
}

await mount(() => framer && site(target)?.hosts.includes(new URL(framer).hostname) && <Gate />);
