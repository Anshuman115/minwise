/** Fails when something that waits does not go through an action (extension/src/action.ts, android kit/UserAction.kt), or a failure is dropped unseen. */
import { Glob } from 'bun';

const root = `${import.meta.dir}/..`;
const flag = '(?:is|set)?_?(?:busy|loading|saving|sending|submitting|pending|thinking|testing|fetching|connecting)';
type Rule = [bad: RegExp, instead: string, except?: RegExp];
const web: Rule[] = [
  [new RegExp(`\\[\\s*${flag}\\s*,[^\\]]*\\]\\s*=\\s*useState|\\b${flag}\\s*=\\s*signal\\(`, 'i'), 'use useAction instead of a flag'],
  [/\.catch\(\s*\(?\w*\)?\s*=>\s*(?:undefined|null|void 0|\{\s*\})\s*\)/, 'log the failure or show it'],
  [/<(?:div|span|p|li|section|i|svg)\b[^>]*\sonClick=/, 'use a button or a link'],
];
const kotlin: Rule[] = [
  [new RegExp(`\\b(?:var|val)\\s+_?${flag}\\b.*(?:mutableStateOf|MutableStateFlow)`, 'i'), 'use UserAction instead of a flag'],
  [/catch\s*\([^)]*\)\s*\{\s*\}/, 'log the failure or show it'],
  // The kit draws controls of its own, such as the track of a slider, and gives them their semantics.
  [/detectTapGestures/, 'use clickable, selectable or toggleable', /\/kit\//],
];
const groups: [files: string, rules: Rule[]][] = [
  ['extension/src/**/*.{ts,tsx}', web], ['site/*.tsx', web], ['android/app/src/main/kotlin/**/*.kt', kotlin],
];

const found: string[] = [];
for (const [files, rules] of groups) {
  for await (const file of new Glob(files).scan(root)) {
    const text = await Bun.file(`${root}/${file}`).text();
    for (const [rule, instead, except] of rules) {
      if (except?.test(file)) continue;
      for (const { index } of text.matchAll(new RegExp(rule, `g${rule.flags}`))) {
        found.push(`${file}:${text.slice(0, index).split('\n').length}  ${text.slice(index, index + 90).split('\n')[0]}   (${instead})`);
      }
    }
  }
}
if (found.length) {
  console.error(`${found.length} places that can hang or fail unseen:\n${found.join('\n')}`);
  process.exit(1);
}
console.log('Everything that waits goes through an action.');
