/** What the parts of the extension say to each other. Every message is answered, so the sender knows whether it worked. */
import { logged, within } from './action';

export type ToWorker = { type: 'use'; site: string; seconds: number } | { type: 'leave' };
export type ToPage = { type: 'gate' };

type Answer = { ok: boolean };

async function answered(sending: Promise<Answer | undefined>): Promise<void> {
  if (!(await within(sending))?.ok) throw new Error('The message was not carried out');
}
export const tellWorker = (message: ToWorker): Promise<void> => answered(chrome.runtime.sendMessage(message));
export const tellPage = (tabId: number, message: ToPage): Promise<void> => answered(chrome.tabs.sendMessage(tabId, message));

/** For a listener to return: answers once the work is over. True tells Chrome to wait for that. */
export function answer(work: Promise<unknown>, reply: (answer: Answer) => void): true {
  work.then(() => reply({ ok: true }), (error: unknown) => {
    logged('carry out a message')(error);
    reply({ ok: false });
  });
  return true;
}

/** The gate is a frame inside the page, so its address says which site it is about. */
export const gatePage = (site: string): string => `gate.html?site=${encodeURIComponent(site)}`;
export const gateSite = (): string => new URLSearchParams(location.search).get('site') ?? '';

/** The gate says this to the page that frames it when the user turns back. */
export const TURNED_BACK = 'minwise:stay';
