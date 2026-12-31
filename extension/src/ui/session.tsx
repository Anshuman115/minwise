import { useEffect } from 'preact/hooks';
import { refused } from '../action';
import { phaseAt } from '../engine';
import { countdown, list } from '../words';
import { data, mount, now, site } from './kit';
import { Running } from './running';

function Session() {
  useEffect(() => {
    // Refused when the battery is low or the tab is hidden. The session itself does not need it.
    const wake = () => {
      navigator.wakeLock?.request('screen').catch(refused('keep the screen on'));
    };
    wake();
    document.addEventListener('visibilitychange', wake);
    return () => document.removeEventListener('visibilitychange', wake);
  }, []);

  const { session } = data.value.live;
  if (!session) {
    return (
      <main class="session-page">
        <h1>No session is running</h1>
        <a class="btn main" href="app.html#focus">Set up a session</a>
      </main>
    );
  }
  const { phase, leftMs } = phaseAt(session, now.value);
  const resting = phase === 'break';
  const names = list(session.targets.map(t => site(t)?.title ?? t));
  document.title = `${countdown(leftMs)} ${resting ? 'break' : 'focus'}`;
  return (
    <main class="session-page">
      <h1>{resting ? 'Break' : 'Focus'}</h1>
      <p class="muted">{resting ? `${names} open` : `${names} closed`}</p>
      <Running session={session} />
    </main>
  );
}

await mount(() => <Session />);
