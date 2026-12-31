/** What the parts of the extension say to each other. */
export type ToWorker = { type: 'use'; site: string; seconds: number } | { type: 'leave' };
export type ToPage = { type: 'gate' };

export const tellWorker = (message: ToWorker): Promise<void> => chrome.runtime.sendMessage(message);
export const tellPage = (tabId: number, message: ToPage): Promise<void> => chrome.tabs.sendMessage(tabId, message);

/** The gate is a frame inside the page, so its address says which site it is about. */
export const gatePage = (site: string): string => `gate.html?site=${encodeURIComponent(site)}`;
export const gateSite = (): string => new URLSearchParams(location.search).get('site') ?? '';

/** The gate says this to the page that frames it when the user turns back. */
export const TURNED_BACK = 'minwise:stay';
