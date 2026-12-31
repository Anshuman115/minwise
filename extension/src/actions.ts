/** Everything that can happen to the live state, a pass or a no with its log entry in one write. Mirrored by android Model.kt. */
import limits from '../../shared/limits.json';
import { clockAt, dayKey, MIN, phaseAt, type Live, type Plan } from './engine';
import { change, update, type Data, type LogEntry, type Usage } from './store';

const DAY_MS = 86_400_000;

type State = Pick<Data, 'live' | 'log'>;

const act = (step: (state: State, now: number) => State): Promise<void> => update(['live', 'log'], state => step(state, Date.now()));

/** Nothing looks back further than the start of today. */
const next = ({ live, log }: State, now: number, patch: Partial<Live>, happening: Omit<LogEntry, 'at'>): State => ({
  live: { ...live, ...patch },
  log: [...log.filter(e => e.at > now - DAY_MS), { ...happening, at: now }],
});

/** `byAi` is false for a pass earned by holding the button. */
export const givePass = (target: string, minutes: number, byAi: boolean): Promise<void> => act((s, now) =>
  next(s, now, { passes: { ...s.live.passes, [target]: now + minutes * MIN }, holds: { ...s.live.holds, [target]: 0 } }, { kind: 'pass', target, minutes, byAi }));

/** Whether one more no pauses the chat. A pass or a pause starts the count again. */
export function pauses(log: LogEntry[], target: string, now: number): boolean {
  const recent = log.filter(e => e.target === target && e.at > now - limits.noesWithinMin * MIN);
  const fresh = recent.findLastIndex(e => e.kind === 'pass' || (e.kind === 'hold' && e.minutes > 0)) + 1;
  return recent.slice(fresh).filter(e => e.kind === 'hold').length >= limits.noes - 1;
}

export const refuse = (target: string, pauseMin: number): Promise<void> => act((s, now) => {
  const minutes = pauses(s.log, target, now) ? pauseMin : 0;
  return next(s, now, minutes ? { holds: { ...s.live.holds, [target]: now + minutes * MIN } } : {}, { kind: 'hold', target, minutes });
});

export const endPass = (target: string): Promise<void> => change('live', l => ({ ...l, passes: { ...l.passes, [target]: 0 } }));
export const startSession = (plan: Plan, targets: string[]): Promise<void> =>
  change('live', l => ({ ...l, session: { ...plan, targets, startedAt: Date.now() } }));
export const endSession = (): Promise<void> => change('live', l => ({ ...l, session: null }));
export const settleSession = (): Promise<void> =>
  change('live', l => (l.session && phaseAt(l.session, Date.now()).phase === 'done' ? { ...l, session: null } : l));

export const addUse = (site: string, seconds: number): Promise<void> => update(['today', 'days'], ({ today, days }) => {
  const key = dayKey();
  const { usage, quarters = {} } = today.key === key ? today : { usage: {} as Usage };
  const quarter = Math.floor(clockAt().minute / 15);
  const patch = { today: { key, usage: { ...usage, [site]: (usage[site] ?? 0) + seconds }, quarters: { ...quarters, [quarter]: (quarters[quarter] ?? 0) + seconds } } };
  if (today.key === key) return patch;
  const oldest = dayKey(new Date(Date.now() - limits.keepDays * DAY_MS));
  return { ...patch, days: Object.fromEntries(Object.entries({ ...days, [today.key]: today.usage }).filter(([day]) => day >= oldest)) };
});

/** Passes the AI gave today. */
export const passesToday = (log: LogEntry[]): number => {
  const start = new Date().setHours(0, 0, 0, 0);
  return log.filter(e => e.kind === 'pass' && e.byAi && e.at >= start).length;
};
