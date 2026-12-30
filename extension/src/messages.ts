/** What the parts of the extension say to each other. */
export type ToWorker = { type: 'use'; site: string; seconds: number } | { type: 'leave' } | { type: 'start' };
export type ToPage = { type: 'gate' } | { type: 'ping' };

export const tellWorker = (message: ToWorker): Promise<void> => chrome.runtime.sendMessage(message);
export const tellPage = (tabId: number, message: ToPage): Promise<void> => chrome.tabs.sendMessage(tabId, message);
/** Whether Minwise is at work in a tab. Rules say what should be closed, only the page can say that it is. */
export const runsIn = (tabId: number): Promise<boolean> => tellPage(tabId, { type: 'ping' }).then(() => true, () => false);

/** The gate is a frame inside the page, so its address says which site it is about. */
export const gatePage = (site: string): string => `gate.html?site=${encodeURIComponent(site)}`;
export const gateSite = (): string => new URLSearchParams(location.search).get('site') ?? '';

/** The gate says this to the page that frames it when the user turns back. */
export const TURNED_BACK = 'minwise:stay';
