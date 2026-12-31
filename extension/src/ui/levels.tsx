import { levels } from '../keeper';

/** Five buttons with rising bars. */
export function Levels({ value, set }: { value: number; set: (level: number) => void }) {
  return (
    <div class="levels" role="radiogroup" aria-label="Strictness">
      {levels.map(({ level, name }) => (
        <label key={level}><input type="radio" name="level" aria-label={name} checked={level === value} onChange={() => set(level)} /><span><i style={{ height: `${10 + level * 7}px` }} /></span></label>
      ))}
    </div>
  );
}
