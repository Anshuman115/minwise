import type { ComponentChildren } from 'preact';
import { useLayoutEffect, useMemo, useRef, useState } from 'preact/hooks';
import { DAY_MIN, type Stretch } from '../engine';
import { span } from '../words';
import { NIGHT, padOf, sky, type Light } from './sky';

type Dial = { value: number; min: number; max: number; step?: number; label: string; onInput: (value: number) => void };
type AirProps = {
  horizon: number;
  light?: Light;
  /** The widest the path of the light gets, so it stays near what it belongs to. */
  reach?: number;
  sun?: number;
  /** How much of the land belongs to this block, below the top of the horizon. */
  below?: number;
  dial?: Dial | false;
  children?: ComponentChildren;
};

const bound = (value: number, min: number, max: number) => Math.min(max, Math.max(min, value));

/** The sky with what stands in it. With a dial, dragging the sun along the horizon sets the value. */
export function Air({ horizon, light = NIGHT, reach = 1100, sun = 5, below = 56, dial, children }: AirProps) {
  const canvas = useRef<HTMLCanvasElement>(null);
  const view = useRef<ReturnType<typeof sky> | null>(null);
  const { at, power, tone } = light;
  useLayoutEffect(() => {
    view.current = sky(canvas.current!, { horizon, reach, sun });
    return view.current.stop;
  }, []);
  useLayoutEffect(() => view.current!.shape({ horizon, reach, sun }), [horizon, reach, sun]);
  useLayoutEffect(() => view.current!.set({ at, power, tone }), [at, power, tone]);
  return (
    <div class="air" style={{ height: `${horizon + below}px` }}>
      <canvas ref={canvas} aria-hidden="true" style={{ height: `${horizon + 170}px` }} />
      {dial && <Slide {...dial} horizon={horizon} reach={reach} />}
      <div class="aloft">{children}</div>
    </div>
  );
}

function Slide({ value, min, max, step = 1, label, onInput, horizon, reach }: Dial & { horizon: number; reach: number }) {
  const set = (raw: number) => {
    const next = bound(Math.round(raw / step) * step, min, max);
    if (next !== value) onInput(next);
  };
  const drag = (e: PointerEvent & { currentTarget: HTMLElement }) => {
    const box = e.currentTarget.getBoundingClientRect(), pad = padOf(box.width, reach);
    set((e.clientX - box.left - pad) / (box.width - 2 * pad) * max);
  };
  const keys: Record<string, number> = {
    ArrowRight: value + step, ArrowUp: value + step, ArrowLeft: value - step, ArrowDown: value - step,
    PageUp: value + 10, PageDown: value - 10, Home: min, End: max,
  };
  return (
    <div
      class="dial" role="slider" tabIndex={0} style={{ top: `${horizon - 100}px`, '--reach': `${reach}px` }}
      aria-label={label} aria-valuemin={min} aria-valuemax={max} aria-valuenow={value} aria-valuetext={span(value)}
      onPointerDown={e => {
        if (e.button) return;
        e.currentTarget.setPointerCapture(e.pointerId);
        drag(e);
      }}
      onPointerMove={e => e.currentTarget.hasPointerCapture(e.pointerId) && drag(e)}
      onKeyDown={e => {
        const next = keys[e.key];
        if (next === undefined) return;
        e.preventDefault();
        set(next);
      }}
    ><span aria-hidden="true">{span(min)}</span><span aria-hidden="true">{span(max)}</span></div>
  );
}

/** Every digit gets the same width, so a countdown never jumps. */
export function Digits({ text }: { text: string | number }) {
  return <span class="digits"><span class="vh">{text}</span>{[...String(text)].map((c, i) => <i key={i} class={c === ':' ? 'colon' : ''} aria-hidden="true">{c}</i>)}</span>;
}

export function Measure({ value }: { value: number }) {
  return <span class="measure">{span(value).split(' ').map((part, i) => (i % 2 ? <small key={i}> {part} </small> : <span key={i}>{part}</span>))}</span>;
}

/** Whole minutes up to an hour, then steps of five. */
const stopOf = (minutes: number) => (minutes <= 60 ? minutes : 60 + Math.round((minutes - 60) / 5));
const minutesAt = (stop: number) => (stop <= 60 ? stop : 60 + (stop - 60) * 5);

export function Range({ value, min, max, label, onInput }: Dial) {
  const [first, last, stop] = [min, max, value].map(stopOf) as [number, number, number];
  return (
    <div class="range">
      <output aria-hidden="true"><Measure value={value} /></output>
      <input type="range" min={first} max={last} value={stop} aria-label={label} aria-valuetext={span(value)}
        style={{ '--part': (stop - first) / (last - first) }} onInput={e => onInput(minutesAt(e.currentTarget.valueAsNumber))} />
    </div>
  );
}

function useWidth() {
  const ref = useRef<HTMLDivElement>(null);
  const [width, set] = useState(0);
  useLayoutEffect(() => {
    const watch = new ResizeObserver(() => set(ref.current!.clientWidth));
    watch.observe(ref.current!);
    return () => watch.disconnect();
  }, []);
  return [ref, width] as const;
}

const QUARTER = 15;
const BELL = 42;
const POINTS = 160;

/** The day so far as one smooth line, and the hours in which a rule closes something as a red rule under it. */
export function DayCurve({ quarters, minute, shut, height, label }: { quarters: Record<string, number>; minute: number; shut: Stretch[]; height: number; label: string }) {
  const [ref, w] = useWidth();
  const { line, now, y } = useMemo(() => {
    const uses = Object.entries(quarters).map(([q, seconds]) => [(Number(q) + .5) * QUARTER, seconds / 60] as const);
    const level = Array.from({ length: POINTS + 1 }, (_, i) => {
      const t = i / POINTS * DAY_MIN;
      return uses.reduce((sum, [middle, minutes]) => sum + minutes * Math.exp(-(((t - middle) / BELL) ** 2)), 0);
    });
    const now = Math.round(minute / DAY_MIN * POINTS), top = Math.max(16, ...level.slice(0, now + 1));
    const y = (i: number) => height - 3 - level[i]! / top * (height - 16);
    return { now, y: y(now), line: level.slice(0, now + 1).map((_, i) => `${i ? 'L' : 'M'}${(i / POINTS * w).toFixed(1)} ${y(i).toFixed(1)}`).join('') };
  }, [quarters, minute, height, w]);
  const x = (m: number) => m / DAY_MIN * w;
  const at = now / POINTS * w;
  return (
    <div class="day-curve" ref={ref} role="img" aria-label={label} style={{ height: `${height + 32}px` }}>
      {w > 0 && (
        <svg width={w} height={height + 32} aria-hidden="true">
          <defs><linearGradient id="day-fill" x2="0" y2="1"><stop stop-color="var(--cool)" stop-opacity=".38" /><stop offset="1" stop-color="var(--cool)" stop-opacity="0" /></linearGradient></defs>
          <path d={`${line}V${height}H0Z`} fill="url(#day-fill)" />
          <path d={line} fill="none" stroke="var(--cool)" stroke-width="1.75" stroke-linejoin="round" />
          <path d={`M0 ${height + 6}H${w}`} stroke="var(--line)" stroke-width="2" />
          {shut.map(([from, to]) => <path key={from} d={`M${x(from)} ${height + 6}H${x(to)}`} stroke="var(--stop)" stroke-width="2" />)}
          <circle cx={at} cy={y} r="8" fill="var(--cool)" opacity=".22" /><circle cx={at} cy={y} r="3.5" fill="var(--text)" />
          {[0, 6, 12, 18, 24].map(h => <text key={h} x={x(h * 60)} y={height + 27} text-anchor={h === 0 ? 'start' : h === 24 ? 'end' : 'middle'}>{h}</text>)}
        </svg>
      )}
    </div>
  );
}

/** A day from midnight to midnight with its closed hours in red. */
export function DayLine({ shut }: { shut: Stretch[] }) {
  return <div class="day-line" aria-hidden="true">{shut.map(([from, to]) => <i key={from} style={{ left: `${from / DAY_MIN * 100}%`, width: `${(to - from) / DAY_MIN * 100}%` }} />)}</div>;
}

export function Week({ days, goal }: { days: { name: string; minutes: number }[]; goal: number }) {
  const most = Math.max(goal, ...days.map(d => d.minutes)) * 1.12;
  return (
    <ol class="week" style={{ '--goal': `${goal / most * 100}%` }}>
      {days.map(({ name, minutes }, i) => (
        <li key={i} aria-label={`${name}, ${span(minutes)}`}>
          <span aria-hidden="true"><i class={minutes > goal ? 'over' : i === days.length - 1 ? 'now' : ''} style={{ height: `${minutes / most * 100}%` }} /></span>
          <b aria-hidden="true">{Math.round(minutes)}</b><small aria-hidden="true">{name.slice(0, name === 'Today' ? 5 : 3)}</small>
        </li>
      ))}
    </ol>
  );
}
