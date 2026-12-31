import { useEffect, useRef, useState } from 'preact/hooks';
import { heldMinutes, holdProgress } from '../keeper';
import { minutesUnit } from '../words';
import { CountDial } from './instruments';

/** What started a hold: a pointer's id, a key, or a screen reader's click. Only the same one ends it. */
type By = number | string;
const READER = 'reader';

/**
 * Without an AI: the minutes grow while the button is held, and letting go opens for them. A screen reader cannot hold, so
 * its first click starts the count and its second one ends it. Anything else that takes the finger away opens nothing.
 */
export function HoldToOpen({ first, more, busy = false, onOpen }: { first: number; more: number; busy?: boolean; onOpen: (minutes: number) => void }) {
  const hold = useRef<{ by: By; from: number; frame: number } | null>(null);
  const arc = useRef<SVGCircleElement>(null);
  /** The minutes earned by the hold that is running, or null at rest. */
  const [minutes, setMinutes] = useState<number | null>(null);
  const [early, setEarly] = useState(false);
  const heldSince = (from: number) => (performance.now() - from) / 1000;

  const stop = () => {
    if (!hold.current) return;
    cancelAnimationFrame(hold.current.frame);
    hold.current = null;
    setMinutes(null);
  };
  const start = (by: By) => {
    if (hold.current || busy) return;
    const running = (hold.current = { by, from: performance.now(), frame: 0 });
    const draw = () => {
      const held = heldSince(running.from);
      setMinutes(heldMinutes(held, first, more));
      // Written past the renderer: it changes on every frame, the rest only once a minute.
      arc.current?.setAttribute('stroke-dasharray', `${holdProgress(held, first, more)} 1`);
      running.frame = requestAnimationFrame(draw);
    };
    setEarly(false);
    draw();
  };
  const release = (by: By) => {
    if (hold.current?.by !== by) return;
    const earned = heldMinutes(heldSince(hold.current.from), first, more);
    stop();
    if (earned) onOpen(earned);
    else setEarly(true);
  };
  const cancel = (by: By) => {
    if (hold.current?.by === by) stop();
  };
  useEffect(() => {
    const away = () => stop();
    addEventListener('blur', away);
    document.addEventListener('visibilitychange', away);
    return () => {
      removeEventListener('blur', away);
      document.removeEventListener('visibilitychange', away);
      stop();
    };
  }, []);

  const holding = minutes !== null;
  const reader = hold.current?.by === READER;
  const tooShort = `Hold at least ${first} seconds`;
  const label = !holding ? (early ? tooShort : 'Hold to open')
    : minutes ? `${reader ? 'Open' : 'Let go'} for ${minutes} min`
    : reader ? 'Counting' : 'Keep holding';
  const isKey = (key: string) => key === ' ' || key === 'Enter';
  return (
    <>
      <CountDial minutes={minutes ?? 0} unit={minutesUnit(minutes ?? 0)} arc={holding ? arc : null} />
      <p class="sr" role="status">{minutes ? `${minutes} ${minutesUnit(minutes)}` : early ? tooShort : ''}</p>
      <button
        type="button" class={`btn main hold${holding ? ' counting' : ''}`} aria-busy={busy}
        aria-description="Hold, then let go. With a screen reader, activate once to start the count and again to open."
        onPointerDown={e => {
          if (e.button) return;
          // A touch is captured by itself, and would not be seen to slide off.
          e.currentTarget.releasePointerCapture(e.pointerId);
          start(e.pointerId);
        }}
        onPointerUp={e => release(e.pointerId)} onPointerLeave={e => cancel(e.pointerId)} onPointerCancel={e => cancel(e.pointerId)}
        onBlur={stop} onContextMenu={e => e.preventDefault()}
        onClick={e => e.detail === 0 && (hold.current ? release(READER) : start(READER))}
        onKeyDown={e => {
          if (!isKey(e.key)) return;
          // Or the key would click too.
          e.preventDefault();
          if (!e.repeat) start(e.key);
        }}
        onKeyUp={e => {
          if (!isKey(e.key)) return;
          e.preventDefault();
          release(e.key);
        }}
      >{label}</button>
    </>
  );
}
