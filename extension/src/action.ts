// By name: the script on every page carries only what is named.
import { actionSeconds, slowMs } from '../../shared/limits.json';

/**
 * Everything the user sets off that has to wait goes through this: a save, a question to the browser, a message to another
 * part, a request. It is in one of four states and always leaves `pending`, so nothing hangs, runs twice or fails unseen.
 * Mirrored by android kit/UserAction.kt.
 */
export type Phase<A extends unknown[] = [], T = void> =
  | { is: 'idle' }
  /** `slow` once it has taken long enough to show that it is busy. */
  | { is: 'pending'; input: A; slow: boolean }
  | { is: 'success'; input: A; value: T }
  | { is: 'error'; input: A; why: string };

export type Job = {
  /** Aborts when the time is up or the action is reset. */
  signal: AbortSignal;
  /** Waits for a person, who may take longer than a machine. */
  asking: <T>(answer: Promise<T>) => Promise<T>;
};

export type Options<A extends unknown[], T> = {
  timeoutMs?: number;
  /** What went wrong, in words for the user: "The rule could not be saved." */
  failed?: string;
  /** Replaces `failed` where the error itself says more. */
  explain?: (error: unknown) => string;
  /** Runs after a success that came in time. */
  done?: (value: T, ...input: A) => void;
  /** For a control that is dragged or switched: what is set while a save runs is saved after it, the newest only. */
  latest?: boolean;
  /** The view goes away on success, so a second press must not count. */
  once?: boolean;
  /** How long a success stays before `idle`. Null keeps it until the next run. */
  restMs?: number | null;
};

/** An error whose message is written for the user. */
export class Told extends Error {}

/** One step of an action, such as a message, gets half of its time. */
const STEP_MS = actionSeconds * 500;
const ASKING_MS = 120_000;

const late = () => new DOMException('No answer in time', 'TimeoutError');
export const isLate = (error: unknown): boolean => error instanceof DOMException && error.name === 'TimeoutError';

/** Rejects when `work` takes longer than `ms`. The work itself may still finish. */
export function within<T>(work: Promise<T>, ms = STEP_MS): Promise<T> {
  const { promise, reject } = Promise.withResolvers<never>();
  const timer = setTimeout(() => reject(late()), ms);
  return Promise.race([work, promise]).finally(() => clearTimeout(timer));
}

/** Handles the failure of work that nobody waits for. */
export const logged = (what: string) => (error: unknown): void => console.error(`Minwise: ${what}`, error);
/** The same for a refusal that is part of normal use, such as a tab that takes no scripts. */
export const refused = (what: string) => (error: unknown): void => console.debug(`Minwise: ${what}`, error);

const explained = (error: unknown, failed: string): string =>
  error instanceof Told ? error.message : isLate(error) ? `${failed} It took too long.` : failed;

export function createAction<A extends unknown[], T>(
  work: (job: Job, ...input: A) => T | Promise<T>,
  seen: (phase: Phase<A, T>) => void,
  { timeoutMs = actionSeconds * 1000, failed = 'That did not work.', explain, done, latest, once, restMs = 1500 }: Options<A, T> = {},
  phase: Phase<A, T> = { is: 'idle' },
) {
  let waiting: A | null = null;
  /** Ends the run that is under way without a result. */
  let drop = () => {};
  let rest: ReturnType<typeof setTimeout> | undefined;

  const set = (next: Phase<A, T>) => {
    phase = next;
    seen(next);
  };

  const start = (input: A) => {
    clearTimeout(rest);
    const stop = new AbortController();
    const { promise: stopped, reject } = Promise.withResolvers<never>();
    stop.signal.addEventListener('abort', () => reject(stop.signal.reason));
    let over = false;
    let limit: ReturnType<typeof setTimeout> | undefined;
    const allow = (ms: number) => {
      clearTimeout(limit);
      if (!over) limit = setTimeout(() => stop.abort(late()), ms);
    };
    const slow = setTimeout(() => phase.is === 'pending' && set({ ...phase, slow: true }), slowMs);
    const end = () => {
      over = true;
      clearTimeout(slow);
      clearTimeout(limit);
    };
    drop = () => {
      end();
      stop.abort();
    };
    const settle = (next: Phase<A, T>) => {
      if (over) return;
      end();
      const newer = waiting;
      waiting = null;
      if (newer) return start(newer);
      set(next);
      if (next.is !== 'success') return;
      if (!once && restMs !== null) rest = setTimeout(() => set({ is: 'idle' }), restMs);
      done?.(next.value, ...next.input);
    };
    const job: Job = {
      signal: stop.signal,
      asking: answer => {
        allow(ASKING_MS);
        return answer.finally(() => allow(timeoutMs));
      },
    };
    set({ is: 'pending', input, slow: false });
    allow(timeoutMs);
    // Starts in the same turn as the press: the browser only asks for access straight after one.
    const working = (async () => work(job, ...input))();
    Promise.race([working, stopped]).then(value => settle({ is: 'success', input, value }), (error: unknown) => {
      if (over) return;
      if (!(error instanceof Told)) logged(failed)(error);
      settle({ is: 'error', input, why: explain ? explain(error) : explained(error, failed) });
    });
  };

  return {
    /** Does nothing while the last run is under way, or after it when it counts once. */
    run(...input: A): void {
      if (phase.is === 'pending') {
        if (!latest) return;
        waiting = input;
        set({ ...phase, input });
      } else if (!(once && phase.is === 'success')) start(input);
    },
    /** Back to the start. What is under way is told to stop, and its result no longer counts. */
    reset(): void {
      if (phase.is === 'idle') return;
      clearTimeout(rest);
      waiting = null;
      drop();
      set({ is: 'idle' });
    },
  };
}
