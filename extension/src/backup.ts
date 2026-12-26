import type { Rule, Window } from './engine';
import type { KeeperConfig } from './keeper';
import type { Region, Site, SiteSettings } from './sites';
import type { Data, Preset, Prefs } from './store';

/** One format for the extension and the Android app. Each applies the parts it understands. */
export type Backup = {
  format: 'minwise';
  version: 1;
  exportedAt: string;
  goalMin: number;
  keeper: Omit<KeeperConfig, 'ai'> & { ai: { url: string; model: string } };
  web?: { rules: Rule[]; sites: SiteSettings; presets: Preset[]; showLines: boolean; lines: string[] };
};

export type Restored = Pick<Data, 'keeper' | 'prefs'> & Partial<Pick<Data, 'rules' | 'sites' | 'presets'>>;

type Json = Record<string, unknown>;
type Guard<T> = (v: unknown) => v is T;

const obj = (v: unknown): v is Json => typeof v === 'object' && v !== null && !Array.isArray(v);
const str: Guard<string> = (v): v is string => typeof v === 'string';
const bool: Guard<boolean> = (v): v is boolean => typeof v === 'boolean';
const int = (min: number, max: number): Guard<number> => (v): v is number => Number.isInteger(v) && (v as number) >= min && (v as number) <= max;
const arr = <T>(g: Guard<T>): Guard<T[]> => (v): v is T[] => Array.isArray(v) && v.every(g);
const opt = <T>(g: Guard<T>): Guard<T | undefined> => (v): v is T | undefined => v === undefined || g(v);
const one = <T extends string>(...all: T[]): Guard<T> => (v): v is T => all.includes(v as T);
const map = <T>(g: Guard<T>): Guard<Record<string, T>> => (v): v is Record<string, T> => obj(v) && Object.values(v).every(g);
const shape = <T>(fields: { [K in keyof T]-?: Guard<T[K]> }): Guard<T> => (v): v is T =>
  obj(v) && Object.entries<Guard<unknown>>(fields).every(([k, g]) => g(v[k]));

/** Only the two shapes the picker writes: a fixed path, then its end. Any other pattern could take forever to match. */
const pattern: Guard<string> = (v): v is string => str(v) && v.length < 2000 && /^\^(?:[^\\.*+?^${}()|[\]]|\\[.*+?^${}()|[\]\\])*\(\?:\[\/?\?#\]\|\$\)$/.test(v);
/** Selectors go straight into a style sheet, so one that could close its rule or swallow the next one is refused. */
export const selector: Guard<string> = (v): v is string => {
  if (!str(v) || /[{};@]|\/\*/.test(v)) return false;
  const sheet = new CSSStyleSheet();
  sheet.replaceSync(`${v}{}`);
  return sheet.cssRules.length === 1;
};
const host: Guard<string> = (v): v is string => str(v) && /^[a-z0-9-]+(\.[a-z0-9-]+)+$/.test(v);

const isWindow = shape<Window>({ days: arr(int(0, 6)), start: int(0, 1439), end: int(0, 1439) });
const isRule = shape<Rule>({
  id: str, name: str, on: bool, targets: arr(str), close: one('feeds', 'all'), when: one('always', 'during', 'except'),
  windows: arr(isWindow), limitMin: (v): v is number | null => v === null || int(1, 1440)(v),
});
const isRegion = shape<Region>({
  id: str, title: str, path: opt(pattern), hide: arr(selector), note: opt(selector), first: opt(bool), off: opt(bool),
});
const isSite = shape<Site>({ id: str, title: str, hosts: arr(host), regions: arr(isRegion), custom: opt(bool) });
const isPreset = shape<Preset>({ id: str, name: str, focusMin: int(1, 240), breakMin: int(0, 60), rounds: int(1, 12), targets: arr(str) });
const isWeb = shape<NonNullable<Backup['web']>>({
  rules: arr(isRule), presets: arr(isPreset), showLines: bool, lines: arr(str),
  sites: shape<SiteSettings>({ on: arr(str), custom: arr(isSite), regions: map(bool), picked: map(arr(isRegion)) }),
});
const isKeeper = shape<Backup['keeper']>({
  name: str, persona: str, level: int(1, 5), goals: str, memory: arr(str), aiOn: bool, ai: shape({ url: str, model: str }),
});

export function toBackup(d: Pick<Data, 'rules' | 'sites' | 'presets' | 'keeper' | 'prefs'>, at: Date): Backup {
  const { ai, ...keeper } = d.keeper;
  return {
    format: 'minwise', version: 1, exportedAt: at.toISOString(), goalMin: d.prefs.goalMin,
    keeper: { ...keeper, ai: { url: ai.url, model: ai.model } },
    web: { rules: d.rules, sites: d.sites, presets: d.presets, showLines: d.prefs.showLines, lines: d.prefs.lines },
  };
}

/**
 * The key is stored apart and goes to whatever address is set, so a file never replaces an address in use.
 * An address that is new here waits until the user turns it on.
 */
function aiFrom(file: Backup['keeper'], mine: KeeperConfig): Pick<KeeperConfig, 'ai' | 'aiOn'> {
  const same = file.ai.url.trim() === mine.ai.url.trim();
  if (mine.ai.url.trim() && !same) return { ai: mine.ai, aiOn: mine.aiOn };
  return { ai: { url: file.ai.url, model: file.ai.model, key: '' }, aiOn: file.aiOn && same };
}

/** Checks everything before anything is written. Throws with words the user can act on. */
export function fromBackup(text: string, { prefs, keeper: mine }: { prefs: Prefs; keeper: KeeperConfig }): Restored {
  let data: unknown;
  try {
    data = JSON.parse(text);
  } catch {
    data = null;
  }
  if (!obj(data) || data.format !== 'minwise') throw new Error('This is not a Minwise backup. Nothing was changed.');
  if (data.version !== 1) throw new Error('This backup is from a newer Minwise. Update first, then import it again.');
  const { goalMin, keeper, web } = data;
  if (!int(5, 720)(goalMin) || !isKeeper(keeper)) throw new Error('The Gatekeeper settings in this backup are damaged. Nothing was changed.');
  if (web !== undefined && !isWeb(web)) throw new Error('The site rules in this backup are damaged. Nothing was changed.');
  return {
    keeper: { ...keeper, ...aiFrom(keeper, mine) },
    prefs: { ...prefs, goalMin, ...(web && { showLines: web.showLines, lines: web.lines }) },
    ...(web && { rules: web.rules, sites: web.sites, presets: web.presets }),
  };
}
