import { useEffect, useRef, useState } from 'preact/hooks';

/** Acts only when held for the whole time. Letting go early empties it. */
export function HoldButton({ seconds, label, hint, onDone }: { seconds: number; label: string; hint?: string; onDone: () => void }) {
  const timer = useRef(0);
  const [held, setHeld] = useState(false);
  const down = () => {
    if (timer.current) return;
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
      type="button" class={`btn main hold${held ? ' held' : ''}`} style={{ '--seconds': `${seconds}s` }} aria-description={hint}
      onPointerDown={e => e.button === 0 && down()} onPointerUp={up} onPointerLeave={up} onPointerCancel={up} onBlur={up}
      onContextMenu={e => e.preventDefault()} onKeyDown={e => (e.key === ' ' || e.key === 'Enter') && down()} onKeyUp={up}
    ><i /><span>{held ? 'Keep holding' : label}</span></button>
  );
}
