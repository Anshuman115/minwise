import { useEffect, useRef, useState } from 'preact/hooks';
import limits from '../../../shared/limits.json';
import { givePass, passesToday, refuse } from '../actions';
import { phaseAt } from '../engine';
import { answerOnline, failure, greeting, holdSeconds, holdTimes, levelOf, quick, usesAi, withNote, type Reply, type Turn } from '../keeper';
import { forget, recall } from '../kept';
import { gateSite, TURNED_BACK } from '../messages';
import { readKey } from '../secret';
import { change } from '../store';
import { countdown, minutesUnit, reason, until } from '../words';
import { useAction } from './action';
import { HoldButton } from './hold';
import { Dial } from './instruments';
import { ActionButton, data, Fav, Icon, mount, now, opensFor, site, statusOf } from './kit';

const target = gateSite();
/** A site can see this page's address and put it in a frame of its own. It only opens on the site it is about. */
const framer = location.ancestorOrigins[0];
/** The page can go while the AI answers. The chat then goes on from there in the same tab, until the noes in it no longer count. */
const chatKey = `gate:${(await chrome.tabs.getCurrent())?.id}:${target}`;
const kept = await recall<[Turn[]], Reply>(chatKey, limits.noesWithinMin * 60_000);
const spoken = (reply: Reply): Turn => ({ from: 'keeper', text: reply.say, action: reply.action, minutes: reply.minutes });

function Gate() {
  const { keeper, live, log, rules } = data.value;
  const here = site(target)!;
  const title = here.title;
  const v = statusOf(target);
  const [chat] = useState(() => crypto.randomUUID());
  const [turns, setTurns] = useState<Turn[]>(() => (
    kept ? [...kept.input[0], ...kept.is === 'success' ? [spoken(kept.value)] : []]
      : [{ from: 'keeper', text: greeting(levelOf(keeper.level), title), action: 'ask', minutes: 0 }]
  ));
  const [text, setText] = useState('');
  const [minutes, setMinutes] = useState(kept?.is === 'success' && kept.value.action === 'pass' ? kept.value.minutes : limits.firstPass);
  const talk = useRef<HTMLDivElement>(null);
  const field = useRef<HTMLInputElement>(null);

  const holdUntil = live.holds[target] ?? 0;
  const held = holdUntil > now.value;
  const ai = usesAi(keeper);

  const ask = useAction<[Turn[]], Reply>(async ({ signal }, said) => {
    const reply = await answerOnline(keeper, await readKey(), chat, said, {
      app: title, because: reason(v, rules, title), passesToday: passesToday(log), at: new Date(),
    }, signal);
    const { remember } = reply;
    if (remember) await change('keeper', k => withNote(k, remember));
    if (reply.action === 'hold') await refuse(target, levelOf(keeper.level).pauseMin);
    return reply;
  }, {
    timeoutMs: limits.aiSeconds * 1000, explain: failure, inline: true, restMs: null, keep: chatKey, start: kept,
    done: (reply, said) => {
      setTurns([...said, spoken(reply)]);
      if (reply.action === 'pass') setMinutes(reply.minutes);
    },
  });
  const open = useAction<[number, boolean]>((_, length, byAi) => {
    // First, because the page takes the gate away with the pass, and a yes must not be used twice.
    forget(chatKey);
    return givePass(target, length, byAi);
  }, { once: true, failed: 'The pass could not be saved, so nothing opened.' });
  /** The page takes the gate away. When the gate is still here after a while, the page did not hear it. */
  const leave = useAction<[], never>(() => {
    forget(chatKey);
    parent.postMessage(TURNED_BACK, '*');
    return new Promise<never>(() => {});
  }, { timeoutMs: 4000, explain: () => 'This page did not react. Close its tab to leave it.' });
  const writing = ask.phase.is === 'pending';
  const problem = ask.phase.is === 'error' && ask.phase.why;
  const offer = ask.phase.is === 'success' && ask.phase.value.action === 'pass' ? ask.phase.value : null;
  const session = v.why === 'session' ? live.session : null;
  const view = session ? 'focus' : !ai ? 'hold' : offer ? 'yes' : held || turns.length > 1 ? 'chat' : 'ask';

  useEffect(() => field.current?.focus(), [view, held, turns, ask.phase.is]);
  useEffect(() => talk.current?.scrollTo({ top: talk.current.scrollHeight }), [turns, ask.phase.is]);

  const send = (said: string) => {
    const mine = said.trim();
    if (!mine || ask.locked) return;
    const next: Turn[] = [...turns, { from: 'you', text: mine }];
    setText('');
    setTurns(next);
    ask.run(next);
  };

  const reply = (label: string) => (
    <form class="ask" onSubmit={e => { e.preventDefault(); send(text); }}>
      <input ref={field} type="text" value={text} maxLength={300} aria-label={label} placeholder={label} onInput={e => setText(e.currentTarget.value)} />
      <button class="send" aria-label="Send" disabled={!text.trim() || ask.locked}><Icon name="up" /></button>
    </form>
  );
  const dial = (max: number) => (
    <Dial value={minutes} max={max} unit={minutesUnit(minutes)} label="Minutes to open" valueText={`${minutes} ${minutesUnit(minutes)}`} autoFocus onInput={setMinutes} />
  );
  const no = (label: string) => <ActionButton class="no" of={leave} press={() => leave.run()}>{label}</ActionButton>;
  const opens = opensFor(target);
  const holdFor = holdSeconds(minutes, holdTimes(keeper));

  return (
    <div class="stage">
      <div class="card asking" role="dialog" aria-modal="true" aria-label={view === 'chat' ? title : undefined} aria-labelledby={view === 'chat' ? undefined : 'question'}>
        {view === 'focus' && (
          <>
            <Fav of={here} size="lg" />
            <h1 id="question">Focus is on</h1>
            <p class="count" role="timer">{countdown(phaseAt(session!, now.value).leftMs)}</p>
            <ActionButton class="btn main" of={leave} press={() => leave.run()}>Back to focus</ActionButton>
          </>
        )}
        {view === 'hold' && (
          <>
            <Fav of={here} size="lg" />
            <h1 id="question">How long do you need?</h1>
            {dial(limits.maxPass)}
            <HoldButton seconds={holdFor} label={`Hold for ${holdFor} seconds`} busy={open.locked} onDone={() => open.run(minutes, false)} />
            {no('Not now')}
          </>
        )}
        {view === 'ask' && (
          <>
            <Fav of={here} size="lg" />
            <h1 id="question">What do you need on {title}?</h1>
            <div class="options">
              {quick.map(q => <button key={q} class="pick" onClick={() => send(q)}>{q}<Icon name="next" /></button>)}
              {reply('Something else')}
            </div>
            {no('Not now')}
          </>
        )}
        {view === 'yes' && (
          <>
            <h1 id="question">{offer!.say}</h1>
            {dial(offer!.minutes)}
            <ActionButton class="btn main" of={open} press={() => open.run(minutes, true)}>Open for {minutes} min</ActionButton>
            {no('Not now')}
          </>
        )}
        {view === 'chat' && (
          <>
            <header class="chat-head">
              <Fav of={here} /><strong>{title}</strong>
              <span>{opens === null ? 'Closed' : `Closed until ${until(opens, now.value)}`}</span>
            </header>
            <div class="talk" ref={talk} role="log" aria-label={`Chat with ${keeper.name}`}>
              {turns.map((t, i) => <p key={i} class={`bubble ${t.from}`}>{t.text}</p>)}
              {writing && <p class="bubble keeper" aria-label={`${keeper.name} is writing`}><span class="dots"><i /><i /><i /></span></p>}
              {problem && (
                <div class="failed" role="alert">
                  <p>{problem} Nothing opens without an answer.</p>
                  <ActionButton of={ask} press={() => ask.run(turns)}>Try again</ActionButton>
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
