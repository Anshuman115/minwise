import { useEffect, useRef, useState } from 'preact/hooks';

/** Acts only when held for the whole time. Letting go early empties it. A screen reader, whose click has no pointer, acts at once. */
export function HoldButton({ seconds, label, hint, busy = false, onDone }: { seconds: number; label: string; hint?: string; busy?: boolean; onDone: () => void }) {
  const timer = useRef(0);
  const [held, setHeld] = useState(false);
  const down = () => {
    if (timer.current || busy) return;
    setHeld(true);
    timer.current = window.setTimeout(onDone, seconds * 1000);
  };
  const up = () => {
    clearTimeout(timer.current);
    timer.current = 0;
    setHeld(false);
  };
  useEffect(() => () => clearTimeout(timer.current), []);
  return (
    <button
      type="button" class={`btn main hold${held ? ' held' : ''}`} style={{ '--seconds': `${seconds}s` }} aria-description={hint} aria-busy={busy}
      onPointerDown={e => e.button === 0 && down()} onPointerUp={up} onPointerLeave={up} onPointerCancel={up} onBlur={up}
      onContextMenu={e => e.preventDefault()} onClick={e => e.detail === 0 && onDone()} onKeyUp={up}
      onKeyDown={e => {
        if (e.key !== ' ' && e.key !== 'Enter') return;
        // Or the key would click too.
        e.preventDefault();
        down();
      }}
    ><i /><span>{held ? 'Keep holding' : label}</span></button>
  );
}
