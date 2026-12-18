import type { EvaluatedTransform, Keyframe, KeyframeEasing, SpeedPoint } from '../types';

export function clamp(v: number, min: number, max: number): number {
  return Math.max(min, Math.min(max, v));
}

export function lerp(a: number, b: number, t: number): number {
  return a + (b - a) * t;
}

function sampleBezier(a: number, b: number, t: number): number {
  const u = 1 - t;
  return 3 * u * u * t * a + 3 * u * t * t * b + t * t * t;
}

function sampleBezierDeriv(a: number, b: number, t: number): number {
  return 3 * (1 - t) * (1 - t) * a + 6 * (1 - t) * t * (b - a) + 3 * t * t * (1 - b);
}

export function solveCubicBezier(
  x: number,
  cx1: number,
  cy1: number,
  cx2: number,
  cy2: number,
): number {
  const target = clamp(x, 0, 1);
  if (target === 0 || target === 1) return target;
  let t = target;
  for (let i = 0; i < 6; i++) {
    const err = sampleBezier(cx1, cx2, t) - target;
    if (Math.abs(err) < 1e-5) break;
    const d = sampleBezierDeriv(cx1, cx2, t);
    if (Math.abs(d) < 1e-6) break;
    t = clamp(t - err / d, 0, 1);
  }
  // Bisection fallback for precision
  let lo = 0;
  let hi = 1;
  if (Math.abs(sampleBezier(cx1, cx2, t) - target) > 1e-4) {
    for (let i = 0; i < 16; i++) {
      const mid = (lo + hi) * 0.5;
      if (sampleBezier(cx1, cx2, mid) < target) lo = mid;
      else hi = mid;
    }
    t = (lo + hi) * 0.5;
  }
  return sampleBezier(cy1, cy2, t);
}

export function applyEasing(
  t: number,
  easing: KeyframeEasing,
  cx1 = 0.25,
  cy1 = 0.1,
  cx2 = 0.25,
  cy2 = 1.0,
): number {
  const u = clamp(t, 0, 1);
  switch (easing) {
    case 'LINEAR':
      return u;
    case 'EASE_IN':
      return u * u * u;
    case 'EASE_OUT':
      return 1 - Math.pow(1 - u, 3);
    case 'EASE_IN_OUT':
      return u < 0.5 ? 4 * u * u * u : 1 - Math.pow(-2 * u + 2, 3) / 2;
    case 'OVERSHOOT': {
      const c1 = 1.70158;
      const c3 = c1 + 1;
      return 1 + c3 * Math.pow(u - 1, 3) + c1 * Math.pow(u - 1, 2);
    }
    case 'BEZIER':
      return solveCubicBezier(u, cx1, cy1, cx2, cy2);
  }
}

export function evaluateKeyframes(
  keyframes: Keyframe[],
  timeMs: number,
  base: EvaluatedTransform = { x: 0, y: 0, scale: 1, rotation: 0, opacity: 1 },
): EvaluatedTransform {
  if (!keyframes || keyframes.length === 0) return base;
  const sorted = [...keyframes].sort((a, b) => a.timeMs - b.timeMs);
  if (timeMs <= sorted[0].timeMs) {
    const k = sorted[0];
    return { x: k.x, y: k.y, scale: k.scale, rotation: k.rotation, opacity: k.opacity };
  }
  const last = sorted[sorted.length - 1];
  if (timeMs >= last.timeMs) {
    return {
      x: last.x,
      y: last.y,
      scale: last.scale,
      rotation: last.rotation,
      opacity: last.opacity,
    };
  }
  for (let i = 0; i < sorted.length - 1; i++) {
    const a = sorted[i];
    const b = sorted[i + 1];
    if (timeMs >= a.timeMs && timeMs <= b.timeMs) {
      const span = Math.max(1, b.timeMs - a.timeMs);
      const rawT = (timeMs - a.timeMs) / span;
      const e = applyEasing(rawT, a.easing, a.cx1, a.cy1, a.cx2, a.cy2);
      return {
        x: lerp(a.x, b.x, e),
        y: lerp(a.y, b.y, e),
        scale: Math.max(0.05, lerp(a.scale, b.scale, e)),
        rotation: lerp(a.rotation, b.rotation, e),
        opacity: clamp(lerp(a.opacity, b.opacity, e), 0, 1),
      };
    }
  }
  return base;
}

export function copyKeyframe(kf: Keyframe, newTimeMs: number, idFactory: () => string): Keyframe {
  return { ...kf, id: idFactory(), timeMs: Math.max(0, Math.round(newTimeMs)) };
}

export function shiftKeyframes(keyframes: Keyframe[], deltaMs: number): Keyframe[] {
  return keyframes.map((k) => ({ ...k, timeMs: Math.max(0, Math.round(k.timeMs + deltaMs)) }));
}

export function scaleKeyframes(keyframes: Keyframe[], factor: number): Keyframe[] {
  const safe = Math.max(0.1, factor);
  return keyframes.map((k) => ({ ...k, timeMs: Math.max(0, Math.round(k.timeMs * safe)) }));
}

export function sampleSpeedAt(curve: SpeedPoint[], baseSpeed: number, normT: number): number {
  const fallback = clamp(baseSpeed, 0.1, 100);
  if (!curve || curve.length === 0) return fallback;
  const sorted = [...curve].sort((a, b) => a.t - b.t);
  const t = clamp(normT, 0, 1);
  if (t <= sorted[0].t) return clamp(sorted[0].speed, 0.1, 100);
  if (t >= sorted[sorted.length - 1].t) return clamp(sorted[sorted.length - 1].speed, 0.1, 100);
  for (let i = 0; i < sorted.length - 1; i++) {
    const a = sorted[i];
    const b = sorted[i + 1];
    if (t >= a.t && t <= b.t) {
      const local = (t - a.t) / Math.max(1e-5, b.t - a.t);
      return clamp(lerp(a.speed, b.speed, local), 0.1, 100);
    }
  }
  return fallback;
}
