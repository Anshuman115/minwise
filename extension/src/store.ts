import limits from '../../shared/limits.json';
import lines from '../../shared/lines.json';
import { within } from './action';
import { dayKey, type Live, type Plan, type Rule } from './engine';
import type { KeeperConfig } from './keeper';
import { emptySites, type SiteSettings } from './sites';

export type Preset = Plan & { id: string; name: string; targets: string[] };
export type Usage = Record<string, number>;
/** `quarters` holds the seconds in each quarter of an hour, for the line of the day. Data from before version 1.3.0 has none. */
type Today = { key: string; usage: Usage; quarters?: Record<string, number> };
export type LogEntry = {
  at: number;
  /** A hold with no minutes is a no that left the chat open. */
  kind: 'pass' | 'hold';
  target: string;
  minutes: number;
  byAi?: boolean;
};
export type Prefs = { goalMin: number; welcomed: boolean; showLines: boolean; lines: string[] };

export type Data = {
  rules: Rule[];
  sites: SiteSettings;
  live: Live;
  today: Today;
  days: Record<string, Usage>;
  log: LogEntry[];
  /** The API key is kept apart, see secret.ts. */
  keeper: KeeperConfig;
  presets: Preset[];
  prefs: Prefs;
};

export const defaults = (): Data => ({
  rules: [],
  sites: structuredClone(emptySites),
  live: { passes: {}, holds: {}, session: null },
  today: { key: dayKey(), usage: {} },
  days: {},
  log: [],
  keeper: { name: 'Keeper', level: limits.level, goals: '', memory: [], aiOn: false, ai: { url: '', model: '' } },
  presets: [],
  prefs: {
    goalMin: limits.goal,
    welcomed: false,
    showLines: true,
    lines,
  },
});

export async function load<K extends keyof Data>(...keys: K[]): Promise<Pick<Data, K>> {
  const base = defaults();
  const wanted = Object.fromEntries(keys.map(k => [k, base[k]])) as Pick<Data, K>;
  return (await chrome.storage.local.get(wanted)) as Pick<Data, K>;
}

export const save = (patch: Partial<Data>): Promise<void> => chrome.storage.local.set(patch);

export async function follow<K extends keyof Data>(keys: K[], seen: (data: Pick<Data, K>) => void): Promise<void> {
  let data = await load(...keys);
  chrome.storage.onChanged.addListener((changes, area) => {
    if (area !== 'local') return;
    const fresh = keys.filter(k => k in changes);
    if (!fresh.length) return;
    data = { ...data, ...Object.fromEntries(fresh.map(k => [k, changes[k]!.newValue])) };
    seen(data);
  });
  seen(data);
}

let queue: Promise<unknown> = Promise.resolve();
/** Changes wait for each other. One that gets no answer from the storage fails, so the ones behind it still run. */
export function update<K extends keyof Data>(keys: K[], edit: (data: Pick<Data, K>) => Partial<Pick<Data, K>>): Promise<void> {
  const run = async () => within(save(edit(await within(load(...keys))) as Partial<Data>));
  const mine = queue.then(run, run);
  queue = mine;
  return mine;
}

export const change = <K extends keyof Data>(key: K, edit: (value: Data[K]) => Data[K]): Promise<void> =>
  update([key], data => ({ [key]: edit(data[key]) }) as unknown as Partial<Pick<Data, K>>);

const isNow = (today: Today, now: number) => today.key === dayKey(new Date(now));
export const usageNow = (today: Today, now = Date.now()): Usage => (isNow(today, now) ? today.usage : {});
export const quartersNow = (today: Today, now = Date.now()): Record<string, number> => (isNow(today, now) && today.quarters) || {};

/** Not randomUUID: the picker also runs on plain http pages, where that does not exist. */
export const newId = (): string => crypto.getRandomValues(new Uint32Array(1))[0]!.toString(36);
