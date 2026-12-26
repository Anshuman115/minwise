import { signal, useSignalEffect, type Signal } from '@preact/signals';
import { h, type ComponentChildren } from 'preact';
import {
  ArrowUp, Check, ChevronLeft, Crosshair, Globe, ListChecks, Lock, MessageSquare, Plus, Ruler, Settings, Timer, Trash2, X, type IconNode,
} from 'lucide';
import { clock, dayKey, verdict, type Window } from '../engine';
import { allSites, siteById, type Site } from '../sites';
import { load, type Data } from '../store';

const icons = {
  up: ArrowUp, check: Check, back: ChevronLeft, pick: Crosshair, sites: Globe, rules: ListChecks, lock: Lock, keeper: MessageSquare,
  add: Plus, today: Ruler, settings: Settings, focus: Timer, bin: Trash2, close: X,
} satisfies Record<string, IconNode>;

export function Icon({ name, size = 20 }: { name: keyof typeof icons; size?: number }) {
  return (
    <svg width={size} height={size} viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
      {icons[name].map(([tag, attrs]) => h(tag, attrs))}
    </svg>
  );
}

/** Everything stored, kept in step with every other Minwise page. */
export const data = signal<Data>(null!);
/** Ticks once a second while a page that shows time is visible. */
export const now = signal(Date.now());

export async function connect(): Promise<void> {
  data.value = await load('rules', 'sites', 'live', 'today', 'days', 'log', 'keeper', 'presets', 'prefs');
  chrome.storage.onChanged.addListener((changes, area) => {
    if (area !== 'local') return;
    const next = Object.fromEntries(Object.entries(changes).filter(([, c]) => c.newValue !== undefined).map(([k, c]) => [k, c.newValue]));
    data.value = { ...data.value, ...next };
  });
  setInterval(() => {
    if (document.visibilityState === 'visible') now.value = Date.now();
  }, 1000);
}

export const site = (id: string): Site | undefined => siteById(data.value.sites, id);
export const sitesOn = (): Site[] => allSites(data.value.sites).filter(s => data.value.sites.on.includes(s.id));
export const usage = (): Record<string, number> => (data.value.today.key === dayKey(new Date(now.value)) ? data.value.today.usage : {});
export const statusOf = (id: string) => verdict(id, data.value.rules, usage(), data.value.live, clock(new Date(now.value)));

export function Fav({ of }: { of: Site }) {
  return <img class="fav" alt="" src={`${chrome.runtime.getURL('_favicon/')}?pageUrl=${encodeURIComponent(`https://${of.hosts[0]}`)}&size=32`} />;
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
    <div class="pick">
      {from.map(s => (
        <label key={s.id}>
          <input type="checkbox" checked={value.includes(s.id)} onChange={e => set(e.currentTarget.checked ? [...value, s.id] : value.filter(v => v !== s.id))} />
          <span class="tick"><Icon name="check" size={18} /></span><Fav of={s} /><span class="site-title">{s.title}</span>
        </label>
      ))}
    </div>
  );
}

/** Windows as ranges on one day, with the part that ran over from the day before. */
export function shutRanges(windows: Window[], day: number): [number, number][] {
  return windows.flatMap(w => {
    const ranges: [number, number][] = [];
    const over = w.end <= w.start;
    if (w.days.includes(day)) ranges.push([w.start, over ? 1440 : w.end]);
    if (over && w.end > 0 && w.days.includes((day + 6) % 7)) ranges.push([0, w.end]);
    return ranges;
  });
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
          {shown.undo ? <button class="btn" onClick={() => { shown.undo!(); toast.value = null; }}>Undo</button> : <span />}
        </div>
      )}
    </div>
  );
}

export function Head({ title, children }: { title: string; children?: ComponentChildren }) {
  return <div class="head"><h1>{title}</h1>{children}</div>;
}

export function Mark({ size = 28 }: { size?: number }) {
  return <img src="icon.svg" width={size} height={size} alt="" />;
}
