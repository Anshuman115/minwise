import { useEffect, useState } from 'preact/hooks';
import { answerOnline, fill, levelOf, levels, personaOf, personas, refusal, type KeeperConfig } from '../keeper';
import { readKey, writeKey } from '../secret';
import { change } from '../store';
import { span } from '../words';
import { data, Head, Icon, say, Switch } from './kit';
import { Case } from './tape';

const edit = (patch: Partial<KeeperConfig>) => void change('keeper', k => ({ ...k, ...patch }));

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
    const next: KeeperConfig = { ...keeper, aiOn: true, ai: { url: url.trim(), model: model.trim(), key: key.trim() } };
    try {
      const reply = await answerOnline(next, [{ from: 'you', text: 'I need 5 minutes to reply to a message from work.' }], {
        app: 'YouTube', because: 'YouTube feeds are closed right now.', passesToday: 0, at: new Date(),
      }, AbortSignal.timeout(20_000));
      await writeKey(next.ai.key);
      edit({ aiOn: true, ai: { ...next.ai, key: '' } });
      setState({ ok: reply.say });
    } catch (error) {
      setState({ bad: `${error instanceof Error ? error.message : String(error)} The built-in answers stay in use.` });
    }
  };
  return (
    <section class="ruled stack">
      <div class="row"><h2 class="grow">Use an AI model</h2>
        {keeper.ai.url && <Switch label="Use an AI model" on={keeper.aiOn} set={aiOn => edit({ aiOn })} />}</div>
      <p class="muted">{keeper.name} answers without the internet by default. Connect any service with an OpenAI style address, or a model on this computer, for a real conversation. It can never give more time than the strictness above allows. Each check in then sends what you write, the site's name, the time, your passes today, your goals and what it remembers to that service. Nothing else leaves this computer.</p>
      <form class="stack" onSubmit={connect}>
        <label class="field"><span>Address</span><input type="url" required value={url} placeholder="http://localhost:11434/v1" onInput={e => setUrl(e.currentTarget.value)} /></label>
        <div class="cols">
          <label class="field"><span>Model</span><input type="text" required value={model} placeholder="llama3.2" onInput={e => setModel(e.currentTarget.value)} /></label>
          <label class="field"><span>Key</span><input type="password" autoComplete="off" value={key} placeholder="Leave empty if not needed" onInput={e => setKey(e.currentTarget.value)} /></label>
        </div>
        <div><button class="btn" disabled={state.busy}>{state.busy ? 'Asking the model' : 'Test and connect'}</button></div>
        <div role="status">
          {state.ok && <p>Connected. {keeper.name} says: “{state.ok}”</p>}
          {state.bad && <p class="stop">{state.bad}</p>}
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
      <Head title="Gatekeeper" />
      <section class="voice-bench graphite">
        <div class="voice-display">
          <Case of={`voice-${voice.id}`} priority />
          <div><h2>How it talks</h2><p class="voice" aria-live="polite">{fill(voice.greet, { app: 'YouTube' })}</p></div>
        </div>
        <div class="personas" role="radiogroup" aria-label="How it talks">
          {personas.map(p => (
            <label key={p.id}><input type="radio" name="persona" checked={p.id === voice.id} onChange={() => edit({ persona: p.id })} />
              <Case of={`voice-${p.id}`}/><strong>{p.name}</strong><span class="muted small">{p.about}</span>
            </label>
          ))}
        </div>
      </section>
      <section class="lock-bench">
        <div class="tight"><h2>How strict</h2><p class="muted">Up to {span(level.maxPass)} at a time, {level.passesPerDay === 1 ? 'one pass' : `${level.passesPerDay} passes`} a day. A no lasts {span(level.holdMin)}.</p></div>
        <div class="levels" role="radiogroup" aria-label="How strict">
          {levels.map(l => (
            <label key={l.level}><input type="radio" name="level" checked={l.level === keeper.level} onChange={() => edit({ level: l.level })} /><i aria-hidden="true" /><strong>{l.name}</strong><span class="muted small">{l.says}</span></label>
          ))}
        </div>
      </section>
      <label class="field"><span>Its name</span><input type="text" maxLength={24} value={keeper.name} onChange={e => edit({ name: e.currentTarget.value.trim() || 'Keeper' })} /></label>
      <label class="field"><span>What are you trying to do?</span><small>It brings this up when it says no.</small>
        <textarea maxLength={400} value={keeper.goals} placeholder="Finish the thesis draft before March" onChange={e => edit({ goals: e.currentTarget.value.trim() })} /></label>
      {keeper.memory.length > 0 && (
        <section class="ruled stack"><h2>What it remembers</h2>
          <ul class="register">{keeper.memory.map(m => (
            <li key={m}><span class="grow">{m}</span><button class="btn plain icon" aria-label={`Forget: ${m}`} onClick={() => {
              edit({ memory: keeper.memory.filter(x => x !== m) });
              say('Forgotten.', () => edit({ memory: keeper.memory }));
            }}><Icon name="bin" /></button></li>
          ))}</ul>
        </section>
      )}
      <Ai />
    </>
  );
}
