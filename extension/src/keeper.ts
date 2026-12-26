import data from '../../shared/keeper.json';
import { clockAt } from './engine';

/** The Gatekeeper. `decide` is mirrored by android Keeper.kt and tested by shared/vectors.json. */

type Persona = (typeof data.personas)[number];
type Level = (typeof data.levels)[number];
type LineKey = 'ask' | 'pass' | 'less' | 'hold' | 'late' | 'spent';
type Action = 'ask' | 'pass' | 'hold';
export type Decision = { action: Action; minutes: number; line: LineKey; asked: number | null };

const KEEP_NOTES = 20;
const NOTE_LENGTH = 160;

export type KeeperConfig = {
  name: string;
  persona: string;
  level: number;
  goals: string;
  memory: string[];
  aiOn: boolean;
  /** The key is kept apart, see secret.ts. */
  ai: { url: string; model: string };
};

export type Turn = { from: 'you' | 'keeper'; text: string };
type Ask = { app: string; because: string; passesToday: number; at: Date };
export type Reply = { say: string; action: Action; minutes: number; remember: string | null };

export const personas = data.personas;
export const levels = data.levels;
export const quick = data.quick;
export const personaOf = (id: string): Persona => data.personas.find(p => p.id === id) ?? data.personas[0]!;
export const levelOf = (level: number): Level => data.levels[level - 1]!;

const minutePatterns = data.minutes.map(m => ({ ...m, re: new RegExp(m.re, 'i') }));
const words = (list: string[]) =>
  new RegExp(`(?:^|[^a-z])(?:${list.map(w => w.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')).join('|')})(?:$|[^a-z])`, 'i');
const purpose = words(data.purpose);
const vague = words(data.vague);
/** A quick reply names a kind of task, not the task. */
const generic = new RegExp(`^\\W*(?:(?:${data.quick.join('|')})\\W*)+$`, 'i');

export function minutesIn(text: string): number | null {
  for (const p of minutePatterns) {
    const hit = p.re.exec(text);
    if (hit) return p.value ?? Math.round(Number(hit[1]) * p.times!);
  }
  return null;
}

export function decide(messages: string[], level: number, passesToday: number, minute: number): Decision {
  const caps = levelOf(level);
  const asked = messages.reduce<number | null>((last, m) => minutesIn(m) ?? last, null);
  const said = messages.join('\n').replaceAll('’', "'");
  const late = minute >= data.lateFrom || minute < data.lateUntil;
  const isVague = vague.test(said);
  const hasPurpose = purpose.test(said) && !(isVague && caps.firm);
  const first = messages.length <= 1;

  const hold = (line: LineKey): Decision => ({ action: 'hold', minutes: caps.holdMin, line, asked });
  const ask: Decision = { action: 'ask', minutes: 0, line: 'ask', asked };
  const pass = (want: number, max: number): Decision => {
    const minutes = Math.max(1, Math.min(want, max));
    return { action: 'pass', minutes, line: asked !== null && minutes < asked ? 'less' : 'pass', asked };
  };

  if (passesToday >= caps.passesPerDay) return hold('spent');
  if (hasPurpose && late && caps.firm) return hold('late');
  if (generic.test(said) && !isVague && !caps.trusting) return ask;
  if (hasPurpose) return pass(asked ?? data.defaultMinutes, late ? Math.max(data.smallMinutes, Math.floor(caps.maxPass / 3)) : caps.maxPass);
  if (caps.trusting) return pass(data.smallMinutes, caps.maxPass);
  if (isVague && caps.holdsVague) return hold(late ? 'late' : 'hold');
  if (first) return ask;
  return caps.firm ? hold(late ? 'late' : 'hold') : pass(data.smallMinutes, caps.maxPass);
}

export const fill = (text: string, values: Record<string, string | number>) =>
  text.replace(/\{(\w+)\}/g, (all, key: string) => (key in values ? String(values[key]) : all));

export const greeting = (keeper: KeeperConfig, app: string): string => fill(personaOf(keeper.persona).greet, { app });

function speak(keeper: KeeperConfig, ask: Ask, d: Decision): string {
  const line = fill(personaOf(keeper.persona)[d.line], {
    app: ask.app, min: d.minutes, length: d.minutes === 1 ? '1 minute' : `${d.minutes} minutes`, asked: d.asked ?? d.minutes,
  });
  const goal = keeper.goals.trim();
  return d.action === 'hold' && d.line !== 'spent' && goal ? `${line} ${fill(data.goalLine, { goal })}` : line;
}

function answerOffline(keeper: KeeperConfig, turns: Turn[], ask: Ask): Reply {
  const mine = turns.filter(t => t.from === 'you').map(t => t.text);
  const d = decide(mine, keeper.level, ask.passesToday, clockAt(ask.at.getTime()).minute);
  return { say: speak(keeper, ask, d), action: d.action, minutes: d.minutes, remember: null };
}

/** Turns model output into a reply that can never exceed the limits the user set. */
export function parseReply(content: string, keeper: KeeperConfig, passesToday: number): Reply {
  const json = JSON.parse(content.slice(content.indexOf('{'), content.lastIndexOf('}') + 1)) as Record<string, unknown>;
  const { say, action, minutes, remember } = json;
  if (typeof say !== 'string' || !say.trim() || (action !== 'ask' && action !== 'pass' && action !== 'hold')) {
    throw new Error('The model answered in a form Minwise cannot read.');
  }
  const caps = levelOf(keeper.level);
  const allowed = action === 'pass' && passesToday >= caps.passesPerDay ? 'hold' : action;
  const wanted = typeof minutes === 'number' && Number.isFinite(minutes) ? Math.round(minutes) : data.defaultMinutes;
  return {
    say: say.trim(),
    action: allowed,
    minutes: allowed === 'pass' ? Math.max(1, Math.min(wanted, caps.maxPass)) : allowed === 'hold' ? caps.holdMin : 0,
    remember: typeof remember === 'string' && remember.trim() ? remember.trim().slice(0, NOTE_LENGTH) : null,
  };
}

const OWN_NETWORK = new RegExp(data.ownNetwork, 'i');

/** Why an address cannot be used, or null. Without https, the key and the conversation can be read on the way. */
export function refusal(address: string): string | null {
  const { protocol, hostname } = URL.canParse(address.trim()) ? new URL(address.trim()) : { protocol: '', hostname: '' };
  if (!/^https?:$/.test(protocol)) return 'The address must start with https:// or http://.';
  if (protocol === 'http:' && !OWN_NETWORK.test(hostname)) return 'Use https:// for this address. http:// is only for a computer on your own network.';
  return null;
}

export async function answerOnline(keeper: KeeperConfig, key: string, turns: Turn[], ask: Ask): Promise<Reply> {
  const refused = refusal(keeper.ai.url);
  if (refused) throw new Error(refused);
  const persona = personaOf(keeper.persona);
  const caps = levelOf(keeper.level);
  const system = fill(data.system, {
    name: keeper.name, app: ask.app, because: ask.because, persona: `${persona.name}. ${persona.about}`,
    time: ask.at.toLocaleString('en-GB', { weekday: 'long', hour: '2-digit', minute: '2-digit' }),
    level: caps.level, levelName: caps.name, used: ask.passesToday, perDay: caps.passesPerDay, maxPass: caps.maxPass,
    goals: keeper.goals.trim() || 'none given', memory: keeper.memory.join('; ') || 'none',
  });
  const response = await fetch(`${keeper.ai.url.trim().replace(/\/+$/, '')}/chat/completions`, {
    method: 'POST',
    // A redirect could carry the conversation to another server.
    redirect: 'error',
    headers: { 'content-type': 'application/json', ...(key && { authorization: `Bearer ${key}` }) },
    body: JSON.stringify({
      model: keeper.ai.model,
      messages: [
        { role: 'system', content: system },
        ...turns.map(t => ({ role: t.from === 'you' ? 'user' : 'assistant', content: t.text })),
      ],
    }),
    signal: AbortSignal.timeout(20_000),
  });
  if (!response.ok) throw new Error(`The AI service answered ${response.status}.`);
  const body = (await response.json()) as { choices?: { message?: { content?: string } }[] };
  return parseReply(body.choices?.[0]?.message?.content ?? '', keeper, ask.passesToday);
}

export const withNote = (keeper: KeeperConfig, note: string): KeeperConfig =>
  ({ ...keeper, memory: [...keeper.memory.filter(m => m.toLowerCase() !== note.toLowerCase()), note].slice(-KEEP_NOTES) });

export async function answer(keeper: KeeperConfig, readKey: () => Promise<string>, turns: Turn[], ask: Ask): Promise<Reply> {
  if (!keeper.aiOn || !keeper.ai.url.trim()) return answerOffline(keeper, turns, ask);
  try {
    return await answerOnline(keeper, await readKey(), turns, ask);
  } catch {
    return answerOffline(keeper, turns, ask);
  }
}
