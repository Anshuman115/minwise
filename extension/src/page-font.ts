/** The two typefaces under names of their own, for what Minwise draws inside other sites' pages. */
export const PAGE_FONT = '"Minwise Sans",sans-serif';
export const PAGE_SERIF = '"Minwise Serif",serif';

/** A site may refuse the fonts. The text then stays in the fallback. */
export function loadPageFonts(): void {
  for (const [name, file, weight] of [['Minwise Sans', 'hanken', '200 650'], ['Minwise Serif', 'serif', '300']] as const) {
    new FontFace(name, `url(${chrome.runtime.getURL(`${file}.woff2`)})`, { weight }).load().then(font => document.fonts.add(font), () => undefined);
  }
}
