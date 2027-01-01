import { signal } from '@preact/signals';
import { h, render, type ComponentChild, type ComponentChildren } from 'preact';
import { useEffect } from 'preact/hooks';
import {
  ArrowUp, Check, ChevronDown, ChevronLeft, ChevronRight, CircleDot, Crosshair, Gauge, Globe, Lock, MessageSquare, Plus, Settings, Trash2, X, type IconNode,
} from 'lucide';
import { logged, within, type Job } from '../action';
import { clockAt, opensAt, verdict } from '../engine';
import { siteById, sitesOn as onIn, type Site } from '../sites';
import { defaults, follow, usageNow, type Data, type Usage } from '../store';
import { icon, inPair, logo, pairs } from '../tokens';
import { moment, span } from '../words';
import { toast, useAction, useSaved, type HookOptions, type Toast } from './action';

const icons = {
  up: ArrowUp, check: Check, down: ChevronDown, back: ChevronLeft, next: ChevronRight, focus: CircleDot, pick: Crosshair, today: Gauge, sites: Globe, rules: Lock,
  keeper: MessageSquare, add: Plus, settings: Settings, bin: Trash2, close: X,
} satisfies Record<string, IconNode>;

export function Icon({ name, size = 'md' }: { name: keyof typeof icons; size?: keyof typeof icon }) {
  return (
    <svg width={icon[size]} height={icon[size]} viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.75" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
      {icons[name].map(([tag, attrs]) => h(tag, attrs))}
    </svg>
  );
}

const start = defaults();
export const data = signal<Data>(start);
export const now = signal(Date.now());

export async function mount(view: () => ComponentChild): Promise<void> {
  const root = document.getElementById('root')!;
  try {
    await within(follow(Object.keys(start) as (keyof Data)[], next => (data.value = next)));
  } catch (error) {
    logged('read the data')(error);
    render(<div class="notice bad row wrap" role="alert"><p class="grow">Minwise could not read its data.</p><button class="btn" onClick={() => location.reload()}>Try again</button></div>, root);
    return;
  }
  setInterval(() => {
    if (document.visibilityState === 'visible') now.value = Date.now();
  }, 1000);
  render(<>{view()}<Toasts /></>, root);
}

export const site = (id: string): Site | undefined => siteById(data.value.sites, id);
export const sitesOn = (): Site[] => onIn(data.value.sites);
export const usage = (): Usage => usageNow(data.value.today, now.value);
export const statusOf = (id: string) => verdict(id, data.value.rules, usage(), data.value.live, clockAt(now.value));
/** When a closed site opens by itself, as epoch milliseconds, or null. */
export const opensFor = (id: string) => opensAt(id, data.value.rules, usage(), data.value.live, clockAt(now.value));
/** "at 18:30", or null when a closed site does not open by itself. */
export function opening(id: string): string | null {
  const at = opensFor(id);
  return at === null ? null : moment(at, now.value);
}

export const minutesOf = (use: Usage): number => Object.values(use).reduce((a, b) => a + b, 0) / 60;

export const pair = (position: number) => inPair(pairs[position % pairs.length]!);
export const sitePair = (id: string) => pair(Math.max(0, sitesOn().findIndex(s => s.id === id)));

export const Spinner = () => <span class="spinner" aria-hidden="true" />;

export function Fav({ of, size = 'md' }: { of: Site; size?: keyof typeof logo }) {
  return (
    <span class={`logo ${size}`}>
      <img alt="" src={`${chrome.runtime.getURL('_favicon/')}?pageUrl=${encodeURIComponent(`https://${of.hosts[0]}`)}&size=64`} />
    </span>
  );
}

type ButtonProps = {
  class?: string;
  disabled?: boolean;
  'aria-label'?: string;
  children: ComponentChildren;
  /** Beside the spinner instead of the label. */
  busy?: ComponentChildren;
};

/** Shows how its action is going. Without `press` it submits the form it is in. It stays focusable while it waits. */
export function ActionButton({ of, press, busy, children, class: name = 'btn', ...rest }: ButtonProps & {
  of: { locked: boolean; phase: { is: string; slow?: boolean } };
  press?: () => void;
}) {
  return (
    <button {...rest} type={press ? 'button' : 'submit'} class={name} aria-busy={of.phase.is === 'pending'} aria-disabled={of.locked} onClick={press}>
      {of.phase.slow ? <><Spinner />{busy === undefined ? children : busy}</> : children}
    </button>
  );
}

/** A button with an action of its own. */
export function Act<T>({ work, done, once, failed, keep, ...button }: ButtonProps & Pick<HookOptions<[], T>, 'done' | 'once' | 'failed' | 'keep'> & { work: (job: Job) => T | Promise<T> }) {
  const action = useAction<[], T>(work, { done, once, failed, keep });
  return <ActionButton {...button} of={action} press={() => action.run()} />;
}

export function Switch({ on, label, set }: { on: boolean; label: string; set: (on: boolean) => void | Promise<void> }) {
  const [shown, turn] = useSaved(on, set);
  return <input class="switch" type="checkbox" role="switch" checked={shown} aria-label={label} onChange={e => turn(e.currentTarget.checked)} />;
}

export function Choice<T extends string>({ value, of, label, set }: { value: T; of: [T, string][]; label: string; set: (v: T) => void }) {
  return (
    <div class="choice" role="radiogroup" aria-label={label}>
      {of.map(([v, text]) => (
        <label key={v}><input type="radio" name={label} checked={v === value} onChange={() => set(v)} /><span>{text}</span></label>
      ))}
    </div>
  );
}

export function SitePick({ from, value, set }: { from: Site[]; value: string[]; set: (ids: string[]) => void }) {
  return (
    <div class="sitepick">
      {from.map(s => (
        <label key={s.id}>
          <input type="checkbox" checked={value.includes(s.id)} onChange={e => set(e.currentTarget.checked ? [...value, s.id] : value.filter(v => v !== s.id))} />
          <Fav of={s} size="sm" /><span class="site-title">{s.title}</span><span class="tick"><Icon name="check" size="sm" /></span>
        </label>
      ))}
    </div>
  );
}

function Measure({ text }: { text: string }) {
  return <span class="measure">{text.split(' ').map((part, i) => (i % 2 ? <small key={i}> {part} </small> : <span key={i}>{part}</span>))}</span>;
}

/** Whole minutes up to an hour, then steps of five. */
const stopOf = (minutes: number) => (minutes <= 60 ? minutes : 60 + Math.round((minutes - 60) / 5));
const minutesAt = (stop: number) => (stop <= 60 ? stop : 60 + (stop - 60) * 5);

type RangeProps = { value: number; min: number; max: number; step?: number; show?: (value: number) => string; label: string; onInput: (value: number) => void };

/** Minutes, unless [show] says otherwise. [step] is for values up to 60. */
export function Range({ value, min, max, step = 1, show = span, label, onInput }: RangeProps) {
  const [first, last, stop] = [min, max, value].map(stopOf) as [number, number, number];
  return (
    <div class="range">
      <output aria-hidden="true"><Measure text={show(value)} /></output>
      <input type="range" min={first} max={last} step={step} value={stop} aria-label={label} aria-valuetext={show(value)}
        style={{ '--part': (stop - first) / (last - first) }} onInput={e => onInput(minutesAt(e.currentTarget.valueAsNumber))} />
    </div>
  );
}

const close = () => {
  toast.value = null;
};

function Toasts() {
  const shown = toast.value;
  const undo = useAction<[Toast], unknown>((job, { undo }) => undo!(job), {
    failed: 'That could not be undone.', done: (_, undone) => toast.value === undone && close(),
  });
  useEffect(() => {
    if (!shown || shown.bad || undo.locked) return;
    const timer = setTimeout(close, shown.undo ? 8000 : 4000);
    return () => clearTimeout(timer);
  }, [shown, undo.locked]);
  return (
    <>
      <div role="status">
        {shown && !shown.bad && (
          <div class="toast"><span>{shown.text}</span>
            {shown.undo && <ActionButton of={undo} press={() => undo.run(shown)}>Undo</ActionButton>}
          </div>
        )}
      </div>
      <div role="alert">
        {shown?.bad && (
          <div class="toast"><span>{shown.text}</span>
            <span class="row">
              {shown.retry && <button class="btn" onClick={() => { close(); shown.retry!(); }}>Try again</button>}
              <button class="btn plain icon" aria-label="Close message" onClick={close}><Icon name="close" /></button>
            </span>
          </div>
        )}
      </div>
    </>
  );
}

export function Head({ title, children }: { title: string; children?: ComponentChildren }) {
  return <header class="top"><h1>{title}</h1>{children}</header>;
}

export function Mark({ size = logo.md }: { size?: number }) {
  return <img src="icon.svg" width={size} height={size} alt="" />;
}
