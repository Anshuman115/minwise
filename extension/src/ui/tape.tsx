import type { ComponentChildren } from 'preact';
import { useLayoutEffect, useMemo, useRef, useState } from 'preact/hooks';
import { span } from '../words';
import { caseDrawing } from './case';

/** Measures the channel so the graduations can sit on whole pixels. */
function useSize() {
  const ref = useRef<HTMLDivElement>(null);
  const [size, set] = useState({ w: 0, h: 0 });
  useLayoutEffect(() => {
    const el = ref.current!;
    const read = () => {
      const w = el.clientWidth, h = el.clientHeight;
      set(prev => prev.w === w && prev.h === h ? prev : { w, h });
    };
    read();
    const watch = new ResizeObserver(read);
    watch.observe(el);
    return () => watch.disconnect();
  }, []);
  return [ref, size] as const;
}

function ticks(length: number, depth: number, max: number, scale: boolean, full: boolean) {
  const px = length / max;
  const [short, mid, long] = full && px >= 52 ? [1, 1, 1] : px >= 12 ? [1, 5, 5] : px >= 4 ? [1, 5, 15] : px >= .8 ? [5, 15, 60] : px >= .27 ? [15, 60, 180] : [60, 180, 360];
  const paths = { long: '', mid: '', short: '' };
  const marks: { x: number; text: string; stamp: boolean }[] = [];
  const ruler = Math.min(depth, 156);
  for (let m = 0; m < max; m += short) {
    const kind = m % long === 0 ? 'long' : m % mid === 0 ? 'mid' : 'short';
    const x = Math.round(m * px) + .5;
    paths[kind] += `M${x} 1v${Math.round(ruler * (kind === 'long' ? .6 : kind === 'mid' ? .42 : .26))}`;
    if (scale && kind === 'long' && x + (full ? 48 : 32) < length && long * px >= (full ? 48 : 30)) {
      marks.push({ x: full && m === 0 ? 45 : x + 5, text: String(max === 1440 ? m / 60 : m), stamp: m !== 0 && m % 60 === 0 });
    }
  }
  return { ...paths, marks };
}

let ids = 0;
const useId = () => useMemo(() => `tape${++ids}`, []);

type CaseName = 'side' | 'side-locked' | 'hero' | 'compact' | `voice-${string}`;
export function Case({ of = 'side', priority = false }: { of?: CaseName; priority?: boolean }) {
  if (of === 'compact') return <span class="case-picture compact" aria-hidden="true" dangerouslySetInnerHTML={{ __html: caseDrawing() }} />;
  const [width, height] = of === 'hero' ? [1128, 900] : of === 'voice-coach' ? [875, 640] : of.startsWith('voice-') ? [587, 640] : [522, 560];
  return <span class="case-picture" style={{ '--aspect': String((of === 'voice-coach' ? 587 : width) / height) }}>
    <img src={`art/${of}.webp`} width={width} height={height} alt="" decoding="async" fetchPriority={priority ? 'high' : 'auto'} draggable={false} />
  </span>;
}

const noRanges: [number, number][] = [];
type TapeProps = {
  value: number;
  max: number;
  height?: number;
  labels?: boolean;
  shut?: [number, number][];
  goal?: number;
  label?: string;
  housed?: boolean | 'compact';
};

type DrawingProps = Omit<TapeProps, 'height' | 'label' | 'housed'> & {
  length: number;
  depth: number;
  hanging?: boolean;
  hook?: boolean;
  full?: boolean;
  housed?: boolean;
};

function Blade({ value, max, length, depth, labels = false, shut = noRanges, goal, hanging = false, hook = true, full = false, housed = false }: DrawingProps) {
  const id = useId();
  const lines = useMemo(() => ticks(length, depth, max, labels, full), [length, depth, max, labels, full]);
  const x = Math.round(Math.max(0, Math.min(value / max, 1)) * length);
  const edge = Math.round((goal ?? 0) / max * length) + .5;
  const y = Math.min(depth - 5, Math.round(depth * .78), full ? 146 : 128);
  const depthClass = full ? ' full' : depth >= 52 ? ' deep' : '';
  return <svg aria-hidden="true" class={`blade${depthClass}`} viewBox={`0 0 ${hanging ? depth : length} ${hanging ? length : depth}`}>
    <defs>
      <linearGradient id={`${id}-metal`} x2="0" y2="1">
        <stop offset="0" stop-color="#b78013"/><stop offset=".025" stop-color="#ffdf6d"/><stop offset=".15" stop-color="#ffd34a"/>
        <stop offset=".46" stop-color="#ffc928"/><stop offset={full ? '.995' : '.84'} stop-color="#f7bb1f"/><stop offset="1" stop-color="#c98d0d"/>
      </linearGradient>
      {!full && <clipPath id={id} clipPathUnits="userSpaceOnUse"><rect class="move" width={length} height={depth} style={{ transform: `translateX(${x - length}px)` }} /></clipPath>}
      {housed && <linearGradient id={`${id}-contact`}><stop offset="0" stop-color="#181a15" stop-opacity=".42"/><stop offset="1" stop-color="#181a15" stop-opacity="0"/></linearGradient>}
    </defs>
    <g transform={hanging ? `translate(${depth} 0) rotate(90)` : undefined}>
      {!full && <>
        <rect class="slot" width={length} height={depth}/>
        <path class="inlet" d={`M0 .5h${length}M0 ${depth - .5}h${length}`} />
        <path class="ghost" d={lines.long + lines.mid}/>
        {lines.marks.map(l => <text class="lab off" key={l.x} x={l.x} y={y}>{l.text}</text>)}
      </>}
      <g clip-path={full ? undefined : `url(#${id})`}>
        <rect width={length} height={depth} fill={`url(#${id}-metal)`}/>
        <path class="shine" d={`M0 1.5h${length}`}/>
        <path class="t-short" d={lines.short}/><path class="t-mid" d={lines.mid}/><path class="t-long" d={lines.long}/>
        {lines.marks.map(l => <g key={l.x}>
          {l.stamp && <rect class="stamp" x={l.x - 2} y={full ? y - 30 : y - 11} width={l.text.length * (full ? 16 : 7) + 3} height={full ? 36 : 14}/>}
          <text class={`lab${l.stamp ? ' stamp-ink' : ''}`} x={l.x} y={y}>{l.text}</text>
        </g>)}
        {housed && <rect width="9" height={depth} fill={`url(#${id}-contact)`}/>}
      </g>
      {shut.map(([from, to], i) => to > from && <rect key={i} class="shut" x={Math.round(from / max * length)} width={Math.max(1, Math.round(to / max * length) - Math.round(from / max * length))} y={depth - 4} height="4"/>)}
      {goal !== undefined && goal < max && <>
        <path class="goal" d={`M${edge} 0v${depth}`} />
        <path class="index" d={`M${edge - 4} -3h8l-4 6Z`}/>
      </>}
      {hook && <g class="move" style={{ transform: `translateX(${x}px)` }}><Hook depth={depth} open={x > 0}/></g>}
    </g>
  </svg>;
}

function Hook({ depth, open }: { depth: number; open: boolean }) {
  const w = depth < 32 ? 6 : 8;
  return <g>
    <path d={`M${open ? -w - 1 : 0} 0h${w + 1}v${depth}h${-w - 1}Z`} fill="#272820" opacity=".6"/>
    <rect x={open ? -w : 0} y="-3" width={w} height={depth + 6} rx="1" fill="var(--steel)"/>
    <path d={`M${open ? -2 : w - 2} -2v${depth + 4}`} stroke="var(--steel-edge)" stroke-width="2"/>
    {depth >= 24 && <g fill="#d8d8cb" stroke="var(--steel-seam)" stroke-width=".7">
      <circle cx={open ? -w + 2.5 : 2.5} cy={Math.round(depth * .29)} r="1.8"/>
      <circle cx={open ? -w + 2.5 : 2.5} cy={Math.round(depth * .71)} r="1.8"/>
    </g>}
  </g>;
}

/** Minutes as a length of tape. */
export function Tape({ height = 24, label, housed = false, ...drawing }: TapeProps) {
  const [ref, { w, h }] = useSize();
  const track = <div class="tape" ref={ref} style={housed ? undefined : { height: `${height}px` }} role="img" aria-label={label ?? span(drawing.value)}>
    {w > 0 && h > 0 && <Blade {...drawing} length={w} depth={h} housed={Boolean(housed)} />}
  </div>;
  return housed ? <div class={`assembly${drawing.value > 0 ? ' extended' : ''}`}><Case of={housed === 'compact' ? 'compact' : 'side'} priority={housed === true}/>{track}</div> : track;
}

/** A 24-hour channel shows closed intervals without implying usage. */
export function Schedule({ shut }: { shut: [number, number][] }) {
  const [ref, { w }] = useSize();
  return <div class="tape schedule" ref={ref} aria-hidden="true">
    {w > 0 && <Blade value={0} max={1440} length={w} depth={22} labels hook={false} shut={shut}/>}
  </div>;
}

export function Hang({ value, max, goal, label }: { value: number; max: number; goal: number; label: string }) {
  const [ref, { w, h }] = useSize();
  return <div class="tape hang" ref={ref} role="img" aria-label={label}>
    {w > 0 && h > 0 && <Blade value={value} max={max} goal={goal} length={h} depth={w} hanging />}
  </div>;
}

export function SessionBlade({ max, length, depth, children }: { max: number; length: number; depth: number; children: ComponentChildren }) {
  return <div aria-hidden="true">
    <div class="blade-mask"><div class="blade-plane">
      <Blade value={max} max={max} length={length} depth={depth} full labels hook={false} />
      {children}
    </div></div>
    <div class="edge">
      <svg width="12" height={depth}><Hook depth={depth} open/></svg>
    </div>
  </div>;
}

export function Measure({ value, className }: { value: number; className?: string }) {
  const [a, aUnit, b, bUnit] = span(value).split(' ');
  return <span class={`num measure ${className ?? ''}`}>
    <span>{a} <small>{aUnit}</small></span>{b && <> <span>{b} <small>{bUnit}</small></span></>}
  </span>;
}

type PullProps = { value: number; max: number; min?: number; label: string; onInput: (value: number) => void };

export function Pull({ value, max, min = 1, label, onInput }: PullProps) {
  const [ref, { w, h }] = useSize();
  const [position, setPosition] = useState<number | null>(null);
  const set = (next: number) => {
    const step = next > 60 ? 5 : 1;
    const snapped = Math.min(max, Math.max(min, Math.round(next / step) * step));
    if (snapped !== value) onInput(snapped);
  };
  const drag = (e: PointerEvent) => {
    const box = e.currentTarget instanceof HTMLElement && e.currentTarget.getBoundingClientRect();
    if (!box) return;
    const next = Math.min(max, Math.max(min, (e.clientX - box.left) / box.width * max));
    setPosition(next);
    set(next);
  };
  const step = value >= 60 ? 5 : 1;
  const keys: Record<string, number> = {
    ArrowRight: value + step, ArrowUp: value + step, ArrowLeft: value - (value > 60 ? 5 : 1), ArrowDown: value - (value > 60 ? 5 : 1),
    PageUp: value + 15, PageDown: value - 15, Home: min, End: max,
  };
  return <div class="pull">
    <output aria-hidden="true"><Measure value={value} className="huge"/></output>
    <div class="assembly extended"><Case />
      <div class={`tape${position === null ? '' : ' dragging'}`} ref={ref} tabIndex={0} role="slider"
        aria-label={label} aria-valuemin={min} aria-valuemax={max} aria-valuenow={value} aria-valuetext={span(value)}
        onPointerDown={e => { e.currentTarget.setPointerCapture(e.pointerId); drag(e); }}
        onPointerMove={e => e.currentTarget.hasPointerCapture(e.pointerId) && drag(e)}
        onLostPointerCapture={() => setPosition(null)}
        onKeyDown={e => {
          const next = keys[e.key];
          if (next === undefined) return;
          e.preventDefault();
          set(next);
        }}>
        {w > 0 && h > 0 && <Blade value={position ?? value} max={max} length={w} depth={h} labels housed />}
      </div>
    </div>
  </div>;
}
