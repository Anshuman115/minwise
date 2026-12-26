import { dayKey, type Live, type Rule } from './engine';
import type { KeeperConfig } from './keeper';
import { emptySites, type SiteSettings } from './sites';

export type Preset = { id: string; name: string; focusMin: number; breakMin: number; rounds: number; targets: string[] };
export type Today = { key: string; usage: Record<string, number> };
export type LogKind = 'pass' | 'hold' | 'leave' | 'emergency' | 'session';
export type LogEntry = { at: number; kind: LogKind; target: string; minutes: number; why?: string };
export type Prefs = { goalMin: number; welcomed: boolean; showLines: boolean; lines: string[] };

export type Data = {
  rules: Rule[];
  sites: SiteSettings;
  live: Live;
  today: Today;
  /** Finished days, by day key. */
  days: Record<string, Record<string, number>>;
  log: LogEntry[];
  /** The API key is kept apart, see secret.ts. */
  keeper: KeeperConfig;
  presets: Preset[];
  prefs: Prefs;
};

export const KEEP_DAYS = 120;

export const defaults = (): Data => ({
  rules: [],
  sites: structuredClone(emptySites),
  live: { passes: {}, holds: {}, emergencyUntil: 0, session: null },
  today: { key: dayKey(), usage: {} },
  days: {},
  log: [],
  keeper: { name: 'Keeper', persona: 'calm', level: 3, goals: '', memory: [], aiOn: false, ai: { url: '', model: '', key: '' } },
  presets: [],
  prefs: {
    goalMin: 90,
    welcomed: false,
    showLines: true,
    lines: ['What did you open this for?', 'Ten minutes is a walk around the block.', 'Pick one thing, then close the tab.'],
  },
});

export async function load<K extends keyof Data>(...keys: K[]): Promise<Pick<Data, K>> {
  const base = defaults();
  const wanted = Object.fromEntries(keys.map(k => [k, base[k]])) as Pick<Data, K>;
  return (await chrome.storage.local.get(wanted)) as Pick<Data, K>;
}

export const save = (patch: Partial<Data>): Promise<void> => chrome.storage.local.set(patch);

/** Reads, changes and writes one key without another writer in this context slipping in between. */
let queue: Promise<unknown> = Promise.resolve();
export function change<K extends keyof Data>(key: K, edit: (value: Data[K]) => Data[K]): Promise<Data[K]> {
  const run = queue.then(async () => {
    const next = edit((await load(key))[key]);
    await save({ [key]: next } as Partial<Data>);
    return next;
  });
  queue = run.catch(() => undefined);
  return run;
}

export const usageNow = (today: Today): Record<string, number> => (today.key === dayKey() ? today.usage : {});

export function record(entry: Omit<LogEntry, 'at'>): Promise<LogEntry[]> {
  const at = Date.now();
  return change('log', log => [...log.filter(e => e.at > at - KEEP_DAYS * 86_400_000), { ...entry, at }]);
}

export const passesToday = (log: LogEntry[]): number => {
  const start = new Date().setHours(0, 0, 0, 0);
  return log.filter(e => e.kind === 'pass' && e.at >= start).length;
};

/** Not randomUUID: the picker also runs on plain http pages, where that does not exist. */
export const newId = (): string => crypto.getRandomValues(new Uint32Array(1))[0]!.toString(36);

export const myHours: Rule['windows'] = [
  { days: [0, 1, 2, 3, 4, 5, 6], start: 570, end: 660 },
  { days: [0, 1, 2, 3, 4, 5, 6], start: 1155, end: 1380 },
  { days: [0, 1, 2, 3, 4, 5, 6], start: 1425, end: 180 },
];
