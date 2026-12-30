import { describe, expect, test } from 'bun:test';
import vectors from '../../shared/vectors.json';
import {
  DAY_MIN, flipIn, focusedMin, inWindows, MIN, MY_HOURS, nextCheckMs, opensAt, phaseAt, verdict,
  type Live, type Phase, type Rule, type Verdict, type Window,
} from '../src/engine';
import { pauses } from '../src/actions';
import { fromBackup, toBackup } from '../src/backup';
import { answerOnline, parseReply, refusal, sent, snoozeMinutes, type Turn } from '../src/keeper';
import { everythingUnder, onlyPath } from '../src/picked';
import { defaults, type LogEntry } from '../src/store';

const windowsOf = (w: string | Window[]): Window[] => (typeof w === 'string' ? MY_HOURS : w);
const rulesOf = (rules: object[]): Rule[] =>
  (rules as (Rule & { windows: string | Window[] })[]).map(r => ({ ...r, windows: windowsOf(r.windows) }));
const liveOf = (state: object): Live => ({ passes: {}, holds: {}, session: null, ...state });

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
    const session = { ...v.session, targets: [], startedAt: 0 };
    expect(phaseAt(session, v.elapsedMs)).toEqual({ phase: v.phase, round: v.round, leftMs: v.leftMs } as Phase);
    expect(focusedMin(session, v.elapsedMs)).toBe(v.focusedMin);
  });
  for (const v of vectors.nextChecks) test(`next check: ${v.name}`, () => {
    expect(nextCheckMs(v.target, rulesOf(v.rules), v.usage as Record<string, number>, liveOf(v.state), v)).toBe(v.waitMs);
  });
  for (const v of vectors.openings) test(`opens: ${v.name}`, () => {
    const clockOf = (now: number) => {
      const minutes = v.minute + Math.floor(now / MIN);
      return { now, day: (v.day + Math.floor(minutes / DAY_MIN)) % 7, minute: minutes % DAY_MIN };
    };
    expect(opensAt(v.target, rulesOf(v.rules), v.usage as Record<string, number>, liveOf(v.state), clockOf(0), clockOf)).toBe(v.opensInMs);
  });
  for (const v of vectors.addresses) test(`address: ${v.address}`, () => expect(refusal(v.address) === null).toBe(v.ok));
  for (const v of vectors.snoozes) test(`snooze: ${v.heldSeconds} s`, () => expect(snoozeMinutes(v.heldSeconds)).toBe(v.minutes));
  for (const v of vectors.replies) test(`reply: ${v.name}`, () => {
    const read = () => parseReply(v.content);
    if (v.reply) expect(read()).toMatchObject(v.reply);
    else expect(read).toThrow();
  });
  for (const v of vectors.turns) test(`goes back to the model: ${v.name}`, () => expect(sent(v.turn as Turn)).toBe(v.sent));
  for (const v of vectors.noes) test(`one more no: ${v.name}`, () => {
    const log = v.log.map(e => ({ kind: e.kind as LogEntry['kind'], target: e.target, minutes: e.minutes, at: -e.agoMin * MIN }));
    expect(pauses(log, 'x', 0)).toBe(v.pauses);
  });
});

describe('an answer that cannot be read', () => {
  const good = '{"say":"Fine.","action":"pass","minutes":5}';
  const talk = async (answers: string[]) => {
    const asked: { role: string; content: string }[][] = [];
    const server = Bun.serve({
      port: 0,
      fetch: async request => {
        const { messages } = await request.json();
        asked.push(messages);
        return Response.json({ choices: [{ message: { content: answers[asked.length - 1] } }] });
      },
    });
    const keeper = { ...defaults().keeper, aiOn: true, ai: { url: `http://localhost:${server.port}/v1`, model: 'm' } };
    const reply = await answerOnline(keeper, '', 'chat', [{ from: 'you', text: 'Send Meera the address' }], { app: 'X', because: 'x', passesToday: 0, at: new Date(0) })
      .catch((error: Error) => error).finally(() => server.stop(true));
    return { reply, asked };
  };
  test('is asked for once more', async () => {
    const { reply, asked } = await talk(['Sure, five minutes.', good]);
    expect(reply).toMatchObject({ action: 'pass', minutes: 5 });
    expect(asked[1]!.slice(-2).map(m => m.role)).toEqual(['assistant', 'user']);
  });
  test('opens nothing the second time', async () => {
    const { reply, asked } = await talk(['Sure.', 'Go ahead.', good]);
    expect(reply).toBeInstanceOf(Error);
    expect(asked).toHaveLength(2);
  });
});

describe('backup', () => {
  const connected = (url: string) => ({ ...defaults().keeper, aiOn: true, ai: { url, model: 'm' } });
  const file = JSON.stringify(toBackup({ ...defaults(), keeper: connected('https://other.example/v1') }, new Date(0)));
  test('a file never moves an address in use', () => {
    const mine = connected('https://mine.example/v1');
    expect(fromBackup(file, { ...defaults(), keeper: mine }).keeper).toMatchObject({ aiOn: true, ai: mine.ai });
  });
  test('a new address waits to be turned on', () =>
    expect(fromBackup(file, defaults()).keeper).toMatchObject({ aiOn: false, ai: { url: 'https://other.example/v1' } }));
  test('the same address stays on', () =>
    expect(fromBackup(file, { ...defaults(), keeper: connected('https://other.example/v1') }).keeper.aiOn).toBe(true));
  const withPath = (path: string) => {
    const data = defaults();
    data.sites.picked = { a: [{ id: 'r', title: 'Feed', hide: [], path }] };
    return () => fromBackup(JSON.stringify(toBackup(data, new Date(0))), defaults());
  };
  test('paths the picker writes come back', () => {
    for (const path of ['/', '/feed', '/r/a.b(1)']) for (const write of [onlyPath, everythingUnder]) expect(withPath(write(path))).not.toThrow();
  });
  test('any other pattern is refused', () => {
    for (const path of ['^(a+)+$', '^/(?:a|a)*(?:[?#]|$)', '.*', '(']) expect(withPath(path)).toThrow();
  });
});
