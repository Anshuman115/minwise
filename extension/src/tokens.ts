/** The colours of DESIGN.md. The build writes them into style.css; scripts inside other sites' pages bring their own copy. */
export const tokens = {
  ground: 'light-dark(#f6f5f1,#06090e)',
  raised: 'light-dark(#fff,#111822)',
  glass: 'light-dark(#ffffffb0,#dcebff14)',
  press: 'light-dark(#fff,#dcebff24)',
  line: 'light-dark(#14203022,#dcebff1c)',
  edge: 'light-dark(#14203085,#dcebff66)',
  text: 'light-dark(#142030,#eef3f8)',
  muted: 'light-dark(#435364,#9db0c4)',
  fill: 'light-dark(#142030,#f3efe7)',
  'on-fill': 'light-dark(#f6f5f1,#0b1018)',
  warm: 'light-dark(#a35211,#ffc08a)',
  cool: 'light-dark(#2b689f,#a9cff0)',
  stop: 'light-dark(#a53a26,#f0917a)',
  'stop-ground': 'light-dark(#f7e4de,#2a1513)',
};

/** Behind the minutes on the toolbar button, where the theme is not known. */
export const BADGE = '#a9cff0';

export const cssVars = (): string => Object.entries(tokens).map(([name, value]) => `--${name}:${value}`).join(';');
