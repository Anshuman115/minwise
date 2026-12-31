/** The drawn parts. Plain SVG that takes numbers and takes its colours from the CSS variables around it. */
import type { ComponentChildren, RefObject } from 'preact';
import { useEffect, useRef } from 'preact/hooks';
import limits from '../../../shared/limits.json';
import { DAY_MIN as DAY, type Stretch } from '../engine';
import { space } from '../tokens';
import { timeText } from '../words';

const TAU = Math.PI * 2;
const bound = (value: number, min: number, max: number) => Math.min(max, Math.max(min, value));
/** A point on a circle, with the angle clockwise from twelve o'clock. */
const at = (cx: number, cy: number, r: number, angle: number) => [cx + r * Math.sin(angle), cy - r * Math.cos(angle)] as const;
const spoke = (cx: number, cy: number, from: number, to: number, angle: number) => `M${at(cx, cy, from, angle).join(' ')}L${at(cx, cy, to, angle).join(' ')}`;

/** One tick for each minute of the goal, the used ones lit. Longer goals than 120 minutes are scaled. */
export function MinuteArc({ used, total }: { used: number; total: number }) {
  const ticks = bound(Math.round(total), 2, 120);
  const lit = Math.round(bound(used / total, 0, 1) * ticks);
  let on = '', off = '';
  for (let i = 0; i < ticks; i++) {
    const path = spoke(175, 262, 226, 246, -.72 + 1.44 * i / (ticks - 1));
    if (i < lit) on += path;
    else off += path;
  }
  return (
    <svg class="arc" viewBox="0 0 350 100" width="350" height="100" aria-hidden="true" stroke-width="2" fill="none">
      <path class="white" d={on} />
      <path class="unlit" d={off} />
    </svg>
  );
}

type DialProps = {
  value: number;
  unit: string;
  min?: number;
  /** The highest value on offer. */
  max?: number;
  /** What one full turn stands for. */
  scale?: number;
  step?: number;
  label: string;
  valueText: string;
  autoFocus?: boolean;
  onInput: (value: number) => void;
};

export function Dial({ value, unit, min = 1, max = 60, scale = 60, step = 1, label, valueText, autoFocus, onInput }: DialProps) {
  const ref = useRef<SVGSVGElement>(null);
  /** Where the finger is, and how far it has turned in all, so that the value never jumps across the top. */
  const turn = useRef({ last: 0, raw: 0 });
  useEffect(() => {
    if (autoFocus) ref.current!.focus();
  }, []);
  const set = (raw: number) => {
    const next = bound(Math.round(raw / step) * step, min, max);
    if (next !== value) onInput(next);
  };
  const pointed = (e: PointerEvent) => {
    const box = ref.current!.getBoundingClientRect();
    const angle = Math.atan2(e.clientX - box.x - box.width / 2, box.y + box.height / 2 - e.clientY);
    return (angle < 0 ? angle + TAU : angle) / TAU * scale;
  };
  const keys: Record<string, number> = {
    ArrowRight: value + step, ArrowUp: value + step, ArrowLeft: value - step, ArrowDown: value - step,
    PageUp: value + 10, PageDown: value - 10, Home: min, End: max,
  };
  const [x, y] = at(122, 122, 88, value / scale * TAU);
  const slider = {
    role: 'slider' as const, tabindex: 0, 'aria-label': label, 'aria-valuemin': min, 'aria-valuemax': max, 'aria-valuenow': value, 'aria-valuetext': valueText,
    onPointerMove: (e: PointerEvent) => {
      if (!ref.current!.hasPointerCapture(e.pointerId)) return;
      const next = pointed(e);
      let by = next - turn.current.last;
      if (Math.abs(by) > scale / 2) by -= Math.sign(by) * scale;
      turn.current = { last: next, raw: turn.current.raw + by };
      set(turn.current.raw);
    },
    onKeyDown: (e: KeyboardEvent) => {
      const next = keys[e.key];
      if (next === undefined) return;
      e.preventDefault();
      set(next);
    },
  };
  const grab = (e: PointerEvent) => {
    if (e.button) return;
    ref.current!.setPointerCapture(e.pointerId);
    const last = pointed(e);
    // Past what is on offer, the nearer of the two ends is meant.
    const raw = last > (max + scale) / 2 ? last - scale : last;
    turn.current = { last, raw };
    set(raw);
  };
  return (
    <svg ref={ref} class="dial" viewBox="0 0 244 244" width="244" height="244" {...slider}>
      <Face value={value} unit={unit} max={max} scale={scale}>
        <Turned pathLength={scale} stroke-dasharray={`${value} ${scale}`} />
        <circle class="knob dot" cx={x} cy={y} r="9" />
      </Face>
      {/* Only the outer half turns, so a swipe over the number still scrolls the page. */}
      <circle class="ring" cx="122" cy="122" r="91.5" fill="none" stroke="transparent" stroke-width="61" onPointerDown={grab} />
    </svg>
  );
}

/** The plate, ticks and number of a dial, with [children] between the ticks and the number. */
function Face({ value, unit, max, scale, children }: { value: number; unit: string; max: number; scale: number; children: ComponentChildren }) {
  let lit = '', offered = '', rest = '';
  for (let i = 0; i < 60; i++) {
    const path = spoke(122, 122, 98, 110, i / 60 * TAU);
    const stands = i / 60 * scale;
    if (i && stands <= value) lit += path;
    else if (stands <= max) offered += path;
    else rest += path;
  }
  return (
    <>
      <circle class="plate" cx="122" cy="122" r="78" />
      <g stroke-width="2.4" fill="none">
        <path class="lit" d={lit} />
        <path class="soft" d={offered} />
        <path class="unlit" d={rest} />
      </g>
      {children}
      <g aria-hidden="true">
        <text class="number" x="122" y="138">{value}</text>
        <text x="122" y="164">{unit}</text>
      </g>
    </>
  );
}

const Turned = ({ arc, ...rest }: { pathLength: number; 'stroke-dasharray': string; arc?: RefObject<SVGCircleElement | null> }) => (
  <circle ref={arc} class="turned" cx="122" cy="122" r="88" fill="none" stroke-width="6" transform="rotate(-90 122 122)" {...rest} />
);

/** The dial with nothing to turn: the minutes earned by a hold. Its ring is filled towards the next one through [arc]. */
export function CountDial({ minutes, unit, arc }: { minutes: number; unit: string; arc: RefObject<SVGCircleElement | null> | null }) {
  return (
    <svg class="dial" viewBox="0 0 244 244" width="244" height="244" aria-hidden="true">
      <Face value={minutes} unit={unit} max={limits.maxPass} scale={limits.maxPass}>
        {arc && <Turned arc={arc} pathLength={1} stroke-dasharray="0 1" />}
      </Face>
    </svg>
  );
}

/** A day from midnight to midnight: the closed part lit, a dot at now. */
export function Strip({ shut, now }: { shut: Stretch[]; now: number }) {
  const x = (minute: number) => `${minute / DAY * 100}%`;
  return (
    <svg class="strip" height="12" aria-hidden="true" stroke-width="4" stroke-linecap="round">
      <line class="unlit" x1="0" x2="100%" y1="6" y2="6" />
      {shut.map(([from, to]) => <line key={from} class="lit" x1={x(from)} x2={x(to)} y1="6" y2="6" />)}
      <circle class="dot" cx={x(now)} cy="6" r="6" />
    </svg>
  );
}

/** A daily limit as dashes, the used ones lit. */
export function Segments({ used, total }: { used: number; total: number }) {
  const dashes = bound(Math.round(total), 1, 30);
  const lit = Math.round(bound(used / total, 0, 1) * dashes);
  return (
    <svg class="segments" height="12" aria-hidden="true">
      {Array.from({ length: dashes }, (_, i) => (
        <rect key={i} class={i < lit ? 'dash used' : 'dash'} x={`${i * 100 / dashes}%`} y="4" width={`${70 / dashes}%`} height="4" rx="2" />
      ))}
    </svg>
  );
}

/** Minutes of the last days as bars, today white, with the goal as a dashed line. */
export function Week({ days, goal }: { days: { name: string; minutes: number }[]; goal: number }) {
  const height = 56;
  const most = Math.max(goal, ...days.map(d => d.minutes)) * 1.1;
  const y = (minutes: number) => height - 3 - minutes / most * (height - 6);
  return (
    <svg class="bars" height={height} role="img" aria-label={days.map(d => `${d.name} ${Math.round(d.minutes)} min`).join(', ')}>
      <line class="goal" x1="0" x2="100%" y1={y(goal)} y2={y(goal)} stroke-dasharray="2 5" />
      {days.map((d, i) => {
        const x = `${(i + .5) * 100 / days.length}%`;
        return <line key={i} class={i === days.length - 1 ? 'white' : 'lit'} x1={x} x2={x} y1={height - 3} y2={y(d.minutes)} stroke-width="6" stroke-linecap="round" />;
      })}
    </svg>
  );
}

const QUARTER = 15;
const BELL = 42;
const POINTS = 160;
const HEIGHT = 62;

/** The day so far as one smooth line. `quarters` holds the seconds used in each quarter of an hour. */
export function DayCurve({ quarters, minute, label }: { quarters: Record<string, number>; minute: number; label: string }) {
  const uses = Object.entries(quarters).map(([q, seconds]) => [(Number(q) + .5) * QUARTER, seconds / 60] as const);
  const level = Array.from({ length: POINTS + 1 }, (_, i) => {
    const t = i / POINTS * DAY;
    return uses.reduce((sum, [middle, minutes]) => sum + minutes * Math.exp(-(((t - middle) / BELL) ** 2)), 0);
  });
  const now = Math.round(minute / DAY * POINTS), top = Math.max(16, ...level.slice(0, now + 1));
  const y = (i: number) => HEIGHT - 4 - level[i]! / top * (HEIGHT - 12);
  const line = level.slice(0, now + 1).map((_, i) => `${i ? 'L' : 'M'}${i} ${y(i).toFixed(1)}`).join('');
  return (
    <svg class="curve" height={HEIGHT + 30} role="img" aria-label={label}>
      <svg width="100%" height={HEIGHT} viewBox={`0 0 ${POINTS} ${HEIGHT}`} preserveAspectRatio="none" overflow="visible">
        <path class="lit" d={line} fill="none" stroke-width="2.5" stroke-linecap="round" stroke-linejoin="round" vector-effect="non-scaling-stroke" />
      </svg>
      <line class="unlit" x1="0" x2="100%" y1={HEIGHT + 6} y2={HEIGHT + 6} />
      <circle class="dot" cx={`${now / POINTS * 100}%`} cy={y(now)} r="6" />
      {[6, 12, 18].map(hour => <text key={hour} x={`${hour / 24 * 100}%`} y={HEIGHT + 24}>{timeText(hour * 60)}</text>)}
    </svg>
  );
}

/** Rounds and breaks in proportion to their length, each filled as far as it is done (0 to 1). */
export function Rounds({ parts }: { parts: { minutes: number; done: number }[] }) {
  const all = parts.reduce((sum, p) => sum + p.minutes, 0);
  let before = 0;
  return (
    <svg class="rounds" height="8" aria-hidden="true">
      {parts.map((p, i) => {
        const x = before / all * 100, width = p.minutes / all * 100;
        before += p.minutes;
        const gap = i < parts.length - 1 ? space.xs : 0;
        return (
          <g key={i}>
            <rect class="part" x={`${x}%`} height="8" rx="4" style={{ width: `calc(${width}% - ${gap}px)` }} />
            {p.done > 0 && <rect class="part done" x={`${x}%`} height="8" rx="4" style={{ width: `calc((${width}% - ${gap}px) * ${p.done})` }} />}
          </g>
        );
      })}
    </svg>
  );
}
