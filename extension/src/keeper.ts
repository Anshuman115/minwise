import data from '../../shared/keeper.json';

/** The Gatekeeper: an AI model decides who gets a pass. Without one, a feed opens after a long press. Mirrored by android Keeper.kt. */

type Persona = (typeof data.personas)[number];
type Level = (typeof data.levels)[number];
type Action = 'ask' | 'pass' | 'hold';

const KEEP_NOTES = 20;
const NOTE_LENGTH = 160;
const TIMEOUT_MS = 20_000;
const UNREADABLE = 'The model answered in a form Minwise cannot read.';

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

/** Without an AI, a pass is earned by holding a button: nothing for 5 seconds, then slowly, then faster after a minute. */
export function snoozeMinutes(heldSeconds: number): number {
  if (heldSeconds < 5) return 0;
  const earned = heldSeconds < 60 ? 60 + (heldSeconds - 5) * 5 : 335 + (heldSeconds - 60) * 20;
  return Math.min(data.maxPass, Math.floor(earned / 60));
}

export const usesAi = (keeper: KeeperConfig): boolean => keeper.aiOn && !!keeper.ai.url.trim();

export const fill = (text: string, values: Record<string, string | number>) =>
  text.replace(/\{(\w+)\}/g, (all, key: string) => (key in values ? String(values[key]) : all));

export const greeting = (keeper: KeeperConfig, app: string): string => fill(personaOf(keeper.persona).greet, { app });

/** Turns model output into a reply. A pass is never longer than an hour, whatever the model says. */
export function parseReply(content: string): Reply {
  const json = JSON.parse(content.slice(content.indexOf('{'), content.lastIndexOf('}') + 1)) as Record<string, unknown>;
  const { say, action, minutes, remember } = json;
  if (typeof say !== 'string' || !say.trim() || (action !== 'ask' && action !== 'pass' && action !== 'hold')) {
    throw new Error(UNREADABLE);
  }
  const wanted = typeof minutes === 'number' && Number.isFinite(minutes) ? Math.round(minutes) : data.defaultMinutes;
  return {
    say: say.trim(),
    action,
    minutes: action === 'pass' ? Math.max(1, Math.min(wanted, data.maxPass)) : 0,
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

/** One answer from the model. `chat` is a random ID, the same for every message of one conversation. Some services refuse a request without it. */
export async function answerOnline(keeper: KeeperConfig, key: string, chat: string, turns: Turn[], ask: Ask): Promise<Reply> {
  const refused = refusal(keeper.ai.url);
  if (refused) throw new Error(refused);
  const persona = personaOf(keeper.persona);
  const level = levelOf(keeper.level);
  const system = fill(data.system, {
    name: keeper.name, app: ask.app, because: ask.because, persona: `${persona.name}. ${persona.about}`,
    time: ask.at.toLocaleString('en-GB', { weekday: 'long', hour: '2-digit', minute: '2-digit' }),
    level: level.level, levelName: level.name, used: ask.passesToday, next: ask.passesToday + 1, maxPass: data.maxPass,
    goals: keeper.goals.trim() || 'none given', memory: keeper.memory.join('; ') || 'none',
  });
  const response = await fetch(`${keeper.ai.url.trim().replace(/\/+$/, '')}/chat/completions`, {
    method: 'POST',
    // A redirect could carry the conversation to another server.
    redirect: 'error',
    headers: { 'content-type': 'application/json', 'x-session-id': chat, ...(key && { authorization: `Bearer ${key}` }) },
    body: JSON.stringify({
      model: keeper.ai.model,
      messages: [
        { role: 'system', content: system },
        ...turns.map(t => ({ role: t.from === 'you' ? 'user' : 'assistant', content: t.text })),
      ],
    }),
    signal: AbortSignal.timeout(TIMEOUT_MS),
  });
  if (!response.ok) throw new Error(`The AI service answered ${response.status}.`);
  const body = (await response.json()) as { choices?: { message?: { content?: string } }[] };
  return parseReply(body.choices?.[0]?.message?.content ?? '');
}

export const withNote = (keeper: KeeperConfig, note: string): KeeperConfig =>
  ({ ...keeper, memory: [...keeper.memory.filter(m => m.toLowerCase() !== note.toLowerCase()), note].slice(-KEEP_NOTES) });

/** Why there is no answer, in words for the user. */
export function failure(error: unknown): string {
  if (!(error instanceof Error)) return String(error);
  if (error.name === 'TimeoutError') return `No answer within ${TIMEOUT_MS / 1000} seconds.`;
  if (error instanceof TypeError) return 'Could not reach the AI service. Check your connection and the address.';
  return error instanceof SyntaxError ? UNREADABLE : error.message;
}
