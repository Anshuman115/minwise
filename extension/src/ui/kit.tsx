import { signal, useSignalEffect, type Signal } from '@preact/signals';
import { h, render, type ComponentChild, type ComponentChildren } from 'preact';
import {
  ArrowUp, Check, ChevronLeft, Crosshair, Globe, ListChecks, Lock, MessageSquare, Plus, Ruler, Settings, Timer, Trash2, X, type IconNode,
} from 'lucide';
import { endEmergency } from '../actions';
import { clockAt, opensAt, verdict } from '../engine';
import { siteById, sitesOn as onIn, type Site } from '../sites';
import { defaults, follow, usageNow, type Data, type Usage } from '../store';
import { countdown, moment } from '../words';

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
/** "at 18:30", or null when a closed site does not open by itself. */
export function opening(id: string): string | null {
  const at = opensAt(id, data.value.rules, usage(), data.value.live, clockAt(now.value));
  return at === null ? null : moment(at, now.value);
}

export const minutesOf = (use: Usage): number => Object.values(use).reduce((a, b) => a + b, 0) / 60;
export function todayUse() {
  const total = minutesOf(usage());
  return { total, scale: Math.max(data.value.prefs.goalMin, total) * 1.1 };
}

export function EmergencyNotice() {
  const left = data.value.live.emergencyUntil - now.value;
  if (left <= 0) return null;
  return <div class="notice row"><span class="grow">Everything is open for {countdown(left)}.</span><button class="btn" onClick={() => void endEmergency()}>End it now</button></div>;
}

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
