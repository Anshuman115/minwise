/** The colours of DESIGN.md. The build writes them into style.css; scripts inside other sites' pages bring their own copy. */
export const tokens = {
  text: '#f3f5f4',
  muted: '#b4bfbf',
  line: '#ffffff24',
  glass: '#ffffff17',
  press: '#ffffff26',
  edge: '#ffffff80',
  well: '#00000099',
  fill: '#f3f5f4',
  'on-fill': '#15201f',
  stop: '#ffa594',
  'stop-ground': '#4a2426',
};

/** What differs from place to place. A page takes one by carrying its name as a class; Today's is the default. */
export const places = {
  today: { ground: '#16272b', tile: '#22353a', bar: '#3a4748', accent: '#8fe0dc' },
  rules: { ground: '#1d211b', tile: '#2b3029', bar: '#454a3f', accent: '#c5e58f' },
  focus: { ground: '#0c2a35', tile: '#17404e', bar: '#2b4c58', accent: '#9ed3f2' },
  keeper: { ground: '#221b31', tile: '#2f2742', bar: '#463d59', accent: '#b9b0ff' },
};

/** The card of the gate, and what looks like it. */
export const card = {
  base: '#1b1c2b', glow: '#4a4391', accent: '#b9b0ff', muted: '#c6c9d8', quiet: '#d5d7e4', arc: '#9a8dff', hold: '#7164d6', dim: '#0e12168c',
};

/** Accent and glow for things in a list, taken in this order by position. */
export const pairs = [
  ['#ff9cc4', '#7d3f63'], ['#ffa38c', '#8a4b3c'], ['#ffc877', '#87602c'], ['#9ed3f2', '#3d6680'], ['#c5e58f', '#5c7a3a'], ['#b9b0ff', '#574a91'],
] as const;
export const dayPair = ['#8fe0dc', '#2f7f83'] as const;
export const weekPair = ['#9cc4f5', '#3b5c86'] as const;

/** Behind the minutes on the toolbar button. */
export const BADGE = '#9ed3f2';

const declare = (values: Record<string, string>): string => Object.entries(values).map(([name, value]) => `--${name}:${value}`).join(';');
export const cssVars = (): string => declare({ ...tokens, ...places.today });

/** The start of a page's style sheet: every colour above as a variable. */
export const colourSheet = (): string => [
  `:root{${cssVars()};${declare(Object.fromEntries(Object.entries(card).map(([name, value]) => [`card-${name}`, value])))}}`,
  ...Object.entries(places).map(([name, values]) => `.${name}{${declare(values)}}`),
].join('\n');

/** An accent and its glow, for a style attribute. */
export const inPair = ([accent, glow]: readonly [string, string]) => ({ '--accent': accent, '--glow': glow });
