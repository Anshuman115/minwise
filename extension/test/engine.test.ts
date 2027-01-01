import { describe, expect, test } from 'bun:test';
import vectors from '../../shared/vectors.json';
import {
  DAY_MIN, flipIn, inWindows, MIN, nextCheckMs, opensAt, phaseAt, verdict,
  type Live, type Phase, type Rule, type Verdict,
} from '../src/engine';
import { pauses } from '../src/actions';
import { fromBackup, toBackup } from '../src/backup';
import { answerOnline, failure, holdSeconds, holdTimes, matching, modelsIn, modelsOnline, parseReply, refusal, sent, usesAi, type Turn } from '../src/keeper';
import { everythingUnder, onlyPath } from '../src/picked';
import { defaults, type LogEntry } from '../src/store';

const liveOf = (state: object): Live => ({ passes: {}, holds: {}, session: null, ...state });

describe('shared vectors', () => {
  for (const v of vectors.windows) test(`window: ${v.name}`, () => {
    expect(inWindows(v.windows, v.day, v.minute)).toBe(v.active);
    expect(flipIn(v.windows, v.day, v.minute)).toBe(v.flipIn);
  });
  for (const v of vectors.verdicts) test(`verdict: ${v.name}`, () => {
    const got = verdict(v.target, v.rules as Rule[], v.usage as Record<string, number>, liveOf(v.state), { now: 0, day: v.day, minute: v.minute });
    expect(got).toEqual({ close: v.close, why: v.why, by: v.by } as Verdict);
  });
  for (const v of vectors.phases) test(`phase: ${v.name}`, () => {
    const session = { ...v.session, targets: [], startedAt: 0 };
    expect(phaseAt(session, v.elapsedMs)).toEqual({ phase: v.phase, round: v.round, leftMs: v.leftMs } as Phase);
  });
  for (const v of vectors.nextChecks) test(`next check: ${v.name}`, () => {
    expect(nextCheckMs(v.target, v.rules as Rule[], v.usage as Record<string, number>, liveOf(v.state), v)).toBe(v.waitMs);
  });
  for (const v of vectors.openings) test(`opens: ${v.name}`, () => {
    const clockOf = (now: number) => {
      const minutes = v.minute + Math.floor(now / MIN);
      return { now, day: (v.day + Math.floor(minutes / DAY_MIN)) % 7, minute: minutes % DAY_MIN };
    };
    expect(opensAt(v.target, v.rules as Rule[], v.usage as Record<string, number>, liveOf(v.state), clockOf(0), clockOf)).toBe(v.opensInMs);
  });
  for (const v of vectors.addresses) test(`address: ${v.address}`, () => expect(refusal(v.address) === null).toBe(v.ok));
  for (const v of vectors.holds) test(`hold: ${v.minutes} min at ${v.first} and ${v.more}`, () => expect(holdSeconds(v.minutes, v)).toBe(v.seconds));
  for (const v of vectors.replies) test(`reply: ${v.name}`, () => {
    const read = () => parseReply(v.content);
    if (v.reply) expect(read()).toMatchObject(v.reply);
    else expect(read).toThrow();
  });
  for (const v of vectors.turns) test(`goes back to the model: ${v.name}`, () => expect(sent(v.turn as Turn)).toBe(v.sent));
  for (const v of vectors.models) test(`models: ${v.name}`, () => expect(modelsIn(v.content)).toEqual(v.models));
  for (const v of vectors.noes) test(`one more no: ${v.name}`, () => {
    const log = v.log.map(e => ({ kind: e.kind as LogEntry['kind'], target: e.target, minutes: e.minutes, at: -e.agoMin * MIN }));
    expect(pauses(log, 'x', 0)).toBe(v.pauses);
  });
});

describe('the list of models', () => {
  const from = async (answer: Response) => {
    const asked: string[] = [];
    const server = Bun.serve({
      port: 0,
      fetch: request => {
        asked.push(`${request.method} ${new URL(request.url).pathname} ${request.headers.get('authorization')}`);
        return answer;
      },
    });
    const got = await modelsOnline(` http://localhost:${server.port}/v1/ `, 'k', AbortSignal.timeout(5000)).catch(failure).finally(() => server.stop(true));
    return { got, asked };
  };
  test('is asked for with the key', async () => {
    expect(await from(Response.json({ data: [{ id: 'm' }] }))).toEqual({ got: ['m'], asked: ['GET /v1/models Bearer k'] });
  });
  test('says what is wrong', async () => {
    expect((await from(new Response('', { status: 401 }))).got).toContain('key');
    expect((await from(new Response('', { status: 404 }))).got).toContain('/v1');
    expect((await from(Response.json({ data: [] }))).got).toContain('/v1');
    expect((await from(new Response('', { status: 500 }))).got).toContain('500');
  });
  test('is searched by parts of a name', () => {
    expect(matching(['openai/gpt-6-luna', 'openai/gpt-6', 'x/luna'], ' GPT luna')).toEqual(['openai/gpt-6-luna']);
    expect(matching(['a', 'b'], ' ')).toEqual(['a', 'b']);
  });
  test('comes before the AI decides', () => {
    const keeper = { ...defaults().keeper, aiOn: true };
    expect(usesAi({ ...keeper, ai: { url: 'https://ai.example/v1', model: '' } })).toBe(false);
    expect(usesAi({ ...keeper, ai: { url: 'https://ai.example/v1', model: 'm' } })).toBe(true);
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
    const reply = await answerOnline(keeper, '', 'chat', [{ from: 'you', text: 'Send Meera the address' }], { app: 'X', because: 'x', passesToday: 0, at: new Date(0) }, AbortSignal.timeout(5000))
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
  const holding = (holdFirstSeconds: number, holdMoreSeconds: number) => ({ ...defaults(), keeper: { ...defaults().keeper, holdFirstSeconds, holdMoreSeconds } });
  test('a file without the hold times keeps mine', () => {
    const old = JSON.parse(file);
    delete old.keeper.holdFirstSeconds;
    delete old.keeper.holdMoreSeconds;
    expect(holdTimes(fromBackup(JSON.stringify(old), holding(20, 15)).keeper)).toEqual({ first: 20, more: 15 });
  });
  test('hold times come from the file', () =>
    expect(holdTimes(fromBackup(JSON.stringify(toBackup(holding(30, 10), new Date(0))), holding(20, 15)).keeper)).toEqual({ first: 30, more: 10 }));
  test('a hold time out of range or off the step is refused', () => {
    for (const [first, more] of [[0, 5], [65, 5], [12, 5], [10, 35], [10, 7]] as const)
      expect(() => fromBackup(JSON.stringify(toBackup(holding(first, more), new Date(0))), defaults())).toThrow();
  });
  test('a file never moves an address in use', () => {
    const mine = connected('https://mine.example/v1');
    expect(fromBackup(file, { ...defaults(), keeper: mine }).keeper).toMatchObject({ aiOn: true, ai: mine.ai });
  });
  test('a new address waits to be turned on', () =>
    expect(fromBackup(file, defaults()).keeper).toMatchObject({ aiOn: false, ai: { url: 'https://other.example/v1' } }));
  test('the same address stays on', () =>
    expect(fromBackup(file, { ...defaults(), keeper: connected('https://other.example/v1') }).keeper.aiOn).toBe(true));
  test('a file from an older version keeps its Gatekeeper and loses its voice', () => {
    const old = JSON.parse(file);
    old.keeper = { ...old.keeper, persona: 'dry', level: 5 };
    const { keeper } = fromBackup(JSON.stringify(old), defaults());
    expect(keeper.level).toBe(5);
    expect(toBackup({ ...defaults(), keeper }, new Date(0)).keeper).not.toHaveProperty('persona');
  });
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
