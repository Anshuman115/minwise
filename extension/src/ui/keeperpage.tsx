import { useEffect, useState } from 'preact/hooks';
import limits from '../../../shared/limits.json';
import { Told } from '../action';
import { answerOnline, failure, fill, greeting, levelOf, refusal, test, usesAi, type KeeperConfig, type Level } from '../keeper';
import { readKey, writeKey } from '../secret';
import { change, defaults } from '../store';
import { span } from '../words';
import { complain, say, useAction, useSaved } from './action';
import { Act, ActionButton, data, Head, Icon, sitesOn, Switch } from './kit';
import { Levels } from './levels';

const edit = (patch: Partial<KeeperConfig>) => change('keeper', k => ({ ...k, ...patch }));

const intoView = (box: HTMLElement | null) => box?.scrollIntoView({ block: 'nearest' });

function Ai() {
  const { keeper } = data.value;
  const [url, setUrl] = useState(keeper.ai.url);
  const [model, setModel] = useState(keeper.ai.model);
  const [key, setKey] = useState('');
  const [editing, setEditing] = useState(!keeper.ai.url);
  useEffect(() => {
    readKey().then(setKey, () => complain('Your saved key could not be read. Type it again before you connect.'));
  }, []);
  const connect = useAction<[KeeperConfig['ai'], string], string>(async (job, ai, key) => {
    const bad = refusal(ai.url);
    if (bad) throw new Told(bad);
    // Asked first: the browser only allows it straight after a click.
    const given = await job.asking(chrome.permissions.request({ origins: [`${new URL(ai.url).origin}/*`] }));
    if (!given) throw new Told('The browser did not give access to that address.');
    const reply = await answerOnline({ ...keeper, ai }, key, crypto.randomUUID(), [{ from: 'you', text: test }], {
      app: 'YouTube', because: 'YouTube feeds are closed right now.', passesToday: 0, at: new Date(),
    }, job.signal);
    await writeKey(key);
    await edit({ aiOn: true, ai });
    return reply.say;
  }, { timeoutMs: limits.aiSeconds * 1000, explain: failure, inline: true, restMs: null });
  return (
    <section class="box">
      <div class="row">
        <h2 class="grow">Let an AI decide</h2>
        {keeper.ai.url && <Switch label="Let an AI decide" on={keeper.aiOn} set={aiOn => edit({ aiOn })} />}
      </div>
      <p>{usesAi(keeper) ? `${keeper.name} asks what you need. Only its answer opens a feed.` : 'Off. You hold a button to open a feed. The longer you hold, the more minutes.'}</p>
      {!editing && <div class="row"><strong class="grow">{keeper.ai.model}</strong><button class="btn plain" onClick={() => setEditing(true)}>Change</button></div>}
      {editing && <><p class="muted small">Connect any service with an OpenAI style address, or a model on this computer. Each time you ask, Minwise sends what you write, the site's name, the time, your passes today, your goals, what it remembers and a random ID for the chat to that service. Nothing else leaves this computer.</p>
      <form class="stack" onSubmit={e => { e.preventDefault(); connect.run({ url: url.trim(), model: model.trim() }, key.trim()); }}>
        <label class="field"><span>Address</span><input type="url" required value={url} placeholder="https://api.example.com/v1" onInput={e => setUrl(e.currentTarget.value)} /></label>
        <label class="field"><span>Model</span><input type="text" required value={model} placeholder="deepseek-v4.1-flash" onInput={e => setModel(e.currentTarget.value)} /></label>
        <label class="field"><span>Key</span><input type="password" autoComplete="off" value={key} placeholder="Leave empty if not needed" onInput={e => setKey(e.currentTarget.value)} /></label>
        <ActionButton class="btn start" of={connect} busy="Asking the model">Test and connect</ActionButton>
        <div role="status">
          {connect.phase.is === 'success' && <div class="notice row" ref={intoView}><Icon name="check" /><p><strong>Connected.</strong> It answered: “{connect.phase.value}”</p></div>}
          {connect.phase.is === 'error' && <div class="notice bad row" ref={intoView}><Icon name="close" /><p><strong>Not connected.</strong> {connect.phase.why}</p></div>}
        </div>
      </form></>}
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
            <p class="muted small">How good a reason the AI wants, and how it talks. You can argue with a no. {limits.noes} noes within {limits.noesWithinMin} min pause the chat for {span(level.pauseMin)}.</p>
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
