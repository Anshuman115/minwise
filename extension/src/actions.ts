/** Everything that can happen to the live state, each with its log entry, in one write. Mirrored by android Model.kt. */
import { clockAt, dayKey, focusedMin, MIN, phaseAt, sessionMs, type Live, type Plan } from './engine';
import { change, update, type Data, type LogEntry, type Usage } from './store';

const DAY_MS = 86_400_000;
const KEEP_DAYS = 120;
const WHY_LENGTH = 80;
/** This many noes within this time pause the chat. */
const NOES = 3;
const NOES_WITHIN_MS = 10 * MIN;

type State = Pick<Data, 'live' | 'log'>;
type Happening = Omit<LogEntry, 'at'>;

const act = (step: (state: State, now: number) => State): Promise<void> => update(['live', 'log'], state => step(state, Date.now()));

const logged = ({ log }: State, entry: LogEntry): LogEntry[] => [...log.filter(e => e.at > entry.at - KEEP_DAYS * DAY_MS), entry];
const next = (state: State, now: number, live: Partial<Live>, happening: Happening): State => ({
  live: { ...state.live, ...live },
  log: logged(state, { ...happening, why: happening.why?.slice(0, WHY_LENGTH), at: now }),
});
const only = (live: Partial<Live>): Promise<void> => change('live', l => ({ ...l, ...live }));

function withoutSession(state: State, now: number): State {
  const { session } = state.live;
  if (!session) return state;
  const minutes = focusedMin(session, now);
  const live = { ...state.live, session: null };
  if (!minutes) return { ...state, live };
  const at = Math.min(now, session.startedAt + sessionMs(session));
  return { live, log: logged(state, { at, kind: 'session', target: '', minutes }) };
}

export const givePass = (target: string, minutes: number, why?: string): Promise<void> => act((s, now) =>
  next(s, now, { passes: { ...s.live.passes, [target]: now + minutes * MIN }, holds: { ...s.live.holds, [target]: 0 } }, { kind: 'pass', target, minutes, why }));

/** Whether one more no pauses the chat. A pass or a pause starts the count again. */
export function pauses(log: LogEntry[], target: string, now: number): boolean {
  const recent = log.filter(e => e.target === target && e.at > now - NOES_WITHIN_MS);
  const fresh = recent.findLastIndex(e => e.kind === 'pass' || (e.kind === 'hold' && e.minutes > 0)) + 1;
  return recent.slice(fresh).filter(e => e.kind === 'hold').length >= NOES - 1;
}

export const refuse = (target: string, pauseMin: number, why: string): Promise<void> => act((s, now) => {
  const minutes = pauses(s.log, target, now) ? pauseMin : 0;
  return next(s, now, minutes ? { holds: { ...s.live.holds, [target]: now + minutes * MIN } } : {}, { kind: 'hold', target, minutes, why });
});

export const turnBack = (target: string): Promise<void> => act((s, now) => next(s, now, {}, { kind: 'leave', target, minutes: 0 }));

export const endPass = (target: string): Promise<void> => change('live', l => ({ ...l, passes: { ...l.passes, [target]: 0 } }));
export const startSession = (plan: Plan, targets: string[]): Promise<void> => only({ session: { ...plan, targets, startedAt: Date.now() } });
export const endSession = (): Promise<void> => act(withoutSession);
export const settleSession = (): Promise<void> => act((s, now) =>
  s.live.session && phaseAt(s.live.session, now).phase === 'done' ? withoutSession(s, now) : s);

export const addUse = (site: string, seconds: number): Promise<void> => update(['today', 'days'], ({ today, days }) => {
  const key = dayKey();
  const { usage, quarters = {} } = today.key === key ? today : { usage: {} as Usage };
  const quarter = Math.floor(clockAt().minute / 15);
  const patch = { today: { key, usage: { ...usage, [site]: (usage[site] ?? 0) + seconds }, quarters: { ...quarters, [quarter]: (quarters[quarter] ?? 0) + seconds } } };
  if (today.key === key) return patch;
  const oldest = dayKey(new Date(Date.now() - KEEP_DAYS * DAY_MS));
  return { ...patch, days: Object.fromEntries(Object.entries({ ...days, [today.key]: today.usage }).filter(([day]) => day >= oldest)) };
});

/** Passes the AI gave today. Those earned by holding the button have no reason and do not count. */
export const passesToday = (log: LogEntry[]): number => {
  const start = new Date().setHours(0, 0, 0, 0);
  return log.filter(e => e.kind === 'pass' && e.why && e.at >= start).length;
};
