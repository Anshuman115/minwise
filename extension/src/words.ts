import { clockAt, DAY_MIN, MIN, type Rule, type Verdict, type Window } from './engine';

export const hhmm = (minute: number): string =>
  `${String(Math.floor(minute / 60) % 24).padStart(2, '0')}:${String(minute % 60).padStart(2, '0')}`;

const time = new Intl.DateTimeFormat(undefined, { hour: 'numeric', minute: '2-digit', timeZone: 'UTC' });
/** "6 pm" and "6:30 pm" on a 12-hour clock, never broken across lines, the clock's own form such as "18:00" otherwise. */
export function timeText(minute: number): string {
  const at = (minute % DAY_MIN) * MIN;
  const parts = Object.fromEntries(time.formatToParts(at).map(p => [p.type, p.value]));
  if (!parts.dayPeriod) return time.format(at);
  return `${parts.hour}${parts.minute === '00' ? '' : `:${parts.minute}`}\u00a0${parts.dayPeriod.toLowerCase()}`;
}

export function span(minutes: number): string {
  const m = Math.round(minutes);
  if (m < 60) return `${m} min`;
  return m % 60 === 0 ? `${m / 60} h` : `${Math.floor(m / 60)} h ${m % 60} min`;
}

export const minutesUnit = (minutes: number): string => (minutes === 1 ? 'minute' : 'minutes');

/** What the two times of the hold come to. */
export const holdSays = (first: number, more: number): string => `${first} s gives 1 min, ${first + 4 * more} s gives 5 min.`;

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

export const DAY_NAMES = ['Sunday', 'Monday', 'Tuesday', 'Wednesday', 'Thursday', 'Friday', 'Saturday'];
/** Monday first, the way a week is read. */
export const WEEK = [1, 2, 3, 4, 5, 6, 0];

export const rangeText = (w: Window): string => (w.start === w.end ? 'all day' : `${timeText(w.start)} to ${timeText(w.end)}`);

function days(d: number[]): string {
  const key = [...d].sort().join('');
  if (key === '0123456') return 'every day';
  if (key === '12345') return 'on weekdays';
  if (key === '06') return 'on weekends';
  return `on ${list(WEEK.filter(n => d.includes(n)).map(n => DAY_NAMES[n]!))}`;
}

function hours(windows: Window[]): string {
  const groups = new Map<string, string[]>();
  for (const w of windows) {
    const when = days(w.days);
    groups.set(when, [...(groups.get(when) ?? []), rangeText(w)]);
  }
  return list([...groups].map(([when, times]) => `${list(times)} ${when}`));
}

/** The days on a line of their own. */
export function dayText(d: number[]): string {
  const key = [...d].sort().join('');
  if (key === '0123456') return 'Every day';
  if (key === '12345') return 'Monday to Friday';
  if (key === '06') return 'Weekends';
  return list(WEEK.filter(n => d.includes(n)).map(n => DAY_NAMES[n]!));
}

export function describe(rule: Rule): string {
  const what = rule.close === 'all' ? 'Whole site closes' : 'Feeds close';
  const limit = rule.limitMin === null ? '' : ` after ${span(rule.limitMin)} a day`;
  if (rule.when === 'always') return `${what}${limit || ' all the time'}.`;
  if (!rule.windows.length) return 'No hours set yet.';
  return `${what}${limit}, ${rule.when === 'during' ? '' : 'except '}${hours(rule.windows)}.`;
}

/** A moment in the coming days: "at 18:30", "at midnight", "tomorrow at 09:30", "on Monday at 09:30". */
export function moment(then: number, now: number): string {
  const { day, minute } = clockAt(then);
  const midnight = new Date(now).setHours(24, 0, 0, 0);
  if (then === midnight) return 'at midnight';
  const at = `at ${timeText(minute)}`;
  if (then < midnight) return at;
  return then < new Date(midnight).setHours(24, 0, 0, 0) ? `tomorrow ${at}` : `on ${DAY_NAMES[day]} ${at}`;
}

/** The same moment as it follows "until". */
export const until = (then: number, now: number): string => moment(then, now).replace(/^(at|on) /, '');

export function reason(v: Verdict, rules: Rule[], title: string): string {
  if (v.why === 'session') return `${title} is closed while you focus.`;
  const rule = rules.find(r => r.id === v.by);
  if (v.why === 'limit' && rule?.limitMin) return `Today's ${span(rule.limitMin)} ${rule.targets.length > 1 ? 'shared by this rule' : `for ${title}`} are used up.`;
  return `${v.close === 'feeds' ? `${title} feeds are` : `${title} is`} closed right now.`;
}
