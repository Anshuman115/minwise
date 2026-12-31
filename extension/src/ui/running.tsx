import { endSession } from '../actions';
import { clockAt, MIN, phaseAt, sessionMs } from '../engine';
import type { Data } from '../store';
import { countdown, span, timeText } from '../words';
import { useAction } from './action';
import { Rounds } from './instruments';
import { HoldButton } from './hold';
import { now } from './kit';

export function Running({ session }: { session: NonNullable<Data['live']['session']> }) {
  const { phase, round, leftMs } = phaseAt(session, now.value);
  const end = useAction(() => endSession(), { once: true, failed: 'The session could not be ended.' });
  const time = (at: number) => timeText(clockAt(at).minute);
  const elapsed = now.value - session.startedAt;
  let from = 0;
  const parts = Array.from({ length: session.rounds * 2 - 1 }, (_, i) => {
    const minutes = i % 2 ? session.breakMin : session.focusMin;
    const done = Math.min(1, Math.max(0, (elapsed - from) / (minutes * MIN)));
    from += minutes * MIN;
    return { minutes, done };
  });
  return (
    <div class="running">
      <p class="count" role="timer" aria-label={`${span(Math.ceil(leftMs / MIN))} left`}>{countdown(leftMs)}</p>
      <p>{phase === 'break' ? `Back at ${time(now.value + leftMs)}` : round < session.rounds ? `Break at ${time(now.value + leftMs)}` : 'Last round'}</p>
      <div class="progress">
        <Rounds parts={parts} />
        <p><span>{session.rounds > 1 ? `Round ${round} of ${session.rounds}` : span(session.focusMin)}</span><span>Done at {time(session.startedAt + sessionMs(session))}</span></p>
      </div>
      <HoldButton seconds={2} label="Hold to end" hint="Press and hold for two seconds" busy={end.locked} onDone={() => end.run()} />
    </div>
  );
}
