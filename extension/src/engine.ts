/** The rule model. Pure functions, mirrored by android Engine.kt and tested by shared/vectors.json. */

export type Window = { days: number[]; start: number; end: number };
type Close = 'none' | 'feeds' | 'all';

export type Rule = {
  id: string;
  name: string;
  on: boolean;
  targets: string[];
  close: 'feeds' | 'all';
  when: 'always' | 'during' | 'except';
  windows: Window[];
  limitMin: number | null;
};

export type Plan = { focusMin: number; breakMin: number; rounds: number };
type Session = Plan & { targets: string[]; startedAt: number };

export type Live = {
  passes: Record<string, number>;
  holds: Record<string, number>;
  emergencyUntil: number;
  session: Session | null;
};

type Clock = { now: number; day: number; minute: number };
type Why = 'emergency' | 'session' | 'pass' | 'schedule' | 'limit' | null;
export type Verdict = { close: Close; why: Why; by: string | null };

export const MIN = 60_000;
export const DAY_MIN = 1440;
const WEEK_MIN = 7 * DAY_MIN;

export const clockAt = (now = Date.now()): Clock => {
  const at = new Date(now);
  return { now, day: at.getDay(), minute: at.getHours() * 60 + at.getMinutes() };
};

export const dayKey = (at = new Date()): string =>
  `${at.getFullYear()}-${String(at.getMonth() + 1).padStart(2, '0')}-${String(at.getDate()).padStart(2, '0')}`;

const EVERY_DAY = [0, 1, 2, 3, 4, 5, 6];
export const MY_HOURS: Window[] = [
  { days: EVERY_DAY, start: 570, end: 660 },
  { days: EVERY_DAY, start: 1155, end: 1380 },
  { days: EVERY_DAY, start: 1425, end: 180 },
];

const length = (w: Window) => (w.end > w.start ? w.end - w.start : w.end - w.start + DAY_MIN);

export function inWindows(windows: Window[], day: number, minute: number): boolean {
  return windows.some(w => {
    const end = w.start + length(w);
    return (
      (w.days.includes(day) && minute >= w.start && minute < end) ||
      (w.days.includes((day + 6) % 7) && minute + DAY_MIN < end)
    );
  });
}

/** Minutes until `inWindows` changes, or null when it never does. */
export function flipIn(windows: Window[], day: number, minute: number): number | null {
  const at = day * DAY_MIN + minute;
  const active = inWindows(windows, day, minute);
  const waits = windows
    .flatMap(w => w.days.flatMap(d => [d * DAY_MIN + w.start, d * DAY_MIN + w.start + length(w)]))
    .map(edge => (((edge - at) % WEEK_MIN) + WEEK_MIN) % WEEK_MIN || WEEK_MIN)
    .sort((a, b) => a - b);
  for (const wait of waits) {
    const then = (at + wait) % WEEK_MIN;
    if (inWindows(windows, Math.floor(then / DAY_MIN), then % DAY_MIN) !== active) return wait;
  }
  return null;
}

export type Phase = { phase: 'focus' | 'break' | 'done'; round: number; leftMs: number };

export const sessionMs = (p: Plan): number => (p.rounds * p.focusMin + (p.rounds - 1) * p.breakMin) * MIN;

export function phaseAt(s: Session, now: number): Phase {
  const elapsed = now - s.startedAt;
  if (elapsed >= sessionMs(s)) return { phase: 'done', round: s.rounds, leftMs: 0 };
  const focus = s.focusMin * MIN;
  const cycle = focus + s.breakMin * MIN;
  const round = Math.floor(elapsed / cycle) + 1;
  const into = elapsed % cycle;
  return into < focus
    ? { phase: 'focus', round, leftMs: focus - into }
    : { phase: 'break', round, leftMs: cycle - into };
}

export function focusedMin(s: Session, now: number): number {
  const at = phaseAt(s, now);
  const current = at.phase === 'focus' ? Math.floor((s.focusMin * MIN - at.leftMs) / MIN) : s.focusMin;
  return (at.round - 1) * s.focusMin + current;
}

/** Stretches of a day in minutes, the end not included. */
export type Stretch = [from: number, to: number];

export function stretches(match: (minute: number) => boolean): Stretch[] {
  const found: Stretch[] = [];
  let from: number | null = null;
  for (let m = 0; m <= DAY_MIN; m++) {
    const on = m < DAY_MIN && match(m);
    if (on) from ??= m;
    else if (from !== null) {
      found.push([from, m]);
      from = null;
    }
  }
  return found;
}

export const scheduled = (rule: Rule, day: number, minute: number): boolean =>
  rule.when === 'always' || inWindows(rule.windows, day, minute) === (rule.when === 'during');

const usedSeconds = (rule: Rule, usage: Record<string, number>): number =>
  rule.targets.reduce((sum, t) => sum + (usage[t] ?? 0), 0);

export function verdict(target: string, rules: Rule[], usage: Record<string, number>, live: Live, at: Clock): Verdict {
  if (live.emergencyUntil > at.now) return { close: 'none', why: 'emergency', by: null };
  const { session } = live;
  if (session?.targets.includes(target) && phaseAt(session, at.now).phase === 'focus') {
    return { close: 'all', why: 'session', by: null };
  }
  if ((live.passes[target] ?? 0) > at.now) return { close: 'none', why: 'pass', by: null };

  let found: Verdict = { close: 'none', why: null, by: null };
  for (const rule of rules) {
    if (!rule.on || !rule.targets.includes(target) || !scheduled(rule, at.day, at.minute)) continue;
    if (rule.limitMin !== null && usedSeconds(rule, usage) < rule.limitMin * 60) continue;
    const next: Verdict = { close: rule.close, why: rule.limitMin === null ? 'schedule' : 'limit', by: rule.id };
    if (rule.close === 'all') return next;
    if (found.close === 'none') found = next;
  }
  return found;
}

/** Milliseconds to the next full hour. Nothing that counts in local time looks past it, because summer time moves the clock by one. */
const toFullHour = (at: Clock): number => (60 - at.minute % 60) * MIN - at.now % MIN;

/** When to look again because of the clock alone: at the end of a phase, and for the hours of the rules. */
function clockWaits(target: string, rules: Rule[], live: Live, at: Clock): number[] {
  const waits: number[] = [];
  if (live.session?.targets.includes(target)) {
    const left = phaseAt(live.session, at.now).leftMs;
    if (left > 0) waits.push(left);
  }
  for (const rule of rules) {
    if (!rule.on || !rule.targets.includes(target) || rule.when === 'always') continue;
    const flip = flipIn(rule.windows, at.day, at.minute);
    if (flip !== null) waits.push(Math.min(flip * MIN - at.now % MIN, toFullHour(at)));
  }
  return waits;
}

/** Milliseconds until the verdict for `target` can change on its own while the target is in use. */
export function nextCheckMs(target: string, rules: Rule[], usage: Record<string, number>, live: Live, at: Clock): number | null {
  const waits = clockWaits(target, rules, live, at);
  const until = (t: number | undefined) => {
    if (t !== undefined && t > at.now) waits.push(t - at.now);
  };
  until(live.emergencyUntil);
  until(live.passes[target]);
  for (const rule of rules) {
    if (!rule.on || !rule.targets.includes(target) || rule.limitMin === null) continue;
    const left = rule.limitMin * 60 - usedSeconds(rule, usage);
    waits.push(left > 0 ? left * 1000 : toFullHour(at));
  }
  return waits.length ? Math.max(250, Math.min(...waits)) : null;
}

const openness: Record<Close, number> = { none: 0, feeds: 1, all: 2 };

/**
 * When `target` opens further than it is now if nobody touches anything, as epoch milliseconds. Null when it is open,
 * or when only a change to the rules opens it. `clockOf` turns epoch milliseconds into local time.
 */
export function opensAt(
  target: string, rules: Rule[], usage: Record<string, number>, live: Live, at: Clock, clockOf: (now: number) => Clock = clockAt,
): number | null {
  const now = openness[verdict(target, rules, usage, live, at).close];
  if (now === 0) return null;
  const horizon = at.now + 8 * DAY_MIN * MIN;
  let then = at;
  let used = usage;
  while (then.now < horizon) {
    const next = clockOf(then.now + Math.min(toFullHour(then), ...clockWaits(target, rules, live, then)));
    if (next.day !== then.day) used = {};
    then = next;
    if (openness[verdict(target, rules, used, live, then).close] < now) return then.now;
  }
  return null;
}
