/** Archivo under a name of its own, for what Minwise draws inside other sites' pages. */
export const PAGE_FONT = '"Minwise Archivo",sans-serif';

/** A site may refuse the font. The text then stays in the fallback. */
export const loadPageFont = (): void =>
  void new FontFace('Minwise Archivo', `url(${chrome.runtime.getURL('archivo.woff2')})`, { weight: '100 900', stretch: '62% 125%' })
    .load().then(font => document.fonts.add(font), () => undefined);
