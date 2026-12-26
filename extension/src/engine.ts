/** The rule model. Pure functions, mirrored by android Engine.kt and tested by shared/vectors.json. */

export type Window = { days: number[]; start: number; end: number };
export type Close = 'none' | 'feeds' | 'all';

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

export type Session = { targets: string[]; startedAt: number; focusMin: number; breakMin: number; rounds: number };

export type Live = {
  passes: Record<string, number>;
  holds: Record<string, number>;
  emergencyUntil: number;
  session: Session | null;
};

export type Clock = { now: number; day: number; minute: number };
export type Why = 'emergency' | 'session' | 'pass' | 'schedule' | 'limit' | null;
export type Verdict = { close: Close; why: Why; by: string | null };

export const MIN = 60_000;
export const DAY_MIN = 1440;
const WEEK_MIN = 7 * DAY_MIN;

export const clock = (at = new Date()): Clock => ({
  now: at.getTime(),
  day: at.getDay(),
  minute: at.getHours() * 60 + at.getMinutes(),
});

export const dayKey = (at = new Date()): string =>
  `${at.getFullYear()}-${String(at.getMonth() + 1).padStart(2, '0')}-${String(at.getDate()).padStart(2, '0')}`;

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

export const sessionMs = (s: Pick<Session, 'focusMin' | 'breakMin' | 'rounds'>): number =>
  (s.rounds * s.focusMin + (s.rounds - 1) * s.breakMin) * MIN;

export function phaseAt(s: Pick<Session, 'focusMin' | 'breakMin' | 'rounds'>, elapsedMs: number): Phase {
  if (elapsedMs >= sessionMs(s)) return { phase: 'done', round: s.rounds, leftMs: 0 };
  const focus = s.focusMin * MIN;
  const cycle = focus + s.breakMin * MIN;
  const round = Math.floor(elapsedMs / cycle) + 1;
  const into = elapsedMs % cycle;
  return into < focus
    ? { phase: 'focus', round, leftMs: focus - into }
    : { phase: 'break', round, leftMs: cycle - into };
}

export const scheduled = (rule: Rule, day: number, minute: number): boolean =>
  rule.when === 'always' || inWindows(rule.windows, day, minute) === (rule.when === 'during');

export const usedSeconds = (rule: Rule, usage: Record<string, number>): number =>
  rule.targets.reduce((sum, t) => sum + (usage[t] ?? 0), 0);

export function verdict(target: string, rules: Rule[], usage: Record<string, number>, live: Live, at: Clock): Verdict {
  if (live.emergencyUntil > at.now) return { close: 'none', why: 'emergency', by: null };
  const { session } = live;
  if (session?.targets.includes(target) && phaseAt(session, at.now - session.startedAt).phase === 'focus') {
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

/** Milliseconds until the verdict for `target` can change on its own while the target is in use. */
export function nextCheckMs(target: string, rules: Rule[], usage: Record<string, number>, live: Live, at: Clock): number | null {
  const waits: number[] = [];
  const until = (t: number | undefined) => {
    if (t !== undefined && t > at.now) waits.push(t - at.now);
  };
  until(live.emergencyUntil);
  until(live.passes[target]);
  if (live.session?.targets.includes(target)) {
    const left = phaseAt(live.session, at.now - live.session.startedAt).leftMs;
    if (left > 0) waits.push(left);
  }
  const intoMinute = at.now % MIN;
  for (const rule of rules) {
    if (!rule.on || !rule.targets.includes(target)) continue;
    if (rule.when !== 'always') {
      const flip = flipIn(rule.windows, at.day, at.minute);
      if (flip !== null) waits.push(flip * MIN - intoMinute);
    }
    if (rule.limitMin !== null) {
      const left = rule.limitMin * 60 - usedSeconds(rule, usage);
      waits.push(left > 0 ? left * 1000 : (DAY_MIN - at.minute) * MIN - intoMinute);
    }
  }
  return waits.length ? Math.max(250, Math.min(...waits)) : null;
}
