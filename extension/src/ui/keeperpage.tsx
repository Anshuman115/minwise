import { useEffect, useRef, useState } from 'preact/hooks';
import limits from '../../../shared/limits.json';
import { Told, type Job } from '../action';
import { answerOnline, failure, fill, greeting, levelOf, matching, modelsOnline, refusal, test, usesAi, type KeeperConfig, type Level } from '../keeper';
import { readKey, writeKey } from '../secret';
import { change, defaults } from '../store';
import { span } from '../words';
import { complain, say, useAction, useSaved } from './action';
import { Act, ActionButton, data, Head, Icon, sitesOn, Spinner, Switch } from './kit';
import { Levels } from './levels';

const edit = (patch: Partial<KeeperConfig>) => change('keeper', k => ({ ...k, ...patch }));

const intoView = (box: HTMLElement | null) => box?.scrollIntoView({ block: 'nearest' });

/** Lets the extension reach `address`. It comes first in an action: the browser only asks straight after a click. */
async function reach(job: Job, address: string): Promise<void> {
  const bad = refusal(address);
  if (bad) throw new Told(bad);
  const given = await job.asking(chrome.permissions.request({ origins: [`${new URL(address).origin}/*`] }));
  if (!given) throw new Told('The browser did not give access to that address.');
}

/** A list longer than this can be searched. */
const SHORT_LIST = 8;

function Models({ from, chosen, pick, close }: { from: string[]; chosen: string; pick: (model: string) => void; close: () => void }) {
  const [query, setQuery] = useState('');
  const field = useRef<HTMLInputElement>(null);
  const rows = useRef<HTMLUListElement>(null);
  useEffect(() => {
    rows.current?.querySelector('[aria-pressed=true]')?.scrollIntoView({ block: 'nearest' });
    field.current?.focus();
  }, []);
  const shown = matching(from, query);
  return (
    <div class="models" onKeyDown={e => e.key === 'Escape' && close()}>
      {from.length > SHORT_LIST && <input ref={field} type="text" aria-label="Search models" placeholder="Search models" autoComplete="off" value={query}
        onInput={e => setQuery(e.currentTarget.value)}
        onKeyDown={e => {
          if (e.key !== 'Enter') return;
          e.preventDefault();
          if (shown.length === 1) pick(shown[0]!);
        }} />}
      {shown.length
        ? <ul ref={rows}>{shown.map(model => <li key={model}><button type="button" aria-pressed={model === chosen} onClick={() => pick(model)}>{model}</button></li>)}</ul>
        : <p class="muted small">No model is called “{query.trim()}”.</p>}
    </div>
  );
}

function Ai() {
  const { keeper } = data.value;
  const [url, setUrl] = useState(keeper.ai.url);
  const [model, setModel] = useState(keeper.ai.model);
  const [key, setKey] = useState('');
  const [editing, setEditing] = useState(!keeper.ai.url || !keeper.ai.model);
  const [choosing, setChoosing] = useState(false);
  /** For a service that does not list its models. */
  const [typing, setTyping] = useState(false);
  useEffect(() => {
    readKey().then(setKey, () => complain('Your saved key could not be read. Type it again before you connect.'));
  }, []);
  const list = useAction<[string, string], string[]>(async (job, url, key) => {
    await reach(job, url);
    return modelsOnline(url, key, job.signal);
  }, { timeoutMs: limits.aiSeconds * 1000, explain: failure, inline: true, restMs: null, done: () => setChoosing(true) });
  const connect = useAction<[KeeperConfig['ai'], string], string>(async (job, ai, key) => {
    await reach(job, ai.url);
    const reply = await answerOnline({ ...keeper, ai }, key, crypto.randomUUID(), [{ from: 'you', text: test }], {
      app: 'YouTube', because: 'YouTube feeds are closed right now.', passesToday: 0, at: new Date(),
    }, job.signal);
    await writeKey(key);
    await edit({ aiOn: true, ai });
    return reply.say;
  }, { timeoutMs: limits.aiSeconds * 1000, explain: failure, inline: true, restMs: null });
  /** Another address or key has other models. */
  const startOver = () => {
    list.reset();
    connect.reset();
    setChoosing(false);
  };
  const choose = (model: string) => {
    setModel(model);
    setChoosing(false);
    connect.reset();
    connect.run({ url: url.trim(), model: model.trim() }, key.trim());
  };
  const openList = () => {
    if (list.phase.is === 'success') setChoosing(!choosing);
    else list.run(url.trim(), key.trim());
  };
  const unfinished = keeper.aiOn && !usesAi(keeper);
  return (
    <section class="box">
      <div class="row">
        <h2 class="grow">Let an AI decide</h2>
        {keeper.ai.url && <Switch label="Let an AI decide" on={keeper.aiOn} set={aiOn => edit({ aiOn })} />}
      </div>
      <p>{usesAi(keeper) ? `${keeper.name} asks what you need. Only its answer opens a feed.` : `${unfinished ? 'Choose a model to start. Until then you' : 'Off. You'} set the minutes and hold a button to open a feed.`}</p>
      {!editing && <div class="row"><strong class="grow">{keeper.ai.model}</strong><button class="btn plain" onClick={() => setEditing(true)}>Change</button></div>}
      {editing && <><form class="stack" onSubmit={e => { e.preventDefault(); choose(model); }}>
        <label class="field"><span>Address</span><input type="url" required value={url} placeholder="https://api.example.com/v1" onInput={e => { setUrl(e.currentTarget.value); setModel(''); startOver(); }} /></label>
        <label class="field"><span>Key</span><input type="password" autoComplete="off" value={key} placeholder="Leave empty if not needed" onInput={e => { setKey(e.currentTarget.value); startOver(); }} /></label>
        {typing
          ? <label class="field"><span>Model</span><input type="text" required value={model} onInput={e => setModel(e.currentTarget.value)} /></label>
          : <div class="field"><span id="model">Model</span>
            <button type="button" class="pick well" aria-labelledby="model chosen" aria-expanded={choosing} aria-busy={list.locked} aria-disabled={list.locked} onClick={openList}>
              <span id="chosen" class={model ? undefined : 'muted'}>{list.phase.is === 'pending' && list.phase.slow ? 'Getting the models' : model || 'Choose a model'}</span>
              {list.phase.is === 'pending' && list.phase.slow ? <Spinner /> : <Icon name="down" />}
            </button>
            {choosing && list.phase.is === 'success' && <Models from={list.phase.value} chosen={model} pick={choose} close={() => setChoosing(false)} />}
          </div>}
        {(model || typing) && <ActionButton class="btn start" of={connect} busy="Asking the model">Test and connect</ActionButton>}
        <div role="status">
          {list.phase.is === 'error' && !typing && <><div class="notice bad row" ref={intoView}><Icon name="close" /><p><strong>Not connected.</strong> {list.phase.why}</p></div>
            <button type="button" class="btn plain" onClick={() => setTyping(true)}>Type a model name</button></>}
          {connect.phase.is === 'success' && <div class="notice row" ref={intoView}><Icon name="check" /><p><strong>Connected.</strong> It answered: “{connect.phase.value}”</p></div>}
          {connect.phase.is === 'error' && <div class="notice bad row" ref={intoView}><Icon name="close" /><p><strong>Not connected.</strong> {connect.phase.why}</p></div>}
        </div>
      </form>
      <details class="more">
        <summary>How this works<Icon name="down" size="sm" /></summary>
        <p class="muted small">Any service with an OpenAI style address works, and so does a model on this computer. Each time you ask, Minwise sends what you write, the site's name, the time, your passes today, your goals, what it remembers and a random ID for the chat to that address. Nothing else leaves this computer. Without an answer, nothing opens.</p>
      </details></>}
    </section>
  );
}

/** A made-up chat in the gate's style, so a level can be heard before it is used. */
function Sample({ level }: { level: Level }) {
  const app = sitesOn()[0]?.title ?? 'YouTube';
  return (
    <div class="card sample" role="group" aria-label="Sample chat">
      <p class="bubble keeper">{greeting(level, app)}</p>
      {level.sample.flatMap(({ you, minutes }, i) => [
        <p key={`you${i}`} class="bubble you">{you}</p>,
        <p key={`no${i}`} class="bubble keeper">{fill(minutes ? level.yes : level.no, { n: minutes })}</p>,
      ])}
    </div>
  );
}

export function KeeperPage() {
  const { keeper } = data.value;
  const [chosen, choose] = useSaved(keeper.level, level => edit({ level }));
  const [name, setName] = useSaved(keeper.name, name => edit({ name }), true);
  const [goals, setGoals] = useSaved(keeper.goals, goals => edit({ goals }), true);
  const level = levelOf(chosen);
  return (
    <div class="page">
      <Head title="Gatekeeper" />
      <div class="split">
        <div class="stack">
          <Ai />
          {/* The sample stays below the slider: its height changes with the level, and would move the slider away under a finger. */}
          <section class="stack loose">
            <div class="row"><h2 class="grow">Strictness</h2><strong>{level.name}</strong></div>
            <Levels value={level.level} set={choose} />
            <p class="muted small">{limits.noes} noes within {limits.noesWithinMin} min pause the chat for {span(level.pauseMin)}.</p>
          </section>
          <Sample level={level} />
        </div>
        <div class="stack">
          <section class="box">
            <label class="field"><span>Its name</span><input type="text" maxLength={24} value={name} onChange={e => setName(e.currentTarget.value.trim() || defaults().keeper.name)} /></label>
            <label class="field"><span>What are you trying to do?</span><small>The AI reads this when it decides.</small>
              <textarea maxLength={400} value={goals} placeholder="Finish the thesis draft before March" onChange={e => setGoals(e.currentTarget.value.trim())} /></label>
          </section>
          {keeper.memory.length > 0 && (
            <section class="box"><h2>What it remembers</h2>
              <ul class="register">{keeper.memory.map(m => (
                <li key={m}><span class="grow">{m}</span><Act class="btn plain icon" aria-label={`Forget: ${m}`} busy={null} failed="It could not be forgotten."
                  work={() => edit({ memory: keeper.memory.filter(x => x !== m) })}
                  done={() => say('Forgotten.', () => edit({ memory: keeper.memory }))}><Icon name="bin" /></Act></li>
              ))}</ul>
            </section>
          )}
        </div>
      </div>
    </div>
  );
}
