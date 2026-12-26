import { render } from 'preact';
import { useEffect, useRef, useState } from 'preact/hooks';
import { MIN, phaseAt } from '../engine';
import { change, record } from '../store';
import { countdown, list, span } from '../words';
import { connect, data, now, site } from './kit';
import { Case, SessionBlade } from './tape';

/** Ends only when held for two seconds, so a stray click cannot. */
function EndButton({ onEnd }: { onEnd: () => void }) {
  const timer = useRef(0);
  const [held, setHeld] = useState(false);
  const down = () => {
    if (held) return;
    setHeld(true);
    timer.current = window.setTimeout(onEnd, 2000);
  };
  const up = () => {
    clearTimeout(timer.current);
    setHeld(false);
  };
  return (
    <button
      class={`btn end ${held ? 'held' : ''}`} aria-describedby="hold-hint"
      onPointerDown={down} onPointerUp={up} onPointerLeave={up} onPointerCancel={up} onBlur={up}
      onKeyDown={e => (e.key === ' ' || e.key === 'Enter') && down()} onKeyUp={up}
    ><i /><span>{held ? 'Keep holding' : 'Hold to end'}</span><span class="vh" id="hold-hint">Press and hold for two seconds</span></button>
  );
}

function Session() {
  const [size, setSize] = useState({ w: innerWidth, h: innerHeight });
  useEffect(() => {
    const read = () => setSize({ w: innerWidth, h: innerHeight });
    addEventListener('resize', read);
    return () => removeEventListener('resize', read);
  }, []);
  useEffect(() => {
    // Refused when the battery is low or the tab is hidden. The session itself does not need it.
    const wake = () => void navigator.wakeLock?.request('screen').catch(() => undefined);
    wake();
    document.addEventListener('visibilitychange', wake);
    return () => document.removeEventListener('visibilitychange', wake);
  }, []);

  const { session } = data.value.live;
  if (!session) {
    return (
      <div class="session-empty graphite">
        <Case />
        <h1>The tape is wound in. No session is running.</h1>
        <div><a class="btn main" href="app.html#focus">Set up a session</a></div>
      </div>
    );
  }
  const at = phaseAt(session, now.value - session.startedAt);
  const length = at.phase === 'break' ? session.breakMin : session.focusMin;
  const left = Math.min(1, at.leftMs / (length * MIN));
  const mouth = size.w <= 700 ? 20 : 42;
  const front = Math.round(mouth + left * (size.w - mouth));
  const names = list(session.targets.map(t => site(t)?.title ?? t));
  const status = at.phase === 'break' ? `Break. ${names} open.` : `${names} closed`;
  const round = session.rounds > 1 ? `Round ${at.round} of ${session.rounds}` : span(session.focusMin);
  const end = async () => {
    const focused = Math.floor((now.value - session.startedAt) / MIN);
    if (focused) await record({ kind: 'session', target: '', minutes: Math.min(focused, session.focusMin * session.rounds) });
    await change('live', l => ({ ...l, session: null }));
  };
  const face = (
    <>
      <div class="num time">{countdown(at.leftMs)}</div>
      <div class="foot"><div class="tight"><span>{round}</span><span>{status}</span></div></div>
    </>
  );
  document.title = `${countdown(at.leftMs)} ${at.phase === 'break' ? 'break' : 'focus'}`;
  return (
    <div class="reel graphite" style={{ '--front': `${front}px`, '--mouth': `${mouth - 4}px` }}>
      <div class="layer under" role="timer" aria-label={`${span(Math.ceil(at.leftMs / MIN))} left`}>{face}</div>
      <SessionBlade max={length} length={size.w} depth={size.h}>
        <div class="layer over">{face}</div>
      </SessionBlade>
      <div class="reel-mouth" aria-hidden="true" />
      <div class="acts"><EndButton onEnd={end} /></div>
    </div>
  );
}

await connect();
render(<Session />, document.getElementById('root')!);
