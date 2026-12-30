/** Builds the public page into site/dist. The horizon, colours and Gatekeeper lines come straight from the extension. */
import { cp, mkdir, rm } from 'node:fs/promises';
import pkg from '../extension/package.json';
import { cssVars } from '../extension/src/tokens';

const here = import.meta.dir;
const out = `${here}/dist`;
const text = (path: string) => Bun.file(`${here}/${path}`).text();
await rm(out, { recursive: true, force: true });
await mkdir(out, { recursive: true });

const result = await Bun.build({
  entrypoints: [`${here}/page.tsx`],
  outdir: out,
  target: 'browser',
  minify: true,
  define: { 'process.env.NODE_ENV': '"production"' },
});
if (!result.success) throw new AggregateError(result.logs, 'Build failed');

const css = `:root{${cssVars()}}\n${await text('../extension/src/ui/style.css')}\n${await text('page.css')}`;
await Bun.write(`${out}/style.css`, css);
await Bun.write(`${out}/index.html`, (await text('index.html')).replaceAll('{{version}}', pkg.version));

const copies: [from: string, to: string][] = [
  ['../shared/font/hanken.woff2', 'hanken.woff2'],
  ['../shared/font/serif.woff2', 'serif.woff2'],
  ['../extension/public/icon.svg', 'icon.svg'],
  ['../docs/android-dark.webp', 'android-dark.webp'],
  ['chrome-today-dark.webp', 'chrome-today-dark.webp'],
  ['chrome-today-light.webp', 'chrome-today-light.webp'],
  ['og.png', 'og.png'],
];
for (const [from, to] of copies) await cp(`${here}/${from}`, `${out}/${to}`, { recursive: true });
console.log(`site/dist ready for ${pkg.version}`);
