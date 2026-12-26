import { describe, expect, test } from 'bun:test';
import vectors from '../../shared/vectors.json';
import { flipIn, inWindows, nextCheckMs, phaseAt, verdict, type Live, type Phase, type Rule, type Verdict, type Window } from '../src/engine';
import { decide, minutesIn, parseReply, type Decision, type KeeperConfig } from '../src/keeper';

const windowsOf = (w: string | Window[]): Window[] => (typeof w === 'string' ? vectors.myHours : w);
const rulesOf = (rules: object[]): Rule[] =>
  (rules as (Rule & { windows: string | Window[] })[]).map(r => ({ ...r, windows: windowsOf(r.windows) }));
const liveOf = (state: object): Live => ({ passes: {}, holds: {}, emergencyUntil: 0, session: null, ...state });

describe('shared vectors', () => {
  for (const v of vectors.windows) test(`window: ${v.name}`, () => {
    const windows = windowsOf(v.windows);
    expect(inWindows(windows, v.day, v.minute)).toBe(v.active);
    expect(flipIn(windows, v.day, v.minute)).toBe(v.flipIn);
  });
  for (const v of vectors.verdicts) test(`verdict: ${v.name}`, () => {
    const got = verdict(v.target, rulesOf(v.rules), v.usage as Record<string, number>, liveOf(v.state), { now: 0, day: v.day, minute: v.minute });
    expect(got).toEqual({ close: v.close, why: v.why, by: v.by } as Verdict);
  });
  for (const v of vectors.phases) test(`phase: ${v.name}`, () => {
    expect(phaseAt(v.session, v.elapsedMs)).toEqual({ phase: v.phase, round: v.round, leftMs: v.leftMs } as Phase);
  });
  for (const v of vectors.minutes) test(`minutes: ${v.text}`, () => expect(minutesIn(v.text)).toBe(v.minutes));
  for (const v of vectors.decisions) test(`decision: ${v.name}`, () => {
    const { action, minutes, line } = decide(v.messages, v.level, v.passesToday, v.minute);
    expect({ action, minutes, line }).toEqual({ action: v.action, minutes: v.minutes, line: v.line } as Omit<Decision, 'asked'>);
  });
});

describe('next check', () => {
  const rule: Rule = { id: 'a', name: '', on: true, targets: ['x'], close: 'all', when: 'always', windows: [], limitMin: 10 };
  const at = { now: 30_000, day: 1, minute: 600 };
  test('waits for the rest of the limit', () => expect(nextCheckMs('x', [rule], { x: 540 }, liveOf({}), at)).toBe(60_000));
  test('a used limit waits for midnight', () => expect(nextCheckMs('x', [rule], { x: 600 }, liveOf({}), at)).toBe(840 * 60_000 - 30_000));
  test('a pass end comes first', () => expect(nextCheckMs('x', [rule], { x: 600 }, liveOf({ passes: { x: 35_000 } }), at)).toBe(5_000));
  test('nothing to wait for', () => expect(nextCheckMs('y', [rule], {}, liveOf({}), at)).toBeNull());
});

describe('model replies', () => {
  const keeper = { level: 3 } as KeeperConfig;
  test('a pass is capped by strictness', () =>
    expect(parseReply('{"say":"ok","action":"pass","minutes":600}', keeper, 0)).toMatchObject({ action: 'pass', minutes: 15 }));
  test('a pass past the daily count becomes a hold', () =>
    expect(parseReply('{"say":"ok","action":"pass","minutes":5}', keeper, 4)).toMatchObject({ action: 'hold', minutes: 5 }));
  test('text around the JSON is ignored', () =>
    expect(parseReply('```json\n{"say":"what for?","action":"ask"}\n```', keeper, 0).say).toBe('what for?'));
  test('an unknown action is refused', () => expect(() => parseReply('{"say":"x","action":"open"}', keeper, 0)).toThrow());
  test('prose is refused', () => expect(() => parseReply('sure, go ahead', keeper, 0)).toThrow());
});
