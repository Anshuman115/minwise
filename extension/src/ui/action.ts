import { signal, type Signal } from '@preact/signals';
import { useEffect, useRef, useState } from 'preact/hooks';
import { createAction, type Job, type Options, type Phase } from '../action';
import { keep } from '../kept';

export type Toast = { text: string; undo?: (job: Job) => Promise<unknown>; retry?: () => void; bad?: boolean };
export const toast: Signal<Toast | null> = signal(null);
export const say = (text: string, undo?: Toast['undo']): void => void (toast.value = { text, undo });
/** Stays until it is tried again or closed. */
export const complain = (text: string, retry?: () => void): void => void (toast.value = { text, retry, bad: true });

export type Action<A extends unknown[] = [], T = void> = {
  phase: Phase<A, T>;
  /** Whether a press does nothing right now. */
  locked: boolean;
  run: (...input: A) => void;
  reset: () => void;
};

export type HookOptions<A extends unknown[], T> = Options<A, T> & {
  /** The view shows the error itself. Otherwise, or once the view is gone, it is a toast with "Try again". */
  inline?: boolean;
  /** Remembered under this key when the view closes, see kept.ts. */
  keep?: string;
  /** Where to go on from, as `recall` gave it. */
  start?: Phase<A, T>;
};

export function useAction<A extends unknown[] = [], T = void>(
  work: (job: Job, ...input: A) => T | Promise<T>, options: HookOptions<A, T> = {},
): Action<A, T> {
  const now = useRef({ work, options });
  now.current = { work, options };
  const [phase, show] = useState<Phase<A, T>>(options.start ?? { is: 'idle' });
  const gone = useRef(false);
  useEffect(() => () => {
    gone.current = true;
  }, []);
  const [action] = useState(() => {
    const made = createAction<A, T>((job, ...input) => now.current.work(job, ...input), next => {
      const { keep: key, inline } = now.current.options;
      if (key) keep(key, next);
      if (!gone.current) show(next);
      if (next.is === 'error' && (gone.current || !inline)) complain(next.why, () => made.run(...next.input));
    }, { ...options, done: (...result) => now.current.options.done?.(...result) }, options.start);
    return made;
  });
  return { phase, locked: phase.is === 'pending' || (!!options.once && phase.is === 'success'), ...action };
}

/**
 * For a control that saves as it is moved. It shows what was chosen at once. When the save fails, a control goes back to what
 * is stored. Text that was `typed` stays, and says when it is saved, because nothing else on the page changes with it.
 */
export function useSaved<T>(stored: T, save: (value: T) => void | Promise<void>, typed = false): [T, (value: T) => void] {
  const { phase, run } = useAction<[T]>((_, value) => save(value), {
    latest: true, restMs: 300, failed: 'The change could not be saved.', done: () => typed && say('Saved.'),
  });
  const own = phase.is === 'pending' || phase.is === 'success' || (phase.is === 'error' && typed);
  return [own ? phase.input[0] : stored, run];
}

type Field = { currentTarget: { value: string } };

/** For a text that is saved when its field is left. Anything stored meanwhile draws the page again, so what is being typed is kept here. */
export function useTyped(stored: string, save: (text: string) => void | Promise<void>) {
  const [saved, run] = useSaved(stored, save, true);
  const [draft, type] = useState<string | null>(null);
  return {
    value: draft ?? saved,
    onInput: (e: Field) => type(e.currentTarget.value),
    onChange: (e: Field) => {
      type(null);
      run(e.currentTarget.value);
    },
  };
}
