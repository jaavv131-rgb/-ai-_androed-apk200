// Web Worker for coarse-to-fine SAD block matching motion tracking and audio beat detection.

interface TrackRequest {
  type: 'track';
  width: number;
  height: number;
  frames: { timeMs: number; gray: ArrayBuffer }[];
  box: { x: number; y: number; w: number; h: number }; // normalized center & size
}

interface BeatRequest {
  type: 'beats';
  sampleRate: number;
  pcm: ArrayBuffer;
  sensitivity: number; // 1.1..2.0
}

type WorkerRequest = TrackRequest | BeatRequest;

function runSadTracking(req: TrackRequest) {
  const { width, height, frames, box } = req;
  if (frames.length === 0) return [];
  const halfW = Math.max(4, Math.round((box.w * width) / 2));
  const halfH = Math.max(4, Math.round((box.h * height) / 2));
  const tplW = halfW * 2 + 1;
  const tplH = halfH * 2 + 1;

  let cx = Math.round(Math.max(halfW, Math.min(width - halfW - 1, box.x * width)));
  let cy = Math.round(Math.max(halfH, Math.min(height - halfH - 1, box.y * height)));

  const first = new Uint8Array(frames[0].gray);
  const template = new Uint8Array(tplW * tplH);
  for (let dy = -halfH; dy <= halfH; dy++) {
    for (let dx = -halfW; dx <= halfW; dx++) {
      template[(dy + halfH) * tplW + (dx + halfW)] = first[(cy + dy) * width + (cx + dx)];
    }
  }

  const samples = [
    { timeMs: frames[0].timeMs, x: cx / width, y: cy / height, w: box.w, h: box.h, confidence: 1 },
  ];

  const searchRadius = Math.max(10, Math.round(Math.min(width, height) * 0.12));

  for (let f = 1; f < frames.length; f++) {
    const img = new Uint8Array(frames[f].gray);
    let bestX = cx;
    let bestY = cy;
    let bestSad = Number.POSITIVE_INFINITY;

    // Coarse step = 2
    for (let sy = -searchRadius; sy <= searchRadius; sy += 2) {
      const ny = cy + sy;
      if (ny - halfH < 0 || ny + halfH >= height) continue;
      for (let sx = -searchRadius; sx <= searchRadius; sx += 2) {
        const nx = cx + sx;
        if (nx - halfW < 0 || nx + halfW >= width) continue;
        let sad = 0;
        for (let dy = -halfH; dy <= halfH; dy += 2) {
          const rowImg = (ny + dy) * width + nx;
          const rowTpl = (dy + halfH) * tplW + halfW;
          for (let dx = -halfW; dx <= halfW; dx += 2) {
            sad += Math.abs(img[rowImg + dx] - template[rowTpl + dx]);
          }
          if (sad >= bestSad) break;
        }
        if (sad < bestSad) {
          bestSad = sad;
          bestX = nx;
          bestY = ny;
        }
      }
    }

    // Fine step = 1 around best coarse
    const fineCx = bestX;
    const fineCy = bestY;
    bestSad = Number.POSITIVE_INFINITY;
    for (let sy = -2; sy <= 2; sy++) {
      const ny = fineCy + sy;
      if (ny - halfH < 0 || ny + halfH >= height) continue;
      for (let sx = -2; sx <= 2; sx++) {
        const nx = fineCx + sx;
        if (nx - halfW < 0 || nx + halfW >= width) continue;
        let sad = 0;
        for (let dy = -halfH; dy <= halfH; dy++) {
          const rowImg = (ny + dy) * width + nx;
          const rowTpl = (dy + halfH) * tplW + halfW;
          for (let dx = -halfW; dx <= halfW; dx++) {
            sad += Math.abs(img[rowImg + dx] - template[rowTpl + dx]);
          }
          if (sad >= bestSad) break;
        }
        if (sad < bestSad) {
          bestSad = sad;
          bestX = nx;
          bestY = ny;
        }
      }
    }

    cx = bestX;
    cy = bestY;
    const normErr = bestSad / (tplW * tplH * 255);
    const confidence = Math.max(0, Math.min(1, 1 - normErr * 3));

    // Adaptive template blend when confidence is high
    if (confidence > 0.65) {
      for (let dy = -halfH; dy <= halfH; dy++) {
        for (let dx = -halfW; dx <= halfW; dx++) {
          const idx = (dy + halfH) * tplW + (dx + halfW);
          const cur = img[(cy + dy) * width + (cx + dx)];
          template[idx] = Math.round(template[idx] * 0.85 + cur * 0.15);
        }
      }
    }

    samples.push({
      timeMs: frames[f].timeMs,
      x: cx / width,
      y: cy / height,
      w: box.w,
      h: box.h,
      confidence,
    });
  }

  return samples;
}

function detectBeats(req: BeatRequest): number[] {
  const pcm = new Float32Array(req.pcm);
  const hop = 1024;
  const win = 2048;
  const energies: number[] = [];
  for (let i = 0; i + win <= pcm.length; i += hop) {
    let sum = 0;
    for (let j = 0; j < win; j++) {
      const s = pcm[i + j];
      sum += s * s;
    }
    energies.push(Math.sqrt(sum / win));
  }
  const beats: number[] = [];
  const historySize = Math.max(12, Math.round((req.sampleRate / hop) * 0.8));
  const minGapMs = 240;
  let lastBeat = -minGapMs;
  const thresh = Math.max(1.1, Math.min(2.4, req.sensitivity || 1.42));

  for (let i = 1; i < energies.length - 1; i++) {
    const start = Math.max(0, i - historySize);
    let avg = 0;
    for (let k = start; k < i; k++) avg += energies[k];
    avg = i > start ? avg / (i - start) : energies[i];
    const e = energies[i];
    if (e > 0.02 && e > avg * thresh && e >= energies[i - 1] && e >= energies[i + 1]) {
      const ms = Math.round(((i * hop) / req.sampleRate) * 1000);
      if (ms - lastBeat >= minGapMs) {
        beats.push(ms);
        lastBeat = ms;
      }
    }
  }
  return beats;
}

self.onmessage = (ev: MessageEvent<WorkerRequest>) => {
  const msg = ev.data;
  if (msg.type === 'track') {
    const samples = runSadTracking(msg);
    self.postMessage({ type: 'track_done', samples });
  } else if (msg.type === 'beats') {
    const beats = detectBeats(msg);
    self.postMessage({ type: 'beats_done', beats });
  }
};
