/** The horizon of DESIGN.md. The light on it is the time you still have. Mirrored by android Sky.kt. */

type Rgb = readonly [number, number, number];
export type Tone = 'warm' | 'cool' | 'ember';
/** Where the light is along the horizon and how strong it is, both 0 to 1. Without power it is night. */
export type Light = { at: number; power: number; tone?: Tone };
export type Shape = {
  /** The top of the land, from the top of the canvas. */
  horizon: number;
  /** The widest the path of the light gets. */
  reach: number;
  sun: number;
};

type Look = {
  sky: [string, string]; land: Rgb; rim: string; air: Rgb; airAlpha: number; add: GlobalCompositeOperation; stars: boolean;
  /** From the sun outwards. */
  light: Record<Tone, [Rgb, Rgb, Rgb, Rgb]>;
  /** The lit part of the horizon and the sun. In the dark they take the colour of the light. */
  mark: Record<Tone, Rgb> | null;
};

const DARK: Look = {
  sky: ['#05070c', '#0b1420'], land: [6, 9, 14], rim: 'rgba(190,212,236,.22)', air: [70, 112, 158], airAlpha: .34, add: 'lighter', stars: true, mark: null,
  light: {
    warm: [[255, 242, 224], [255, 184, 124], [176, 112, 104], [52, 84, 126]],
    cool: [[244, 250, 255], [164, 206, 242], [74, 124, 172], [30, 66, 106]],
    ember: [[255, 214, 196], [232, 112, 84], [120, 52, 52], [44, 38, 58]],
  },
};
const LIGHT: Look = {
  sky: ['#b9cde0', '#e3e9ed'], land: [246, 245, 241], rim: 'rgba(40,66,96,.3)', air: [255, 255, 255], airAlpha: .55, add: 'source-over', stars: false,
  mark: { warm: [196, 106, 34], cool: [44, 104, 160], ember: [178, 62, 40] },
  light: {
    warm: [[255, 252, 244], [255, 214, 164], [250, 200, 170], [214, 214, 224]],
    cool: [[255, 255, 255], [206, 230, 250], [160, 200, 232], [170, 200, 224]],
    ember: [[255, 240, 230], [244, 164, 136], [230, 170, 160], [206, 202, 214]],
  },
};

export const NIGHT: Light = { at: 0, power: 0 };
export const dayLight = (left: number, goal: number): Light =>
  left < 0 ? { at: 1, power: .2, tone: 'ember' } : left ? { at: left / goal, power: .22 + .58 * (left / goal) } : NIGHT;
export const passLight = (minutes: number, most = 60): Light =>
  minutes > 0 ? { at: minutes / most, power: .2 + .8 * (minutes / 60) } : NIGHT;
export const focusLight = (part: number): Light => ({ at: part, power: .2 + .7 * part, tone: 'cool' });
/** The stricter the Gatekeeper, the darker, at levels 1 to 5. */
export const levelLight = (level: number): Light => ({ at: .5, power: [.95, .7, .46, .24, .06][level - 1]! });
export const PAUSED: Light = { at: 1, power: .2, tone: 'ember' };

const calm = matchMedia('(prefers-reduced-motion: reduce)');
const dark = matchMedia('(prefers-color-scheme: dark)');
const rgba = ([r, g, b]: Rgb, a: number) => `rgba(${r},${g},${b},${a})`;
const mix = (a: Rgb, b: Rgb, t: number): Rgb => [0, 1, 2].map(i => Math.round(a[i]! + (b[i]! - a[i]!) * t)) as unknown as Rgb;
/** The same stars every time. */
const chance = (n: number) => { const v = Math.sin(n * 127.1) * 43758.5453; return v - Math.floor(v); };

const isWide = (width: number) => width > 520;
/** Where the path of the light starts and, from the right, where it ends. */
export const padOf = (width: number, reach: number): number => Math.max(isWide(width) ? 90 : 30, (width - reach) / 2);

let grain: OffscreenCanvas | null = null;
function grainTile(): OffscreenCanvas {
  if (grain) return grain;
  grain = new OffscreenCanvas(128, 128);
  const g = grain.getContext('2d')!, tile = g.createImageData(128, 128);
  for (let i = 0; i < tile.data.length; i += 4) {
    const v = Math.random() * 255;
    tile.data.set([v, v, v, 255], i);
  }
  g.putImageData(tile, 0, 0);
  return grain;
}

export function sky(canvas: HTMLCanvasElement, shape: Shape) {
  const ctx = canvas.getContext('2d')!, air = document.createElement('canvas'), lit = air.getContext('2d')!;
  const cur = { at: 0, power: 0, show: 0 };
  let goal = { ...cur }, tone: Tone = 'warm', frame = 0, last = 0;

  function paint() {
    const w = canvas.offsetWidth, h = canvas.offsetHeight, d = Math.min(3, devicePixelRatio);
    if (!w || !h) return;
    if (canvas.width !== Math.round(w * d) || canvas.height !== Math.round(h * d)) {
      for (const c of [canvas, air]) [c.width, c.height] = [Math.round(w * d), Math.round(h * d)];
    }
    const { horizon, reach, sun } = shape, look = dark.matches ? DARK : LIGHT, [core, near, mid, far] = look.light[tone];
    const { power, show } = cur, pad = padOf(w, reach), r = isWide(w) ? Math.max(4200, w * 2.6) : 620, cx = w / 2, cy = horizon + r;
    const y = (x: number) => cy - Math.sqrt(r ** 2 - (x - cx) ** 2);
    const x = pad + cur.at * (w - 2 * pad), sy = y(x);
    const land = () => { ctx.beginPath(); ctx.arc(cx, cy, r, 0, 7); };
    const fade = (c: CanvasRenderingContext2D, gradient: CanvasGradient, stops: [number, string][], box: [number, number, number, number] = [0, 0, w, h]) => {
      for (const [at, colour] of stops) gradient.addColorStop(at, colour);
      c.fillStyle = gradient;
      c.fillRect(...box);
    };
    for (const c of [ctx, lit]) {
      c.setTransform(d, 0, 0, d, 0, 0);
      c.globalCompositeOperation = 'source-over';
      c.globalAlpha = 1;
    }
    fade(ctx, ctx.createLinearGradient(0, 0, 0, horizon + 30), [[0, look.sky[0]], [1, look.sky[1]]]);

    if (look.stars) for (let i = 0, count = Math.round(34 * Math.max(1, w / 420)); i < count; i++) {
      const px = chance(i + 1) * w, py = chance(i + 91) * (horizon - 24);
      // The light of the sun hides the stars near it.
      const away = show ? Math.min(1, Math.hypot(px - x, (py - sy) * 1.2) / (120 + 300 * power)) : 1;
      ctx.fillStyle = `rgba(214,228,246,${(.12 + chance(i + 51) * .5) * (1 - show * power * .7) * away})`;
      ctx.beginPath();
      ctx.arc(px, py, .4 + chance(i + 31) * .6, 0, 7);
      ctx.fill();
    }

    // The thin air that is always there.
    fade(ctx, ctx.createRadialGradient(cx, cy, r - 1, cx, cy, r + 110),
      ([[0, 1], [.08, .56], [.25, .26], [.55, .08], [1, 0]] as const).map(([at, k]) => [at, rgba(look.air, look.airAlpha * k)]));

    if (show) {
      const tall = 80 + 230 * power, wide = 110 + Math.max(300, Math.min(w, 1600) * .42) * power, bloom = 26 + 54 * power;
      lit.clearRect(0, 0, w, h);
      fade(lit, lit.createRadialGradient(cx, cy, r - 1, cx, cy, r + tall), [
        [0, rgba(core, 1)], [.025, rgba(mix(core, near, .6), .9)], [.09, rgba(near, .66)], [.22, rgba(mix(near, mid, .7), .42)],
        [.42, rgba(mix(mid, far, .6), .27)], [.7, rgba(far, .1)], [1, rgba(far, 0)],
      ]);
      lit.globalCompositeOperation = 'destination-in';
      fade(lit, lit.createRadialGradient(x, sy, 0, x, sy, wide), ([[0, 1], [.2, .82], [.45, .42], [.7, .14], [1, 0]] as const).map(([at, k]) => [at, `rgba(0,0,0,${k})`]));
      ctx.globalCompositeOperation = look.add;
      ctx.globalAlpha = show * (.62 + .38 * power);
      ctx.drawImage(air, 0, 0, w, h);
      fade(ctx, ctx.createRadialGradient(x, sy, 0, x, sy, bloom), [[0, rgba(core, .95)], [.14, rgba(core, .5)], [.4, rgba(near, .17)], [1, rgba(near, 0)]],
        [x - bloom, sy - bloom, bloom * 2, bloom * 2]);
      ctx.globalCompositeOperation = 'source-over';
      ctx.globalAlpha = 1;
    }

    land();
    ctx.fillStyle = rgba(look.land, 1);
    ctx.fill();
    if (show) {
      const fall = 60 + 110 * power;
      ctx.save();
      ctx.clip();
      ctx.translate(x, sy);
      ctx.scale(2.2, .62);
      fade(ctx, ctx.createRadialGradient(0, 0, 0, 0, 0, fall), [[0, rgba(near, .34 * show)], [.3, rgba(near, .13 * show)], [1, rgba(near, 0)]], [-fall, -fall, fall * 2, fall * 2]);
      ctx.restore();
    }

    land();
    ctx.lineWidth = 1;
    ctx.strokeStyle = look.rim;
    ctx.stroke();
    if (show && cur.at > 0) {
      const mark = look.mark?.[tone] ?? core, path = ctx.createLinearGradient(pad, 0, Math.max(pad + 1, x), 0);
      path.addColorStop(0, rgba(mark, .35 * show));
      path.addColorStop(1, rgba(mark, show));
      ctx.beginPath();
      ctx.arc(cx, cy, r, Math.atan2(y(pad) - cy, pad - cx), Math.atan2(sy - cy, x - cx));
      [ctx.lineWidth, ctx.lineCap, ctx.strokeStyle] = [2, 'round', path];
      [ctx.shadowColor, ctx.shadowBlur] = [rgba(near, .9 * show), 10 * d];
      ctx.stroke();
      ctx.beginPath();
      ctx.arc(x, sy, sun * (.6 + .4 * show), 0, 7);
      ctx.fillStyle = look.mark ? rgba(mark, show) : rgba([255, 253, 248], show);
      ctx.shadowBlur = 18 * d;
      ctx.fill();
      ctx.shadowBlur = 0;
    }

    ctx.setTransform(1, 0, 0, 1, 0, 0);
    ctx.globalCompositeOperation = 'overlay';
    ctx.globalAlpha = .055;
    ctx.fillStyle = ctx.createPattern(grainTile(), 'repeat')!;
    ctx.fillRect(0, 0, canvas.width, canvas.height);
  }

  /** Only runs while something changes. */
  function step(t: number) {
    const part = 1 - Math.exp(-Math.min(50, t - (last || t - 16)) / 130);
    last = t;
    let moving = false;
    for (const key of ['at', 'power', 'show'] as const) {
      const gap = goal[key] - cur[key];
      if (Math.abs(gap) > .0015) {
        cur[key] += gap * part;
        moving = true;
      } else cur[key] = goal[key];
    }
    paint();
    frame = moving ? requestAnimationFrame(step) : 0;
    if (!moving) last = 0;
  }

  const size = new ResizeObserver(paint);
  size.observe(canvas);
  dark.addEventListener('change', paint);
  return {
    shape(next: Shape) {
      shape = next;
      paint();
    },
    set(light: Light) {
      const show = light.power > 0 ? 1 : 0;
      // The light goes out where it is, and comes up from the start of its path.
      if (show && !goal.show) cur.at = 0;
      goal = { at: show ? light.at : cur.at, power: light.power, show };
      if (show) tone = light.tone ?? 'warm';
      if (calm.matches) {
        Object.assign(cur, goal);
        paint();
      } else if (!frame) frame = requestAnimationFrame(step);
    },
    stop() {
      size.disconnect();
      dark.removeEventListener('change', paint);
      cancelAnimationFrame(frame);
    },
  };
}
