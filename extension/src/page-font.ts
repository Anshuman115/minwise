import { refused } from './action';

/** The typeface under a name of its own, for what Minwise draws inside other sites' pages. */
export const PAGE_FONT = '"Minwise Sans",sans-serif';

/** A site may refuse the font. The text then stays in the fallback. */
export function loadPageFont(): void {
  new FontFace('Minwise Sans', `url(${chrome.runtime.getURL('bricolage.woff2')})`, { weight: '300 650' }).load().then(font => document.fonts.add(font), refused('load the typeface'));
}
