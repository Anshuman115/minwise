import { describe, expect, test } from 'bun:test';
import limits from '../../shared/limits.json';
import { createAction, Told, within, type Options, type Phase } from '../src/action';

const wait = (ms: number) => new Promise<void>(done => setTimeout(done, ms));

/** An action with everything it has shown. */
function follow<A extends unknown[], T>(work: Parameters<typeof createAction<A, T>>[0], options?: Options<A, T>) {
  const seen: Phase<A, T>[] = [];
  const action = createAction<A, T>(work, phase => seen.push(phase), options);
  return { ...action, seen, states: () => seen.map(p => (p.is === 'pending' && p.slow ? 'slow' : p.is)), last: () => seen.at(-1)! };
}

describe('an action', () => {
  test('is pending in the same turn as the press, and a second press does nothing', async () => {
    let runs = 0;
    const a = follow(async () => {
      runs++;
      await wait(20);
    });
    a.run();
    expect(a.states()).toEqual(['pending']);
    a.run();
    a.run();
    await wait(40);
    expect(runs).toBe(1);
    expect(a.states()).toEqual(['pending', 'success']);
  });

  test('shows that it is busy only when it takes a while', async () => {
    const a = follow(() => wait(limits.slowMs + 100));
    a.run();
    await wait(limits.slowMs - 60);
    expect(a.states()).toEqual(['pending']);
    await wait(100);
    expect(a.states()).toEqual(['pending', 'slow']);
    await wait(120);
    expect(a.last().is).toBe('success');
  });

  test('that never ends becomes an error, and keeps what was put in', async () => {
    let stopped = false;
    const a = follow<[string], void>(({ signal }) => {
      signal.addEventListener('abort', () => (stopped = true));
      return new Promise(() => {});
    }, { timeoutMs: 30, failed: 'It was not saved.' });
    a.run('my text');
    await wait(50);
    expect(a.last()).toEqual({ is: 'error', input: ['my text'], why: 'It was not saved. It took too long.' });
    expect(stopped).toBe(true);
  });

  test('takes no result that comes after its time', async () => {
    let done = 0;
    const a = follow(() => wait(60), { timeoutMs: 20, done: () => done++ });
    a.run();
    await wait(90);
    expect(a.last().is).toBe('error');
    expect(done).toBe(0);
  });

  test('can be tried again after an error', async () => {
    let tries = 0;
    const a = follow<[number], number>((_, n) => {
      if (!tries++) throw new Told('Not now.');
      return n * 2;
    });
    a.run(4);
    await wait(0);
    expect(a.last()).toEqual({ is: 'error', input: [4], why: 'Not now.' });
    a.run(4);
    await wait(0);
    expect(a.last()).toEqual({ is: 'success', input: [4], value: 8 });
  });

  test('never shows the words of an error that was not written for the user', async () => {
    const a = follow(() => Promise.reject(new Error('QUOTA_BYTES exceeded')), { failed: 'It was not saved.' });
    a.run();
    await wait(0);
    expect(a.last()).toMatchObject({ is: 'error', why: 'It was not saved.' });
  });

  test('gives a person longer than a machine, and then counts again', async () => {
    const a = follow(async job => {
      await job.asking(wait(60));
      await wait(60);
    }, { timeoutMs: 30 });
    a.run();
    await wait(50);
    expect(a.last().is).toBe('pending');
    await wait(60);
    expect(a.last().is).toBe('error');
  });

  test('of a slider saves the newest value after the one under way, and none between', async () => {
    const saved: number[] = [];
    const a = follow<[number], void>(async (_, n) => {
      await wait(10);
      saved.push(n);
    }, { latest: true });
    for (const n of [1, 2, 3, 4]) a.run(n);
    expect(a.last()).toMatchObject({ is: 'pending', input: [4] });
    await wait(40);
    expect(saved).toEqual([1, 4]);
    expect(a.last()).toMatchObject({ is: 'success', input: [4] });
  });

  test('that counts once stays done, another goes back to the start', async () => {
    let runs = 0;
    const once = follow(() => void runs++, { once: true, restMs: 10 });
    once.run();
    await wait(30);
    once.run();
    expect(runs).toBe(1);
    const again = follow(() => {}, { restMs: 10 });
    again.run();
    await wait(30);
    expect(again.states()).toEqual(['pending', 'success', 'idle']);
  });

  test('that is reset drops the result of the old run and takes a new one', async () => {
    const a = follow<[string], string>(async (_, word) => {
      await wait(word === 'old' ? 20 : 40);
      return word;
    });
    a.run('old');
    a.reset();
    a.run('new');
    await wait(70);
    expect(a.seen.flatMap(p => (p.is === 'success' ? [p.value] : []))).toEqual(['new']);
  });
});

describe('with a storage that answers late or not at all', () => {
  const stored: Record<string, unknown> = {};
  let hangs = 0;
  const area = (box: Record<string, unknown>) => ({
    get: async (keys: string | Record<string, unknown>) => {
      if (hangs-- > 0) await new Promise(() => {});
      const defaults = typeof keys === 'string' ? { [keys]: undefined } : keys;
      return structuredClone({ ...defaults, ...Object.fromEntries(Object.entries(box).filter(([k]) => k in defaults)) });
    },
    set: async (patch: Record<string, unknown>) => void Object.assign(box, structuredClone(patch)),
    remove: async (key: string) => void delete box[key],
  });
  const session: Record<string, unknown> = {};
  (globalThis as { chrome?: unknown }).chrome = { storage: { local: area(stored), session: area(session) } };

  test('a change that hangs does not hold up the next one', async () => {
    const { change } = await import('../src/store');
    hangs = 1;
    const real = setTimeout;
    globalThis.setTimeout = ((run: () => void, ms: number) => real(run, ms / 100)) as typeof setTimeout;
    try {
      const stuck = change('presets', all => all);
      const next = change('prefs', p => ({ ...p, goalMin: 77 }));
      expect(await stuck.catch((error: Error) => error.name)).toBe('TimeoutError');
      await next;
    } finally {
      globalThis.setTimeout = real;
    }
    expect(stored.prefs).toMatchObject({ goalMin: 77 });
    expect(stored).not.toHaveProperty('presets');
  });

  test('what a closed view was doing comes back as an error with its input', async () => {
    const { forget, keep, recall } = await import('../src/kept');
    keep('chat', { is: 'pending', input: ['hello'], slow: false });
    expect(await recall('chat', 1000)).toMatchObject({ is: 'error', input: ['hello'] });
    keep('chat', { is: 'success', input: ['hello'], value: 5 });
    expect(await recall('chat', 1000)).toEqual({ is: 'success', input: ['hello'], value: 5 });
    expect(await recall('chat', -1)).toBeUndefined();
    forget('chat');
    expect(await recall('chat', 1000)).toBeUndefined();
  });

  test('a message that nobody answers fails', async () => {
    expect(await within(new Promise(() => {}), 10).catch((error: Error) => error.name)).toBe('TimeoutError');
  });

  test('trying again never adds a rule, a preset or a part twice', async () => {
    const { withItem } = await import('../src/sites');
    const item = { id: 'a', name: 'Mornings' };
    expect(withItem(withItem([], item), item)).toEqual([item]);
  });
});
