/**
 * Remembers what became of an action when its view can close in the middle: the popup closes while the browser asks for
 * access, and the gate goes with its page. It lives in memory only, and web pages cannot read it.
 */
import { logged, within, type Phase } from './action';

type Kept<A extends unknown[], T> = { phase: Phase<A, T>; at: number };

const nameOf = (key: string) => `action:${key}`;

export function forget(key: string): void {
  chrome.storage.session.remove(nameOf(key)).catch(logged('forget an action'));
}

export function keep<A extends unknown[], T>(key: string, phase: Phase<A, T>): void {
  if (phase.is === 'idle') return forget(key);
  chrome.storage.session.set({ [nameOf(key)]: { phase, at: Date.now() } satisfies Kept<A, T> }).catch(logged('keep an action'));
}

/** Work that was under way ended with the view that ran it, so it comes back as an error with its input. */
export async function recall<A extends unknown[], T>(key: string, forMs: number): Promise<Exclude<Phase<A, T>, { is: 'idle' | 'pending' }> | undefined> {
  const name = nameOf(key);
  const found = await within(chrome.storage.session.get(name)).catch(logged('recall an action'));
  const { phase, at } = (found?.[name] ?? { phase: { is: 'idle' }, at: 0 }) as Kept<A, T>;
  if (phase.is === 'idle' || Date.now() - at > forMs) return undefined;
  return phase.is === 'pending' ? { is: 'error', input: phase.input, why: 'This closed before it was done.' } : phase;
}
