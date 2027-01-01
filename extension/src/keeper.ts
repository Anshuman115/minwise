import data from '../../shared/keeper.json';
import limits from '../../shared/limits.json';

/** The Gatekeeper: an AI model decides who gets a pass. Without one, a feed opens after a long press. Mirrored by android Keeper.kt. */

export type Level = (typeof data.levels)[number];
type Action = 'ask' | 'pass' | 'hold';

export type KeeperConfig = {
  name: string;
  level: number;
  goals: string;
  memory: string[];
  aiOn: boolean;
  /** The key is kept apart, see secret.ts. */
  ai: { url: string; model: string };
  /** Absent in older settings and backups, so read them with [holdTimes]. */
  holdFirstSeconds?: number;
  holdMoreSeconds?: number;
};

export type Turn = { from: 'you'; text: string } | { from: 'keeper'; text: string; action: Action; minutes: number };
type Ask = { app: string; because: string; passesToday: number; at: Date };
export type Reply = { say: string; action: Action; minutes: number; remember: string | null };

export const { levels, quick, test } = data;
export const levelOf = (level: number): Level => data.levels[level - 1]!;

/** How long the hold takes for the first minute and for each one after it. */
export const holdTimes = (keeper: Pick<KeeperConfig, 'holdFirstSeconds' | 'holdMoreSeconds'>) => ({
  first: keeper.holdFirstSeconds ?? limits.holdFirstSeconds,
  more: keeper.holdMoreSeconds ?? limits.holdMoreSeconds,
});

type HoldTimes = ReturnType<typeof holdTimes>;

/** Without an AI, a pass opens after holding a button: the more minutes, the longer the hold. */
export const holdSeconds = (minutes: number, { first, more }: HoldTimes): number => first + more * (minutes - 1);

/** What the two times of the hold come to. */
export const holdSays = (times: HoldTimes): string => `${times.first} s for 1 min, ${holdSeconds(5, times)} s for 5 min.`;

/** Only once it is set up. Until then a feed opens by holding, or nothing could open it. */
export const usesAi = ({ aiOn, ai }: KeeperConfig): boolean => aiOn && !!ai.url.trim() && !!ai.model.trim();

export const fill = (text: string, values: Record<string, string | number>) =>
  text.replace(/\{(\w+)\}/g, (all, key: string) => (key in values ? String(values[key]) : all));

export const greeting = (level: Level, app: string): string => fill(level.greet, { app });

/** The model said something, but not in the form the prompt asks for. */
class Unreadable extends Error {
  constructor() {
    super(data.messages.unreadable);
  }
}

/** How a turn goes back to the model. Its own replies keep the JSON form, or it copies the plain text and stops writing JSON. */
export const sent = (turn: Turn): string =>
  turn.from === 'you' ? turn.text : JSON.stringify({ say: turn.text, action: turn.action, minutes: turn.minutes });

/** The last JSON object that is an answer. A model may think aloud before it, with braces of its own. */
function answerIn(content: string) {
  // Some models break a line inside a sentence, which JSON does not allow.
  const text = content.replace(/[\u0000-\u001f]+/g, ' ');
  for (let from = text.lastIndexOf('{'); from >= 0; from = from ? text.lastIndexOf('{', from - 1) : -1) {
    for (let to = text.indexOf('}', from); to >= 0; to = text.indexOf('}', to + 1)) {
      let json: Record<string, unknown>;
      try {
        json = JSON.parse(text.slice(from, to + 1));
      } catch {
        continue;
      }
      const { say } = json;
      const action = typeof json.action === 'string' ? json.action.trim().toLowerCase() : '';
      if (typeof say === 'string' && say.trim() && (action === 'ask' || action === 'pass' || action === 'hold')) return { ...json, say, action: action as Action };
      break;
    }
  }
  throw new Unreadable();
}

/** Turns model output into a reply. A pass is never longer than an hour, whatever the model says. */
export function parseReply(content: string): Reply {
  const { say, action, minutes, remember }: { say: string; action: Action; minutes?: unknown; remember?: unknown } = answerIn(content);
  const wanted = typeof minutes === 'number' && Number.isFinite(minutes) ? Math.round(minutes) : limits.unsaidPass;
  return {
    say: say.trim(),
    action,
    minutes: action === 'pass' ? Math.max(1, Math.min(wanted, limits.maxPass)) : 0,
    remember: typeof remember === 'string' && remember.trim() ? remember.trim().slice(0, limits.noteLength) : null,
  };
}

const OWN_NETWORK = new RegExp(data.ownNetwork, 'i');

/** Why an address cannot be used, or null. Without https, the key and the conversation can be read on the way. */
export function refusal(address: string): string | null {
  const { protocol, hostname } = URL.canParse(address.trim()) ? new URL(address.trim()) : { protocol: '', hostname: '' };
  if (!/^https?:$/.test(protocol)) return data.messages.badAddress;
  if (protocol === 'http:' && !OWN_NETWORK.test(hostname)) return data.messages.notEncrypted;
  return null;
}

/** What the service says to a request. `notFound` is why there is nothing at that address. */
async function request(address: string, key: string, path: string, init: RequestInit, notFound = fill(data.messages.status, { n: 404 })): Promise<Response> {
  const refused = refusal(address);
  if (refused) throw new Error(refused);
  const response = await fetch(`${address.trim().replace(/\/+$/, '')}/${path}`, {
    ...init,
    // A redirect could carry the key and the conversation to another server.
    redirect: 'error',
    headers: { ...init.headers, ...(key && { authorization: `Bearer ${key}` }) },
  });
  if (response.ok) return response;
  const { status } = response;
  throw new Error(status === 401 ? data.messages.badKey : status === 404 ? notFound : fill(data.messages.status, { n: status }));
}

/** The names in a service's list of models. Empty when it is not such a list. */
export function modelsIn(body: string): string[] {
  let json: unknown;
  try {
    json = JSON.parse(body);
  } catch {
    return [];
  }
  const list = Array.isArray(json) ? json : (json as { data?: unknown } | null)?.data;
  if (!Array.isArray(list)) return [];
  const names = (list as ({ id?: unknown } | null)[]).map(m => m?.id).filter((id): id is string => typeof id === 'string' && !!id.trim());
  return [...new Set(names)].map(name => ({ name, by: name.toLowerCase() })).sort((a, b) => (a.by < b.by ? -1 : a.by > b.by ? 1 : 0)).map(m => m.name);
}

/** The models the service offers. */
export async function modelsOnline(address: string, key: string, signal: AbortSignal): Promise<string[]> {
  const models = modelsIn(await (await request(address, key, 'models', { signal }, data.messages.noModels)).text());
  if (!models.length) throw new Error(data.messages.noModels);
  return models;
}

/** The models whose name has every word of `query` in it. */
export function matching(models: string[], query: string): string[] {
  const words = query.toLowerCase().split(/\s+/);
  return models.filter(model => words.every(word => model.toLowerCase().includes(word)));
}

/**
 * One answer from the model. `chat` is a random ID, the same for every message of one conversation. Some services refuse a
 * request without it. An answer that cannot be read is asked for once more, within the same time limit.
 */
export async function answerOnline(keeper: KeeperConfig, key: string, chat: string, turns: Turn[], ask: Ask, signal: AbortSignal): Promise<Reply> {
  const level = levelOf(keeper.level);
  const system = fill(data.system, {
    name: keeper.name, app: ask.app, because: ask.because, voice: level.voice,
    time: ask.at.toLocaleString('en-GB', { weekday: 'long', hour: '2-digit', minute: '2-digit' }),
    level: level.level, levelName: level.name, used: ask.passesToday, next: ask.passesToday + 1, maxPass: limits.maxPass,
    goals: keeper.goals.trim() || 'none given', memory: keeper.memory.join('; ') || 'none',
  });
  const messages = [
    { role: 'system', content: system },
    ...turns.map(t => ({ role: t.from === 'you' ? 'user' : 'assistant', content: sent(t) })),
  ];
  const complete = async (): Promise<string> => {
    const response = await request(keeper.ai.url, key, 'chat/completions', {
      method: 'POST',
      headers: { 'content-type': 'application/json', 'x-session-id': chat },
      body: JSON.stringify({ model: keeper.ai.model, messages }),
      signal,
    });
    const body = (await response.json()) as { choices?: { message?: { content?: string | null } }[] };
    return body.choices?.[0]?.message?.content ?? '';
  };
  const first = await complete();
  try {
    return parseReply(first);
  } catch (error) {
    if (!(error instanceof Unreadable)) throw error;
  }
  if (first.trim()) messages.push({ role: 'assistant', content: first });
  messages.push({ role: 'user', content: data.again });
  return parseReply(await complete());
}

export const withNote = (keeper: KeeperConfig, note: string): KeeperConfig =>
  ({ ...keeper, memory: [...keeper.memory.filter(m => m.toLowerCase() !== note.toLowerCase()), note].slice(-limits.keepNotes) });

/** Why there is no answer, in words for the user. */
export function failure(error: unknown): string {
  if (!(error instanceof Error)) return String(error);
  if (error.name === 'TimeoutError') return fill(data.messages.timeout, { n: limits.aiSeconds });
  if (error instanceof TypeError) return data.messages.unreachable;
  return error instanceof SyntaxError ? data.messages.unreadable : error.message;
}
