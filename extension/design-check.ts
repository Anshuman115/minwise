/** Fails when a size or a colour is written outside the two design files, or a style asks for a variable that does not exist. */
import { Glob } from 'bun';
import { designSheet, siteSheet } from './src/tokens';

const root = `${import.meta.dir}/..`;
/** Media queries cannot read variables. */
const web = [/(?<!&)#[0-9a-f]{3,8}\b(?!-)/i, /\bfont-size=/, /(?<![\w$}-])-?\d*\.?\d+px\b/, /\brgba?\(/];
const kotlin = [/\b\d+(\.\d+)?\.(dp|sp)\b/, /\bColor\(0x/, /RoundedCornerShape\(\d/];
const groups: { files: string; design: string; raw: RegExp[]; skip?: RegExp }[] = [
  { files: 'extension/src/**/*.{ts,tsx,css}', design: 'extension/src/tokens.ts', raw: web, skip: /@media/ },
  { files: 'site/*.{tsx,css,html}', design: 'extension/src/tokens.ts', raw: web, skip: /@media/ },
  { files: 'android/app/src/main/kotlin/**/*.kt', design: 'android/app/src/main/kotlin/app/minwise/kit/Theme.kt', raw: kotlin },
];

const found: string[] = [];
for (const { files, design, raw, skip } of groups) {
  for await (const file of new Glob(files).scan(root)) {
    if (file === design) continue;
    const lines = (await Bun.file(`${root}/${file}`).text()).split('\n');
    lines.forEach((line, i) => {
      if (!skip?.test(line) && raw.some(r => r.test(line))) found.push(`${file}:${i + 1}  ${line.trim().slice(0, 120)}   (belongs in ${design})`);
    });
  }
}

// A variable is set in the design, in a style sheet or on an element.
let code = '';
for (const { files, design } of groups.filter(g => g.raw === web)) {
  for await (const file of new Glob(files).scan(root)) if (file !== design) code += await Bun.file(`${root}/${file}`).text();
}
const known = new Set([...`${designSheet()}${siteSheet()}${code}`.matchAll(/(--[\w-]+)['"]?\s*:/g)].map(m => m[1]));
for (const name of new Set([...code.matchAll(/var\((--[\w-]+)/g)].map(m => m[1]))) if (!known.has(name)) found.push(`${name} is used and never set`);

if (found.length) {
  console.error(`${found.length} values that do not come from the design files:\n${found.join('\n')}`);
  process.exit(1);
}
console.log('Every size and colour comes from the design files.');
