import { useEffect, useState } from 'preact/hooks';
import { answerOnline, failure, fill, levelOf, levels, personaOf, personas, refusal, usesAi, type KeeperConfig } from '../keeper';
import { readKey, writeKey } from '../secret';
import { change, defaults } from '../store';
import { span } from '../words';
import { Air } from './horizon';
import { data, Icon, say, Spinner, Switch, wide } from './kit';
import { levelLight } from './sky';

const edit = (patch: Partial<KeeperConfig>) => void change('keeper', k => ({ ...k, ...patch }));

const intoView = (box: HTMLElement | null) => box?.scrollIntoView({ block: 'nearest' });

function Ai() {
  const { keeper } = data.value;
  const [url, setUrl] = useState(keeper.ai.url);
  const [model, setModel] = useState(keeper.ai.model);
  const [key, setKey] = useState('');
  const [state, setState] = useState<{ busy?: boolean; ok?: string; bad?: string }>({});
  useEffect(() => void readKey().then(setKey), []);
  const connect = async (e: Event) => {
    e.preventDefault();
    const bad = refusal(url);
    if (bad) return setState({ bad });
    const origin = `${new URL(url.trim()).origin}/*`;
    // Asked first: the browser only allows it straight after a click.
    if (!(await chrome.permissions.request({ origins: [origin] }))) return setState({ bad: 'The browser did not give access to that address.' });
    setState({ busy: true });
    const ai = { url: url.trim(), model: model.trim() };
    try {
      const reply = await answerOnline({ ...keeper, ai }, key.trim(), crypto.randomUUID(), [{ from: 'you', text: 'I need 5 minutes to reply to a message from work.' }], {
        app: 'YouTube', because: 'YouTube feeds are closed right now.', passesToday: 0, at: new Date(),
      });
      await writeKey(key.trim());
      edit({ aiOn: true, ai });
      setState({ ok: reply.say });
    } catch (error) {
      setState({ bad: failure(error) });
    }
  };
  return (
    <section class="stack">
      <div class="row">
        <div class="grow tight"><h2>Let an AI decide</h2>
          <p class="muted">{usesAi(keeper) ? `${keeper.name} asks what you need, and only its answer opens a feed.` : 'Off. You hold a button to open a feed, for 1 min to 1 h.'}</p></div>
        {keeper.ai.url && <Switch label="Let an AI decide" on={keeper.aiOn} set={aiOn => edit({ aiOn })} />}
      </div>
      <p class="muted">Connect any service with an OpenAI style address, or a model on this computer. Each time you ask, Minwise sends what you write, the site's name, the time, your passes today, your goals, what it remembers and a random ID for the chat to that service. Nothing else leaves this computer.</p>
      <form class="stack" onSubmit={connect}>
        <label class="field"><span>Address</span><input type="url" required value={url} placeholder="https://api.example.com/v1" onInput={e => setUrl(e.currentTarget.value)} /></label>
        <div class="cols">
          <label class="field"><span>Model</span><input type="text" required value={model} placeholder="deepseek-v4.1-flash" onInput={e => setModel(e.currentTarget.value)} /></label>
          <label class="field"><span>Key</span><input type="password" autoComplete="off" value={key} placeholder="Leave empty if not needed" onInput={e => setKey(e.currentTarget.value)} /></label>
        </div>
        <div><button class="btn" disabled={state.busy}>{state.busy ? <><Spinner />Asking the model</> : 'Test and connect'}</button></div>
        <div role="status">
          {state.ok && <div class="notice row" ref={intoView}><Icon name="check" /><p><strong>Connected.</strong> It answered: “{state.ok}”</p></div>}
          {state.bad && <div class="notice bad row" ref={intoView}><Icon name="close" /><p><strong>Not connected.</strong> {state.bad}</p></div>}
        </div>
      </form>
    </section>
  );
}

export function KeeperPage() {
  const { keeper } = data.value;
  const level = levelOf(keeper.level);
  const voice = personaOf(keeper.persona);
  return (
    <>
      <Air horizon={wide.value ? 320 : 300} light={levelLight(keeper.level)}>
        <h1>Gatekeeper</h1>
        <p class="greeting" aria-live="polite">{fill(voice.greet, { app: 'YouTube' })}</p>
      </Air>
      <div class="land slim">
      <div class="cols">
        <section>
          <div class="row"><h2 class="grow">How strict</h2><p>{level.name}. “{level.says}”</p></div>
          <input type="range" min="1" max={levels.length} value={keeper.level} aria-label="How strict" aria-valuetext={level.name}
            style={{ '--part': (keeper.level - 1) / (levels.length - 1) }} onInput={e => edit({ level: e.currentTarget.valueAsNumber })} />
          <div class="ends" aria-hidden="true"><span>{levels[0]!.name}</span><span>{levels.at(-1)!.name}</span></div>
          <p class="muted small">How good a reason the AI wants. You can argue with a no. Three within 10 minutes pause the chat for {span(level.pauseMin)}.</p>
        </section>
        <section>
          <div class="row"><h2 class="grow">How it talks</h2><p class="muted small">{voice.about}</p></div>
          <div class="voices" role="radiogroup" aria-label="How it talks">
            {personas.map(p => <label key={p.id}><input type="radio" name="persona" checked={p.id === voice.id} onChange={() => edit({ persona: p.id })} /><span>{p.name}</span></label>)}
          </div>
        </section>
      </div>
      <label class="field"><span>Its name</span><input type="text" maxLength={24} value={keeper.name} onChange={e => edit({ name: e.currentTarget.value.trim() || defaults().keeper.name })} /></label>
      <label class="field"><span>What are you trying to do?</span><small>The AI reads this when it decides.</small>
        <textarea maxLength={400} value={keeper.goals} placeholder="Finish the thesis draft before March" onChange={e => edit({ goals: e.currentTarget.value.trim() })} /></label>
      {keeper.memory.length > 0 && (
        <section class="stack"><h2>What it remembers</h2>
          <ul class="register">{keeper.memory.map(m => (
            <li key={m}><span class="grow">{m}</span><button class="btn plain icon" aria-label={`Forget: ${m}`} onClick={() => {
              edit({ memory: keeper.memory.filter(x => x !== m) });
              say('Forgotten.', () => edit({ memory: keeper.memory }));
            }}><Icon name="bin" /></button></li>
          ))}</ul>
        </section>
      )}
      <Ai />
      </div>
    </>
  );
}
