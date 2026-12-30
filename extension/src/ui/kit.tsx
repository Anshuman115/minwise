import { signal, useSignalEffect, type Signal } from '@preact/signals';
import { h, render, type ComponentChild, type ComponentChildren } from 'preact';
import {
  ArrowUp, Check, ChevronLeft, ChevronRight, CircleDot, Crosshair, Gauge, Globe, Lock, MessageSquare, Plus, Settings, Trash2, X, type IconNode,
} from 'lucide';
import { clockAt, opensAt, verdict } from '../engine';
import { siteById, sitesOn as onIn, type Site } from '../sites';
import { defaults, follow, usageNow, type Data, type Usage } from '../store';
import { pairs } from '../tokens';
import { moment, span } from '../words';

const icons = {
  up: ArrowUp, check: Check, back: ChevronLeft, next: ChevronRight, focus: CircleDot, pick: Crosshair, today: Gauge, sites: Globe, rules: Lock,
  keeper: MessageSquare, add: Plus, settings: Settings, bin: Trash2, close: X,
} satisfies Record<string, IconNode>;

export function Icon({ name, size = 20 }: { name: keyof typeof icons; size?: number }) {
  return (
    <svg width={size} height={size} viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.75" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
      {icons[name].map(([tag, attrs]) => h(tag, attrs))}
    </svg>
  );
}

const start = defaults();
export const data = signal<Data>(start);
export const now = signal(Date.now());

export async function mount(view: () => ComponentChild): Promise<void> {
  await follow(Object.keys(start) as (keyof Data)[], next => (data.value = next));
  setInterval(() => {
    if (document.visibilityState === 'visible') now.value = Date.now();
  }, 1000);
  render(view(), document.getElementById('root')!);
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

/** The colours of the thing at this position in a list. */
export function pair(position: number) {
  const [accent, glow] = pairs[position % pairs.length]!;
  return { '--accent': accent, '--glow': glow };
}
export const sitePair = (id: string) => pair(Math.max(0, sitesOn().findIndex(s => s.id === id)));

export const Spinner = () => <span class="spinner" aria-hidden="true" />;

export function Fav({ of, size = 26 }: { of: Site; size?: number }) {
  return (
    <span class="logo" style={{ width: `${size}px`, height: `${size}px` }}>
      <img alt="" src={`${chrome.runtime.getURL('_favicon/')}?pageUrl=${encodeURIComponent(`https://${of.hosts[0]}`)}&size=64`} />
    </span>
  );
}

export function Switch({ on, label, set }: { on: boolean; label: string; set: (on: boolean) => void }) {
  return <input class="switch" type="checkbox" role="switch" checked={on} aria-label={label} onChange={e => set(e.currentTarget.checked)} />;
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
          <Fav of={s} size={24} /><span class="site-title">{s.title}</span><span class="tick"><Icon name="check" size={16} /></span>
        </label>
      ))}
    </div>
  );
}

function Measure({ value }: { value: number }) {
  return <span class="measure">{span(value).split(' ').map((part, i) => (i % 2 ? <small key={i}> {part} </small> : <span key={i}>{part}</span>))}</span>;
}

/** Whole minutes up to an hour, then steps of five. */
const stopOf = (minutes: number) => (minutes <= 60 ? minutes : 60 + Math.round((minutes - 60) / 5));
const minutesAt = (stop: number) => (stop <= 60 ? stop : 60 + (stop - 60) * 5);

export function Range({ value, min, max, label, onInput }: { value: number; min: number; max: number; label: string; onInput: (value: number) => void }) {
  const [first, last, stop] = [min, max, value].map(stopOf) as [number, number, number];
  return (
    <div class="range">
      <output aria-hidden="true"><Measure value={value} /></output>
      <input type="range" min={first} max={last} value={stop} aria-label={label} aria-valuetext={span(value)}
        style={{ '--part': (stop - first) / (last - first) }} onInput={e => onInput(minutesAt(e.currentTarget.valueAsNumber))} />
    </div>
  );
}

type Toast = { text: string; undo?: () => void };
const toast: Signal<Toast | null> = signal(null);
export const say = (text: string, undo?: () => void): void => void (toast.value = { text, undo });

export function Toasts() {
  useSignalEffect(() => {
    if (!toast.value) return;
    const timer = setTimeout(() => (toast.value = null), toast.value.undo ? 8000 : 4000);
    return () => clearTimeout(timer);
  });
  const shown = toast.value;
  return (
    <div role="status">
      {shown && (
        <div class="toast"><span>{shown.text}</span>
          {shown.undo && <button class="btn" onClick={() => { shown.undo!(); toast.value = null; }}>Undo</button>}
        </div>
      )}
    </div>
  );
}

/** The title row of a page. */
export function Head({ title, children }: { title: string; children?: ComponentChildren }) {
  return <header class="top"><h1>{title}</h1>{children}</header>;
}

export function Mark({ size = 28 }: { size?: number }) {
  return <img src="icon.svg" width={size} height={size} alt="" />;
}
