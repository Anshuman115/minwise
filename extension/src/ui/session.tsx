import { useEffect, useRef, useState } from 'preact/hooks';
import { endSession } from '../actions';
import { MIN, phaseAt } from '../engine';
import { countdown, list, span } from '../words';
import { Air, Digits } from './horizon';
import { data, mount, now, site, tall } from './kit';
import { focusLight } from './sky';

function EndButton() {
  const timer = useRef(0);
  const [held, setHeld] = useState(false);
  const down = () => {
    if (held) return;
    setHeld(true);
    timer.current = window.setTimeout(endSession, 2000);
  };
  const up = () => {
    clearTimeout(timer.current);
    setHeld(false);
  };
  return (
    <button
      class={`btn hold end ${held ? 'held' : ''}`} aria-describedby="hold-hint"
      onPointerDown={down} onPointerUp={up} onPointerLeave={up} onPointerCancel={up} onBlur={up}
      onKeyDown={e => (e.key === ' ' || e.key === 'Enter') && down()} onKeyUp={up}
    ><i /><span>{held ? 'Keep holding' : 'Hold to end'}</span><span class="vh" id="hold-hint">Press and hold for two seconds</span></button>
  );
}

function Session() {
  const horizon = Math.round(tall.value * .64);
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
      <Air horizon={horizon} below={tall.value - horizon}>
        <h1>No session is running.</h1>
        <a class="btn main" href="app.html#focus">Set up a session</a>
      </Air>
    );
  }
  const at = phaseAt(session, now.value);
  const resting = at.phase === 'break';
  const part = Math.min(1, at.leftMs / ((resting ? session.breakMin : session.focusMin) * MIN));
  const names = list(session.targets.map(t => site(t)?.title ?? t));
  document.title = `${countdown(at.leftMs)} ${resting ? 'break' : 'focus'}`;
  return (
    <>
      <Air horizon={horizon} below={tall.value - horizon} light={{ ...focusLight(part), tone: resting ? 'warm' : 'cool' }} reach={Infinity} sun={9}>
        <p class="reading long" role="timer" aria-label={`${span(Math.ceil(at.leftMs / MIN))} left`}><Digits text={countdown(at.leftMs)} /></p>
      </Air>
      <footer class="session-foot">
        <div><p>{session.rounds > 1 ? `Round ${at.round} of ${session.rounds}` : span(session.focusMin)}</p><p class="muted">{resting ? `Break. ${names} open.` : `${names} closed`}</p></div>
        <EndButton />
      </footer>
    </>
  );
}

await mount(() => <Session />);
