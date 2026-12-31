/**
 * The design of the extension and the site: every colour, distance, corner, size and letter, once.
 * The build turns all of it into CSS variables at the top of style.css: --space-lg, --radius-control, --type-body.
 * No other file holds a raw pixel or colour; `bun run check` fails when one does. Android has the same scales in kit/Theme.kt.
 */

/** Distances, in pixels. Things that belong together stand at sm, groups at lg, sections at x2 and up. */
export const space = { xxs: 2, xs: 4, sm: 8, md: 12, lg: 16, xl: 24, x2: 32, x3: 48, x4: 64, x5: 96, x6: 128 };

/** Corners. A thing inside a control, what you press or read in a page, a card that floats, and buttons with round ends. */
export const radius = { inner: 12, control: 16, card: 28, pill: 999 };

/** Text as weight, size and line height. */
export const type = {
  tiny: [500, 12, 16],
  small: [400, 14, 20],
  label: [500, 15, 20],
  body: [400, 16, 24],
  button: [600, 16, 24],
  title: [500, 17, 24],
  intro: [400, 18, 28],
  sentence: [500, 21, 28],
  word: [400, 24, 28],
  question: [500, 28, 32],
  head: [500, 38, 44],
  'number-sm': [300, 44, 52],
  'number-md': [300, 64, 68],
  'number-lg': [300, 88, 92],
  'number-xl': [300, 104, 112],
} as const;
export const font = (role: keyof typeof type): string => `${type[role][0]} ${type[role][1]}px/${type[role][2]}px var(--font)`;
const tracking = { title: '-.015em', number: '-.035em' };

/** Icons and site logos. */
export const icon = { sm: 16, md: 20, lg: 24 };
export const logo = { sm: 24, md: 28, lg: 44 };

/** The least a finger or a pointer gets. */
export const tap = 44;
const size = {
  tap,
  /** A field or an option, the main button. */
  control: 52, main: 56,
  /** The parts of sliders and bars. */
  track: 4, dot: 12, knob: 24, switch: 52,
  row: 64, tile: 168, 'tile-low': 144, area: 96, talk: 300,
  /** The photographs behind the top of a page, and the room a page leaves for them. */
  sky: 860, water: 700, 'sky-room': 560, 'water-room': 460, 'welcome-room': 330,
};
export const width = { pick: 160, nav: 200, arc: 280, button: 340, picker: 600, popup: 380, card: 420, form: 640, page: 1120 };

/** The colours everything shares. */
export const shared = {
  text: '#f3f5f4',
  muted: '#b4bfbf',
  /** Second line of text on a glow, where muted is too dark. */
  dim: '#f3f5f4d1',
  line: '#ffffff24',
  glass: '#ffffff17',
  press: '#ffffff26',
  edge: '#ffffff80',
  well: '#00000099',
  fill: '#f3f5f4',
  'on-fill': '#15201f',
  'on-fill-mark': '#574a91',
  stop: '#ffa594',
  'stop-ground': '#4a2426',
  /** What instruments are drawn with, from lit to unlit, and the plate of the dial. */
  ink: '#ffffff',
  'ink-soft': '#ffffffbf',
  track: '#ffffff4d',
  plate: '#0d0e1a8c',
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

export const shadow = { card: '0 24px 60px #00000088', float: '0 12px 40px #00000066' };
export const blur = '24px';
const effects = {
  border: '1px solid var(--edge)',
  rule: '1px solid var(--line)',
  /** Keyboard focus. It stands off by xxs, or lies inside where a neighbour is close. */
  ring: '2px solid var(--text)',
  blur: `blur(${blur})`,
  quick: '180ms',
  /** A bar that floats over the page. */
  floating: 'color-mix(in srgb, var(--bar) 92%, transparent)',
};

/** What only the public page needs: titles that grow with the window, and a blurred feed behind the card. */
const site = {
  gutter: 'max(40px, calc((100vw - 1120px) / 2))',
  'gutter-narrow': '20px',
  'type-display': '500 clamp(46px, 7vw, 88px)/1.04 var(--font)',
  'type-display-narrow': '500 min(13vw, 56px)/1.04 var(--font)',
  'type-section': '500 clamp(32px, 4vw, 46px)/1.12 var(--font)',
  'size-front': '1020px',
  'size-front-narrow': '1080px',
  'size-peak': '190px',
  'size-peak-narrow': '150px',
  'size-behind': '640px',
  'width-download': '220px',
  feed: 'radial-gradient(30% 22% at 30% 20%, #e9a46b, transparent 70%), radial-gradient(40% 26% at 74% 48%, #7b3f61, transparent 70%), radial-gradient(45% 30% at 28% 78%, #3d6680, transparent 70%), #2f2742',
};

const declare = (values: Record<string, string>): string => Object.entries(values).map(([name, value]) => `--${name}:${value}`).join(';');
const named = <T>(group: string, values: Record<string, T>, write: (value: T) => string): string =>
  declare(Object.fromEntries(Object.entries(values).map(([name, value]) => [`${group}-${name}`, write(value)])));
const px = (value: number) => `${value}px`;

/** The colours alone, for what Minwise draws inside other sites' pages. */
export const cssVars = (): string => declare({ ...shared, ...places.today });

/** The start of a page's style sheet: everything above as a variable. */
export const designSheet = (): string => [
  `:root{${[
    cssVars(), declare(effects), named('card', card, String), named('shadow', shadow, String), named('track', tracking, String),
    named('space', space, px), named('radius', radius, px), named('size', size, px), named('width', width, px), named('icon', icon, px), named('logo', logo, px),
    declare({ font: 'Bricolage, sans-serif' }), declare(Object.fromEntries((Object.keys(type) as (keyof typeof type)[]).map(role => [`type-${role}`, font(role)]))),
  ].join(';')}}`,
  ...Object.entries(places).map(([name, values]) => `.${name}{${declare(values)}}`),
].join('\n');
export const siteSheet = (): string => `:root{${declare(site)};${declare(Object.fromEntries(pairs.map(([, glow], i) => [`glow-${i + 1}`, glow])))}}`;

/** An accent and its glow, for a style attribute. */
export const inPair = ([accent, glow]: readonly [string, string]) => ({ '--accent': accent, '--glow': glow });
