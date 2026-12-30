/** Builds the public page into site/dist. The instruments, colours and Gatekeeper lines come straight from the extension. */
import { cp, mkdir, rm } from 'node:fs/promises';
import pkg from '../extension/package.json';
import { cssVars, declare, places } from '../extension/src/tokens';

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

const colours = [`:root{${cssVars()}}`, ...Object.entries(places).map(([name, values]) => `.${name}{${declare(values)}}`)].join('\n');
const css = `${colours}\n${await text('../extension/src/ui/style.css')}\n${await text('page.css')}`;
await Bun.write(`${out}/style.css`, css);
await Bun.write(`${out}/index.html`, (await text('index.html')).replaceAll('{{version}}', pkg.version));

const copies: [from: string, to: string][] = [
  ['../shared/font/bricolage.woff2', 'bricolage.woff2'],
  ...['peak-wide', 'peak', 'water-wide', 'water'].map((name): [string, string] => [`../shared/photo/${name}.webp`, `${name}.webp`]),
  ['../extension/public/icon.svg', 'icon.svg'],
  ...['android', 'chrome-today', 'chrome-gate', 'chrome-rules'].map((name): [string, string] => [`../docs/${name}.webp`, `${name}.webp`]),
  ['og.jpg', 'og.jpg'],
];
for (const [from, to] of copies) await cp(`${here}/${from}`, `${out}/${to}`);
console.log(`site/dist ready for ${pkg.version}`);
