import { DAY_MIN, flipIn, type Clock, type Rule, type Verdict, type Window } from './engine';

/** For time inputs. */
export const hhmm = (minute: number): string =>
  `${String(Math.floor(minute / 60) % 24).padStart(2, '0')}:${String(minute % 60).padStart(2, '0')}`;

const time = new Intl.DateTimeFormat(undefined, { hour: 'numeric', minute: '2-digit', timeZone: 'UTC' });
/** For reading. 12 or 24 hours, whichever the browser uses. */
export const timeText = (minute: number): string => time.format((minute % 1440) * 60_000);

export function span(minutes: number): string {
  const m = Math.round(minutes);
  if (m < 60) return `${m} min`;
  return m % 60 === 0 ? `${m / 60} h` : `${Math.floor(m / 60)} h ${m % 60} min`;
}

export function countdown(ms: number): string {
  const s = Math.max(0, Math.ceil(ms / 1000));
  const h = Math.floor(s / 3600);
  const mm = String(Math.floor(s / 60) % 60);
  const ss = String(s % 60).padStart(2, '0');
  return h ? `${h}:${mm.padStart(2, '0')}:${ss}` : `${mm}:${ss}`;
}

export function list(items: string[]): string {
  return items.length < 2 ? (items[0] ?? '') : `${items.slice(0, -1).join(', ')} and ${items.at(-1)}`;
}

const DAY = ['Sunday', 'Monday', 'Tuesday', 'Wednesday', 'Thursday', 'Friday', 'Saturday'];

export function days(d: number[]): string {
  const key = [...d].sort().join('');
  if (key === '0123456') return 'every day';
  if (key === '12345') return 'on weekdays';
  if (key === '06') return 'on weekends';
  return `on ${list([...d].sort((a, b) => ((a + 6) % 7) - ((b + 6) % 7)).map(n => DAY[n]!))}`;
}

function hours(windows: Window[]): string {
  const groups = new Map<string, string[]>();
  for (const w of windows) {
    const when = days(w.days);
    groups.set(when, [...(groups.get(when) ?? []), w.start === w.end ? 'all day' : `${timeText(w.start)} to ${timeText(w.end)}`]);
  }
  return list([...groups].map(([when, times]) => `${list(times)} ${when}`));
}

export function describe(rule: Rule): string {
  const what = rule.close === 'all' ? 'Whole site closes' : 'Feeds close';
  const limit = rule.limitMin === null ? '' : ` after ${span(rule.limitMin)} a day`;
  if (rule.when === 'always') return `${what}${limit || ' all the time'}.`;
  if (!rule.windows.length) return 'No hours set yet.';
  return `${what}${limit}, ${rule.when === 'during' ? '' : 'except '}${hours(rule.windows)}.`;
}

/** Local time at which a closed target opens on its own, as words. Null when it does not. */
export function opensAt(v: Verdict, rules: Rule[], at: Clock): string | null {
  const rule = rules.find(r => r.id === v.by);
  if (!rule) return null;
  const waits: number[] = [];
  if (rule.when !== 'always') {
    const flip = flipIn(rule.windows, at.day, at.minute);
    if (flip !== null) waits.push(flip);
  }
  if (rule.limitMin !== null) waits.push(DAY_MIN - at.minute);
  if (!waits.length) return null;
  const wait = Math.min(...waits);
  const then = at.minute + wait;
  if (then === DAY_MIN) return 'at midnight';
  if (then < DAY_MIN) return `at ${timeText(then)}`;
  const ahead = Math.floor(then / DAY_MIN);
  return `${ahead === 1 ? 'tomorrow' : `on ${DAY[(at.day + ahead) % 7]}`} at ${timeText(then)}`;
}

export function reason(v: Verdict, rules: Rule[], title: string): string {
  if (v.why === 'session') return `${title} is closed while you focus.`;
  const rule = rules.find(r => r.id === v.by);
  if (v.why === 'limit' && rule?.limitMin) return `Today's ${span(rule.limitMin)} ${rule.targets.length > 1 ? 'shared by this rule' : `for ${title}`} are used up.`;
  return `${v.close === 'feeds' ? `${title} feeds are` : `${title} is`} closed right now.`;
}
