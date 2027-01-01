// The living-room wall, alive: as the lights are at this moment (asked from Light Studio), and the small moving pictures of
// the atmospheres, filmed from the real effects (www/effects.png: one row for each, 80 pictures of 12 profiles x 14 heights).
const COLS = 12, ROWS = 14, SHOTS = 80, FPS = 10, SIZE = COLS * ROWS * 3;
const ORDER = ['sync', 'warm', 'LAVA', 'AURORA', 'EMBERS', 'TIDE', 'FIREFLIES', 'CANDLE', 'LISTENER', 'STARS', 'SNOW'];
const films = {};
const calm = matchMedia('(prefers-reduced-motion: reduce)').matches;
let ask = null, state = () => ({}), now = new Float32Array(SIZE), goal = null, heads = [], asking = false, askedAt = 0, lastAt = 0, turn = false, room = {};
const small = Object.assign(document.createElement('canvas'), { width: COLS, height: ROWS }), sx = small.getContext('2d', { willReadFrequently: true }), dots = sx.createImageData(COLS, ROWS);

/** frame: asks the phone how the wall is lit; what: says what is on ({ live, dark, mood, fire }). */
export function init(frame, what) {
  ask = frame; state = what;
  const im = new Image();
  im.onload = () => {
    const c = Object.assign(document.createElement('canvas'), { width: im.width, height: im.height }), x = c.getContext('2d'); x.drawImage(im, 0, 0);
    ORDER.forEach((id, k) => {
      const d = x.getImageData(0, k * ROWS, COLS * SHOTS, ROWS).data, f = new Uint8Array(SHOTS * SIZE);
      for (let n = 0; n < SHOTS; n++) for (let r = 0; r < ROWS; r++) for (let q = 0; q < COLS; q++) for (let ch = 0; ch < 3; ch++) f[n * SIZE + (r * COLS + q) * 3 + ch] = d[(r * COLS * SHOTS + n * COLS + q) * 4 + ch];
      films[id] = f;
    });
    paint(performance.now());
  };
  im.src = 'effects.png';
  requestAnimationFrame(loop);
}
// The picture of an atmosphere at a moment, between two shots.
function film(id, t, out) {
  const f = films[id]; if (!f) return false;
  const at = (t / 1000 * FPS) % SHOTS, a = Math.floor(at), b = (a + 1) % SHOTS, k = at - a;
  for (let i = 0; i < SIZE; i++) out[i] = f[a * SIZE + i] * (1 - k) + f[b * SIZE + i] * k;
  return true;
}
function put(v, dim = 1) { for (let i = 0, o = 0; i < SIZE; i += 3, o += 4) { dots.data[o] = v[i] * dim; dots.data[o + 1] = v[i + 1] * dim; dots.data[o + 2] = v[i + 2] * dim; dots.data[o + 3] = 255; } sx.putImageData(dots, 0, 0); }
function size(c) { const k = Math.min(2, window.devicePixelRatio || 1), w = Math.round(c.clientWidth * k), h = Math.round(c.clientHeight * k); if (w && h && (c.width !== w || c.height !== h)) { c.width = w; c.height = h; } return [c.width, c.height]; }
const near = (c) => { const r = c.getBoundingClientRect(); return r.bottom > -40 && r.top < innerHeight + 40; };

// What never moves on the wall, drawn once for each size: the walnut strips, the chimney, the stone, the benches.
function still(w, h) {
  const key = `${w}x${h}`; if (room[key]) return room[key];
  const c = Object.assign(document.createElement('canvas'), { width: w, height: h }), g = c.getContext('2d'), L = w * .425, R = w * .575, top = h * .05, floor = h * .93, p = w / 88;
  g.fillStyle = '#0B0A0A'; g.fillRect(0, 0, w, h);
  for (let x = 0, i = 0; x < w; x += p, i++) if (x + p * .68 < L - 2 || x > R + 2) { const k = .5 * (.82 + .18 * ((i * 7919) % 13) / 13); g.fillStyle = `rgb(${117 * k}, ${79 * k}, ${51 * k})`; g.fillRect(x, top, p * .68, floor - top); }
  const gr = g.createLinearGradient(0, 0, 0, h * .6); gr.addColorStop(0, '#3E3D3C'); gr.addColorStop(1, '#5A5855'); g.fillStyle = gr; g.fillRect(L, 0, R - L, h * .6);
  g.fillStyle = '#0A0807'; g.fillRect(L, h * .6, R - L, h * .15);
  g.fillStyle = '#4B4C4B'; g.fillRect(L - w * .004, h * .75, R - L + w * .008, h * .1); g.fillStyle = '#57432A'; g.fillRect(L, h * .85, R - L, h * .08);
  g.fillStyle = '#14110F'; g.fillRect(0, floor, w, h - floor);
  g.fillStyle = '#5E482F'; g.fillRect(w * .13, h * .83, L - w * .135, h * .022); g.fillStyle = '#4A3926'; g.fillRect(w * .14, h * .852, w * .014, floor - h * .852); g.fillRect(L - w * .024, h * .852, w * .014, floor - h * .852);
  g.fillStyle = '#34353B'; g.fillRect(R + w * .005, h * .83, w * .26, floor - h * .83);
  g.fillStyle = '#55554F'; g.fillRect(w * .19, h * .818, w * .13, h * .04); g.fillRect(R + w * .06, h * .818, w * .12, h * .036);
  return (room = { [key]: c, ...Object.fromEntries(Object.entries(room).slice(0, 3)) })[key];
}
function flames(g, w, h, t, level) {
  const L = w * .425, W = w * .15, B = h * .75;
  g.globalCompositeOperation = 'lighter'; g.globalAlpha = 1;
  for (let k = 0; k < 9; k++) {
    const x = L + W * (.1 + .1 * k), q = Math.sin(t * (3.1 + k * .37) + k * 1.7), H = h * .15 * (.45 + .4 * q * q) * Math.min(1.15, level), gr = g.createLinearGradient(0, B, 0, B - H);
    gr.addColorStop(0, '#FFE08A'); gr.addColorStop(.5, '#FF7A1E'); gr.addColorStop(1, 'rgba(255, 61, 0, 0)'); g.fillStyle = gr;
    g.beginPath(); g.moveTo(x - W * .07, B); g.quadraticCurveTo(x - W * .03, B - H * .6, x + W * .02 * Math.sin(t * 4 + k), B - H); g.quadraticCurveTo(x + W * .04, B - H * .5, x + W * .07, B); g.fill();
  }
}
function wall(c, v, dim, t, fire) {
  const [w, h] = size(c), g = c.getContext('2d'); if (!w || !h) return;
  put(v, dim);
  const L = w * .425, R = w * .575, top = h * .14, H = h * .66, s = w * .0585, x0 = L - w * .045 - 5 * s, x1 = R + w * .045, floor = h * .93;
  g.globalCompositeOperation = 'source-over'; g.globalAlpha = 1; g.imageSmoothingEnabled = true; g.drawImage(still(w, h), 0, 0);
  // the wood takes the colour of the light next to it, the dark gaps between the strips stay dark
  const wood = (x, width, from, y, height, a) => { g.globalAlpha = a; g.drawImage(small, from, 0, 6, ROWS, x, y, width, height); };
  g.globalCompositeOperation = 'color-dodge'; wood(0, L, 0, 0, floor, .6); wood(R, w - R, 6, 0, floor, .6);
  g.globalCompositeOperation = 'lighter'; wood(0, L, 0, 0, floor, .14); wood(R, w - R, 6, 0, floor, .14); wood(0, L, 0, floor, h - floor, .3); wood(R, w - R, 6, floor, h - floor, .3);
  // the white chimney is lit from its two sides
  const side = (col, from, to) => { let r = 0, q = 0, b = 0; for (let k = 0; k < ROWS; k++) { const o = (k * COLS + col) * 3; r += v[o]; q += v[o + 1]; b += v[o + 2]; } const c = [r, q, b].map((x) => Math.round(x / ROWS * dim)), gr = g.createLinearGradient(from, 0, to, 0); gr.addColorStop(0, `rgba(${c}, .62)`); gr.addColorStop(1, `rgba(${c}, .1)`); g.globalAlpha = 1; g.fillStyle = gr; g.fillRect(L, 0, R - L, h * .6); g.fillRect(L, h * .75, R - L, h * .18); };
  side(5, L, R); side(6, R, L);
  for (let i = 0; i < COLS; i++) {
    const x = i < 6 ? x0 + i * s : x1 + (i - 6) * s;
    g.globalCompositeOperation = 'source-over'; g.globalAlpha = 1; g.fillStyle = '#26282D'; g.fillRect(x - w * .005, top - 2, w * .01, H + 4);
    g.globalCompositeOperation = 'lighter';
    for (const [k, a] of [[.78, .1], [.5, .16], [.3, .26], [.17, .4]]) { g.globalAlpha = a; g.drawImage(small, i, 0, 1, ROWS, x - s * k / 2, top - h * .01, s * k, H + h * .02); }
    g.globalAlpha = 1; g.drawImage(small, i, 0, 1, ROWS, x - w * .0045, top, w * .009, H);
  }
  // the edges of the picture fade away
  g.globalCompositeOperation = 'source-over'; g.globalAlpha = 1;
  const fade = (x1_, y1_, x2_, y2_, a) => { const gr = g.createLinearGradient(x1_, y1_, x2_, y2_); gr.addColorStop(0, `rgba(10, 17, 29, ${a})`); gr.addColorStop(1, 'rgba(10, 17, 29, 0)'); g.fillStyle = gr; g.fillRect(0, 0, w, h); };
  fade(0, 0, 0, h * .2, 1); fade(0, 0, w * .09, 0, .75); fade(w, 0, w * .91, 0, .75);
  if (fire > 0) { const gr = g.createRadialGradient(w / 2, h * .74, 0, w / 2, h * .74, w * .2); gr.addColorStop(0, `rgba(255, 140, 50, ${.42 * Math.min(1, fire) * (.88 + .12 * Math.sin(t / 130) * Math.sin(t / 310))})`); gr.addColorStop(1, 'rgba(255, 120, 40, 0)'); g.globalCompositeOperation = 'lighter'; g.fillStyle = gr; g.fillRect(0, 0, w, h); }
  if (fire > 0) flames(g, w, h, t / 1000, fire);
  g.globalCompositeOperation = 'source-over'; g.globalAlpha = 1;
}
// A small picture: only the profiles and their light.
function tile(c, v) {
  const [w, h] = size(c), g = c.getContext('2d'); if (!w || !h) return;
  put(v); const s = w / COLS;
  g.globalCompositeOperation = 'source-over'; g.globalAlpha = 1; g.fillStyle = '#0B0A0E'; g.fillRect(0, 0, w, h); g.imageSmoothingEnabled = true;
  g.globalCompositeOperation = 'lighter'; g.globalAlpha = .5; g.drawImage(small, 0, 0, COLS, ROWS, 0, -h * .04, w, h * 1.08);
  for (let i = 0; i < COLS; i++) { g.globalAlpha = .45; g.drawImage(small, i, 0, 1, ROWS, (i + .2) * s, 0, s * .6, h); g.globalAlpha = 1; g.drawImage(small, i, 0, 1, ROWS, (i + .4) * s, 0, s * .2, h); }
  g.globalAlpha = 1; g.globalCompositeOperation = 'source-over';
}

const dark = new Float32Array(SIZE), tmp = new Float32Array(SIZE);
/** Draws every wall and every small picture that is on the screen now. */
export function paint(t = performance.now(), tiles = true) {
  const s = state(), walls = document.querySelectorAll('canvas[data-wall]');
  for (const c of walls) if (near(c)) {
    if (s.live && !s.dark) wall(c, goal ? now : film(s.mood, t, tmp) ? tmp : dark, 1, t, s.fire);
    else wall(c, dark, 1, t, s.fire);
  }
  if (tiles) for (const c of document.querySelectorAll('canvas[data-fx]')) if (near(c)) { const k = ORDER.indexOf(c.dataset.fx); tile(c, film(c.dataset.fx, calm ? 2000 : t + k * 700, tmp) ? tmp : dark); }
}
async function fresh(t) {
  asking = true; askedAt = t;
  try {
    const f = await ask();
    if (!f || !f.wall) { goal = null; heads = []; }
    else {
      const s = atob(f.wall); goal = goal || new Float32Array(SIZE); for (let i = 0; i < SIZE; i++) goal[i] = s.charCodeAt(i);
      heads = f.heads || [];
      for (const [i, el] of document.querySelectorAll('.hd').entries()) { const h = heads[i % 2]; if (h) { el.style.setProperty('--c', h.c); el.style.setProperty('--l', h.l / 100); } }
      for (const el of document.querySelectorAll('[data-quick]')) el.classList.toggle('on', el.dataset.quick === f.quick);
    }
  } catch { goal = null; }
  asking = false;
}
function loop(t) {
  requestAnimationFrame(loop);
  if (document.hidden || t - lastAt < (calm ? 500 : 38)) return;          // 25 pictures a second are enough, and kind to the battery
  const any = document.querySelector('canvas[data-wall], canvas[data-fx]'); if (!any) return;
  const dt = Math.min(200, t - lastAt); lastAt = t;
  const s = state();
  if (s.live && !s.dark && ask) { if (!asking && t - askedAt > 45 || t - askedAt > 2000) fresh(t); } else goal = null;
  if (goal) { const up = 1 - Math.exp(-dt / 30), down = 1 - Math.exp(-dt / 90); for (let i = 0; i < SIZE; i++) now[i] += (goal[i] - now[i]) * (goal[i] > now[i] ? up : down); }          // it lights up at once and fades softly: no hard blinking on the phone
  paint(t, (turn = !turn));          // the small ones at half the pace
}
