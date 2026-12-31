import { levels } from '../keeper';

const first = levels[0]!.level;
const last = levels.at(-1)!.level;
const part = (level: number) => ({ '--part': (level - first) / (last - first) });

/** A slider with a stop for each level, and their names under it. A name can be pressed too. */
export function Levels({ value, set }: { value: number; set: (level: number) => void }) {
  return (
    <div class="levels">
      <input type="range" min={first} max={last} value={value} aria-label="Strictness" aria-valuetext={levels.find(l => l.level === value)?.name}
        style={part(value)} onInput={e => set(e.currentTarget.valueAsNumber)} />
      <div class="level-names" aria-hidden="true">
        {levels.map(({ level, name }) => <button key={level} type="button" tabIndex={-1} class={level === value ? 'on' : ''} style={part(level)} onClick={() => set(level)}>{name}</button>)}
      </div>
    </div>
  );
}
