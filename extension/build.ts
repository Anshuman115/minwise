import { cp, mkdir, rm } from 'node:fs/promises';
import pkg from './package.json';
import { cssVars, declare, places } from './src/tokens';

const out = `${import.meta.dir}/dist`;
await rm(out, { recursive: true, force: true });
await mkdir(out, { recursive: true });

const bundle = async (names: string[], format: 'esm' | 'iife') => {
  const result = await Bun.build({
    entrypoints: names.map(n => `${import.meta.dir}/src/${n}`),
    outdir: out,
    naming: '[name].[ext]',
    format,
    target: 'browser',
    minify: true,
    define: { 'process.env.NODE_ENV': '"production"' },
  });
  if (!result.success) throw new AggregateError(result.logs, 'Build failed');
  return result.outputs;
};

const scripts = await bundle(['content.ts', 'picker.ts'], 'iife');
await bundle(['sw.ts'], 'esm');
await bundle(['ui/app.tsx', 'ui/popup.tsx', 'ui/gate.tsx', 'ui/session.tsx'], 'esm');
await cp(`${import.meta.dir}/public`, out, { recursive: true });
const colours = [`:root{${cssVars()}}`, ...Object.entries(places).map(([name, values]) => `.${name}{${declare(values)}}`)].join('\n');
await Bun.write(`${out}/style.css`, `${colours}\n${await Bun.file(`${import.meta.dir}/src/ui/style.css`).text()}`);
for (const name of ['LICENSE', 'THIRD_PARTY.md']) await cp(`${import.meta.dir}/../${name}`, `${out}/${name}`);
const font = 'bricolage.woff2';
await cp(`${import.meta.dir}/../shared/font/${font}`, `${out}/${font}`);
for (const photo of ['peak-wide', 'peak', 'water-wide', 'water']) await cp(`${import.meta.dir}/../shared/photo/${photo}.webp`, `${out}/${photo}.webp`);

const page = (name: string, classes: string, title: string) => `<!doctype html>
<html lang="en" class="${classes}">
<meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<meta name="color-scheme" content="dark">
<title>${title}</title>
<link rel="icon" href="icon48.png">
<link rel="preload" href="${font}" as="font" type="font/woff2" crossorigin>
<link rel="stylesheet" href="style.css">
<body><div id="root"></div><script type="module" src="${name}.js"></script></body>
</html>`;
const pages = { app: ['app', 'Minwise'], popup: ['popup', 'Minwise'], gate: ['gate', 'Open for a while'], session: ['session focus', 'Focus session'] } as const;
for (const [name, [classes, title]] of Object.entries(pages)) await Bun.write(`${out}/${name}.html`, page(name, classes, title));

await Bun.write(`${out}/manifest.json`, JSON.stringify({
  manifest_version: 3,
  name: 'Minwise',
  version: pkg.version,
  description: 'Closes feeds, not sites. Set hours and limits, and say what for before you scroll.',
  minimum_chrome_version: '123',
  permissions: ['storage', 'scripting', 'alarms', 'notifications', 'activeTab', 'favicon'],
  optional_host_permissions: ['*://*/*'],
  background: { service_worker: 'sw.js', type: 'module' },
  action: { default_popup: 'popup.html', default_title: 'Minwise', default_icon: { 16: 'icon16.png', 32: 'icon32.png' } },
  options_ui: { page: 'app.html', open_in_tab: true },
  icons: { 16: 'icon16.png', 32: 'icon32.png', 48: 'icon48.png', 128: 'icon128.png' },
  web_accessible_resources: [{ resources: ['gate.html', font], matches: ['*://*/*'], use_dynamic_url: true }],
}, null, 2));

const content = scripts.find(s => s.path.endsWith('content.js'))!;
console.log(`dist ready. content.js ${(content.size / 1024).toFixed(1)} KB`);
