import { useRef } from 'preact/hooks';
import { DAY_MIN, type Window } from '../engine';
import { timeText } from '../words';

const STEP = 15;
const LAST = DAY_MIN - STEP;
const wrap = (value: number) => (value % DAY_MIN + DAY_MIN) % DAY_MIN;
const percent = (minute: number) => `${minute / DAY_MIN * 100}%`;
const hours = Array.from({ length: 9 }, (_, i) => i * 3);

type Part = 'start' | 'move' | 'end';
type Drag = { x: number; width: number; window: Window; part: Part };
type ScaleProps = { windows: Window[]; except: boolean; edit: (index: number, patch: Partial<Window>) => void };

function Lane({ window, index, edit }: { window: Window; index: number; edit: ScaleProps['edit'] }) {
  const lane = useRef<HTMLDivElement>(null);
  const drag = useRef<Drag | null>(null);
  const { start, end } = window;
  const wraps = end <= start;
  const tail = wraps ? DAY_MIN : end;
  const length = tail - start;
  const rest = wraps ? end : 0;
  const middle = length >= rest ? start + length / 2 : rest / 2;
  const range = `${timeText(start)} to ${timeText(end)}`;
  // Each knob is taken from its outer side, and from its inner side up to halfway to the other, so both can be reached when they touch.
  const last = end === 0 ? DAY_MIN : end;
  const knob = (minute: number, left: boolean) => ({
    class: `hours-knob ${left ? 'left' : 'right'}`, style: { '--minute': percent(minute), '--room': percent(Math.abs(last - start) / 2) },
  });

  const move = (part: Part, from: Window, minute: number) => {
    const next = part === 'move'
      ? { start: wrap(minute), end: wrap(from.end + minute - from.start) }
      : { [part]: wrap(minute) };
    if ((next.start ?? start) === start && (next.end ?? end) === end) return;
    edit(index, next);
  };

  const control = (part: Part) => ({
    onPointerDown(e: PointerEvent) {
      if (e.button !== 0 || !e.isPrimary || !lane.current) return;
      const target = e.currentTarget as HTMLElement;
      drag.current = { x: e.clientX, width: lane.current.getBoundingClientRect().width, part, window };
      target.focus({ preventScroll: true });
      target.setPointerCapture(e.pointerId);
    },
    onPointerMove(e: PointerEvent) {
      const gesture = drag.current;
      if (gesture?.part !== part || !(e.currentTarget as HTMLElement).hasPointerCapture(e.pointerId)) return;
      const delta = (e.clientX - gesture.x) * DAY_MIN / gesture.width;
      const original = gesture.window;
      const steps = Math.round(delta / STEP);
      if (part === 'move') move(part, original, original.start + steps * STEP);
      else move(part, original, steps ? Math.round(original[part] / STEP) * STEP + steps * STEP : original[part]);
    },
    onLostPointerCapture() { drag.current = null; },
    onKeyDown(e: KeyboardEvent) {
      const at = part === 'end' ? end : start;
      let next: number;
      switch (e.key) {
        case 'ArrowLeft': case 'ArrowDown': next = (part === 'move' ? at : Math.ceil(at / STEP) * STEP) - STEP; break;
        case 'ArrowRight': case 'ArrowUp': next = (part === 'move' ? at : Math.floor(at / STEP) * STEP) + STEP; break;
        case 'PageDown': next = at - 60; break;
        case 'PageUp': next = at + 60; break;
        case 'Home': next = 0; break;
        case 'End': next = LAST; break;
        default: return;
      }
      e.preventDefault();
      move(part, window, next);
    },
  });

  return <div class={`hours-lane${window.days.length ? '' : ' undated'}`} ref={lane} role="group" aria-label={`Hours ${index + 1} on the scale`}>
    <span class="hours-block" style={{ left: percent(start), width: percent(length) }} />
    {rest > 0 && <span class="hours-block" style={{ left: '0%', width: percent(rest) }} />}
    <div {...knob(start, start < last)} role="slider" tabIndex={0}
      aria-label={`Hours ${index + 1} start`} aria-valuemin={0} aria-valuemax={DAY_MIN - 1} aria-valuenow={start} aria-valuetext={timeText(start)} {...control('start')}><i /></div>
    <div class="hours-move" role="slider" tabIndex={0} style={{ '--minute': percent(middle), '--first': percent(start), '--span': percent(length), '--wrap': percent(rest) }}
      aria-label={`Move hours ${index + 1}`} aria-valuemin={0} aria-valuemax={DAY_MIN - 1} aria-valuenow={start} aria-valuetext={range} {...control('move')}><i /></div>
    <div {...knob(last, last <= start)} role="slider" tabIndex={0}
      aria-label={`Hours ${index + 1} end`} aria-valuemin={0} aria-valuemax={DAY_MIN - 1} aria-valuenow={end} aria-valuetext={timeText(end)} {...control('end')}><i /></div>
  </div>;
}

export function HoursScale({ windows, except, edit }: ScaleProps) {
  return <div class={`hours-scale${except ? ' except' : ''}`}>
    <div class="hours-ruler" aria-hidden="true">{hours.map(hour => <span key={hour}>{String(hour).padStart(2, '0')}</span>)}</div>
    <div class="hours-tracks">{windows.map((window, index) => <Lane key={index} window={window} index={index} edit={edit} />)}</div>
  </div>;
}
