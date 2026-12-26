/** The paths and selectors of parts picked by hand: how the picker writes them, and what a backup may bring back. */

const SPECIAL = '.*+?^${}()|[\\]\\\\';
const escape = (s: string) => s.replace(new RegExp(`[${SPECIAL}]`, 'g'), '\\$&');

export const onlyPath = (path: string): string => `^${escape(path)}(?:[?#]|$)`;
export const everythingUnder = (path: string): string => `^${escape(path)}(?:[/?#]|$)`;

const WRITTEN = new RegExp(`^\\^(?:[^${SPECIAL}]|\\\\[${SPECIAL}])*\\(\\?:\\[/?\\?#\\]\\|\\$\\)$`);
/** Only the two shapes above. Any other pattern could take forever to match. */
export const isPickedPath = (path: string): boolean => path.length < 2000 && WRITTEN.test(path);

/** Selectors go straight into a style sheet, so one that could close its rule or swallow the next one is refused. */
export function isSafeSelector(selector: string): boolean {
  if (/[{};@]|\/\*/.test(selector)) return false;
  const sheet = new CSSStyleSheet();
  sheet.replaceSync(`${selector}{}`);
  return sheet.cssRules.length === 1;
}
