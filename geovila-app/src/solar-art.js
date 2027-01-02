// The drawings of the Solar page: small isometric pictures, made from corners in space (x to the right, y to the left, z up).
const n1 = (v) => +v.toFixed(1), at = (x, y, z = 0) => `${n1((x - y) * 0.866)} ${n1((x + y) * 0.5 - z)}`;
const poly = (c, pts, a = '') => `<path d="M${pts.map((p) => at(...p)).join('L')}Z" fill="${c}" ${a}/>`;
const line = (c, w, ...runs) => `<path d="${runs.map((r) => `M${r.map((p) => at(...p)).join('L')}`).join('')}" fill="none" stroke="${c}" stroke-width="${w}" stroke-linecap="round" stroke-linejoin="round"/>`;
// A box seen from its front corner: top, left side, right side.
const box = (x, y, z, dx, dy, dz, t, l, r) => poly(l, [[x, y + dy, z], [x + dx, y + dy, z], [x + dx, y + dy, z + dz], [x, y + dy, z + dz]]) + poly(r, [[x + dx, y + dy, z], [x + dx, y, z], [x + dx, y, z + dz], [x + dx, y + dy, z + dz]]) + poly(t, [[x, y, z + dz], [x + dx, y, z + dz], [x + dx, y + dy, z + dz], [x, y + dy, z + dz]]);
const onX = (c, x, y0, y1, z0, z1, a) => poly(c, [[x, y0, z0], [x, y1, z0], [x, y1, z1], [x, y0, z1]], a); // on a right side
const onY = (c, y, x0, x1, z0, z1, a) => poly(c, [[x0, y, z0], [x1, y, z0], [x1, y, z1], [x0, y, z1]], a); // on a left side

// Light running along a cable, from the start of the path to its end: bright heads with fading tails, one after another in the colours given
// (the colour says where that energy comes from). More power: faster and thicker.
const GAP = 26;
export function run(d, cols, watts, k = 1) {
  const c = [].concat(cols), n = c.length, p = Math.abs(watts), t = Math.max(0.36, 1.15 - p / 7500) * n, w = (4 + Math.min(3.2, p / 1500)) * k, L = GAP * n;
  return `<g fill="none" stroke-linecap="round" style="--d:${t.toFixed(2)}s;--p:${L}px">${c.map((col, i) => [[15, 1, 0.32, col], [8, 1, 0.8, col], [0.1, 0.72, 1, '#FFFFFF']].map(([l, f, o, x]) => `<path class="s-run" style="--o:${l + i * GAP}px" d="${d}" stroke="${x}" stroke-width="${n1(w * f)}" opacity="${o}" stroke-dasharray="${l} ${L - l}"/>`).join('')).join('')}</g>`;
}

// The ground under a drawing; its edge takes the colour of what flows there.
export const tile = (s, col) => { const q = [[-s, -s], [s, -s], [s, s], [-s, s]]; return `<g transform="translate(0 5)">${poly(col || '#111A2A', q, `stroke="${col || '#111A2A'}" stroke-width="10" stroke-linejoin="round" ${col ? 'class="s-pulse"' : ''}`)}</g><g transform="translate(0 2.500)">${poly('#16213A', q, 'stroke="#16213A" stroke-width="10" stroke-linejoin="round"')}</g>${poly('#24324D', q, 'stroke="#24324D" stroke-width="10" stroke-linejoin="round"')}`; };

export function panel(on, live) {
  const A = [-15, 47], B = [25, 6], W = 46, pt = (u, v) => [A[0] + (B[0] - A[0]) * v, W - 2 * W * u, A[1] + (B[1] - A[1]) * v]; // u along the row, v from top to bottom
  let o = line('#5E6E8C', 3, [[-15, 34, 0], [-13, 34, 44]], [[-15, -34, 0], [-13, -34, 44]], [[12, 34, 0], [10, 34, 20]], [[12, -34, 0], [10, -34, 20]]);
  const face = (u0, u1, v0, v1) => [pt(u0, v0), pt(u1, v0), pt(u1, v1), pt(u0, v1)], drop = (p) => [p[0] - 1, p[1], p[2] - 4];
  o += poly('#7D8CA8', [pt(0, 1), pt(1, 1), drop(pt(1, 1)), drop(pt(0, 1))]) + poly('#9FB0CC', [pt(0, 0), pt(0, 1), drop(pt(0, 1)), drop(pt(0, 0))]) + poly('#E3EBF7', face(0, 1, 0, 1));
  for (let c = 0; c < 4; c++) for (let r = 0; r < 2; r++) {
    const u0 = c / 4 + 0.011, u1 = (c + 1) / 4 - 0.011, v0 = r / 2 + 0.024, v1 = (r + 1) / 2 - 0.024;
    o += poly(on ? ['#2A6BD8', '#245FC6', '#1F54B4', '#1A499F'][c] : ['#27406C', '#233A62', '#1F3458', '#1B2E4F'][c], face(u0, u1, v0, v1));
    const g = []; for (let i = 1; i < 3; i++) g.push([pt(u0 + (u1 - u0) * i / 3, v0), pt(u0 + (u1 - u0) * i / 3, v1)]); for (let i = 1; i < 4; i++) g.push([pt(u0, v0 + (v1 - v0) * i / 4), pt(u1, v0 + (v1 - v0) * i / 4)]);
    o += line(on ? '#7FB2FF' : '#4A628E', 0.6, ...g);
  }
  if (on && live) return `${o}<clipPath id="pc">${poly('#000', face(0, 1, 0, 1))}</clipPath><g clip-path="url(#pc)"><g class="s-shine">${poly('#FFFFFF', [pt(0.06, -0.1), pt(0.2, -0.1), pt(0.06, 1.1), pt(-0.08, 1.1)], 'opacity=".38"')}${poly('#FFFFFF', [pt(0.25, -0.1), pt(0.29, -0.1), pt(0.15, 1.1), pt(0.11, 1.1)], 'opacity=".3"')}</g></g>`;
  return o + (on ? poly('#FFFFFF', [pt(0.1, 0), pt(0.26, 0), pt(0.02, 0.62), pt(0.02, 0.2)], 'opacity=".26"') + poly('#FFFFFF', [pt(0.66, 0), pt(0.74, 0), pt(0.4, 1), pt(0.32, 1)], 'opacity=".2"') : '');
}
export function battery(soc, flow = 0) {
  const n = soc == null ? 0 : Math.max(soc > 2 ? 1 : 0, Math.round(soc / 20)), c = soc != null && soc < 21 ? '#FF9A6B' : '#5AB0FF';
  let o = box(-13, -22, 0, 24, 44, 4, '#5A6984', '#3B4861', '#4B5A76') + box(-12, -21, 4, 22, 42, 60, '#FFFFFF', '#AAB8CF', '#E1E8F3') + onX('#C6D1E2', 10, -21, 21, 58, 59.5) + onX('#0F1A2B', 10, -12, 12, 11, 54, 'stroke="#0F1A2B" stroke-width="3" stroke-linejoin="round"');
  for (let i = 0; i < 5; i++) { const q = [10, -10.5, 10.5, 12.5 + i * 8.3, 18.7 + i * 8.3], moves = flow && i < n + (flow < 0 ? 1 : 0); o += onX('#26354F', ...q) + (i < n || moves ? onX(c, ...q, moves ? `class="${i < n ? 's-seg' : 's-next'}" style="animation-delay:${((flow < 0 ? i : 4 - i) * 0.17).toFixed(2)}s"` : '') : ''); }
  return o + line('#8896B0', 1, [[-12, 21, 30], [10, 21, 30]]) + box(-6, -15, 64, 7, 7, 3, '#FF8A5C', '#C85B33', '#E87345') + box(-6, 7, 64, 7, 7, 3, '#8FA0BD', '#5D6C88', '#7486A5');
}
export function pylon(on, watts = 0, col = '#FFC53D') {
  const L = [[0, 16], [20, 11], [38, 7.5], [54, 5], [70, 4], [86, 3]], far = '#7485A6', near = '#DCE5F4', q = (i) => { const [z, s] = L[i]; return [[-s, -s, z], [s, -s, z], [s, s, z], [-s, s, z]]; };
  const wire = on ? col : '#5F6F8D', back = [], front = [], thin = [];
  for (let i = 0; i < L.length - 1; i++) { const a = q(i), b = q(i + 1); back.push([a[0], b[0]]); front.push([a[1], b[1]], [a[2], b[2]], [a[3], b[3]]); thin.push([a[1], b[2]], [a[2], b[1]], [a[2], b[3]], [a[3], b[2]], [b[1], b[2], b[3]]); }
  let o = line(far, 1.6, ...back), ends = [];
  for (const [z, l] of [[56, 27], [69, 22], [82, 17]]) for (const s of [1, -1]) { front.push([[0, 0, z + 4], [l * s, -l * s, z], [0, 0, z - 1]]); thin.push([[l * s * 0.5, -l * s * 0.5, z + 2], [l * s * 0.5, -l * s * 0.5, z - 0.5]]); ends.push([l * s, -l * s, z]); }
  for (const e of ends) { const s = Math.sign(e[0]), [x, y] = at(e[0], e[1], e[2] - 7).split(' ').map(Number); o += `<path d="M${x} ${y}q${9 * s} 7 ${19 * s} 5" fill="none" stroke="${wire}" stroke-width="1.300" opacity=".75"/>`; }
  o += line('#9AAAC8', 1, ...thin) + line(near, 2, ...front) + line(near, 2, [[0, 0, 86], [0, 0, 94]]);
  for (const e of ends) { const [x, y] = at(...e).split(' ').map(Number); o += `<path d="M${x} ${y}v7" stroke="${on ? col : '#8FA0BD'}" stroke-width="3" stroke-linecap="round"/>`; }
  if (watts) for (const s of [1, -1]) {
    const [x, y] = at(27 * s, -27 * s, 49).split(' ').map(Number), [, c] = at(0, 0, 58).split(' ').map(Number), x1 = n1(x + 19 * s), y1 = y + 5;
    o += run(watts > 0 ? `M${x1} ${y1}Q${n1(x + 9 * s)} ${y + 7} ${x} ${y}L0 ${c}V-94` : `M0 -94V${c}L${x} ${y}Q${n1(x + 9 * s)} ${y + 7} ${x1} ${y1}`, col, watts, 0.7);
  }
  return o;
}
export function house(on) {
  const x0 = -25, x1 = 21, y = 22, h = 30, top = 56, glow = on ? '#FFD36B' : '#3A4A68', warm = on ? '#FFE9A8' : '#4C5E80', g = (v) => h + (top - h) * (1 - Math.abs(v) / y);
  const slope = (x, t, up = 0) => [x, 28 * (1 - t), 23 + (top - 23) * t + up]; // the roof side that faces us: t from the eaves to the ridge
  let o = poly('#C9B79E', [[x0, y, 0], [x1, y, 0], [x1, y, h], [x0, y, h]]) + poly('#F6EFE2', [[x1, y, 0], [x1, -y, 0], [x1, -y, h], [x1, 0, top], [x1, y, h]]);
  o += onY('#8D7B66', y, x0, x1, 0, 4) + onX('#B8A58C', x1, -y, y, 0, 4) + onY(glow, y, x0 + 7, x0 + 16, 9, 19) + onY(glow, y, x0 + 27, x0 + 36, 9, 19);
  o += poly('#A9713F', [[x1, 17, g(17)], [x1, -17, g(17)], [x1, 0, top]]);                                                                     // wood under the gable
  if (on) o += `<g class="s-pulse" opacity=".8">${poly('#FFD36B', [[x1 + 1, -19, 0], [x1 + 1, -3, 0], [x1 + 17, 1, 0], [x1 + 17, -23, 0]], 'opacity=".16"')}</g>`;
  o += onX('#7A4D2B', x1, 1, 11, 0, 19) + onX(warm, x1, 3, 9, 9, 16) + onX(glow, x1, -17, -5, 8, 18) + line('#F6EFE2', 1, [[x1, -11, 8], [x1, -11, 18]]) + onX(glow, x1, -6, 6, 29, 42) + line('#A9713F', 1.2, [[x1, 0, 29], [x1, 0, 42]]);
  o += box(x1, -15, 24.500, 6, 30, 2, '#C98F58', '#7A4D2B', '#8F5B33') + line('#8F5B33', 1.400, [[x1 + 6, 15, 33], [x1 + 6, -15, 33]], ...[15, 9, 3, -3, -9, -15].map((v) => [[x1 + 6, v, 26], [x1 + 6, v, 33]]));
  o += box(-16, -7, 42, 7, 7, 24, '#D9C6AC', '#9C8971', '#C2AE94');
  o += poly('#5A3A2C', [slope(x0 - 4, 0), slope(x1 + 7, 0), slope(x1 + 7, 0, -3), slope(x0 - 4, 0, -3)]) + poly('#8A4B37', [slope(x0 - 4, 0), slope(x1 + 7, 0), slope(x1 + 7, 1), slope(x0 - 4, 1)]) + poly('#6B3728', [slope(x1 + 7, 0), slope(x1 + 7, 1), slope(x1 + 7, 1, -4), slope(x1 + 7, 0, -4)]);
  o += poly('#5A3A2C', [[x1 + 7, -28, 23], [x1 + 7, 0, top], [x1 + 7, 0, top - 4], [x1 + 7, -28, 19]]);
  o += line('#A4604A', 0.7, ...[0.2, 0.4, 0.6, 0.8].map((t) => [slope(x0 - 4, t), slope(x1 + 7, t)]));
  for (let i = 0; i < 3; i++) { const a = x0 + 3 + i * 14; o += poly('#DCE6F5', [slope(a, 0.2, 1.5), slope(a + 13, 0.2, 1.5), slope(a + 13, 0.84, 1.5), slope(a, 0.84, 1.5)]) + poly('#2358B5', [slope(a + 0.9, 0.23, 1.6), slope(a + 12.1, 0.23, 1.6), slope(a + 12.1, 0.81, 1.6), slope(a + 0.9, 0.81, 1.6)]) + line('#79ABF7', 0.6, [slope(a + 6.5, 0.23, 1.6), slope(a + 6.5, 0.81, 1.6)], ...[0.42, 0.61].map((t) => [slope(a + 0.9, t, 1.6), slope(a + 12.1, t, 1.6)])); }
  return o;
}
const WAVE = [[5, 9, 35], [5, 5, 41], [5, 1, 37], [5, -3, 43], [5, -9, 39]];
export function inverter(live) {
  const c = live ? '#5BE3A4' : '#FF9A6B';
  return box(-8, -19, 0, 14, 38, 3, '#5A6984', '#3B4861', '#4B5A76') + box(-7, -18, 3, 12, 36, 52, '#FFFFFF', '#A3B1C9', '#E6ECF5') + onX('#CBD5E5', 5, -18, 18, 13, 14.2) + onX('#101B2D', 5, -11, 11, 31, 47, 'stroke="#101B2D" stroke-width="2.500" stroke-linejoin="round"')
    + (live ? line('#7A6430', 1.700, WAVE) + `<path class="s-wave" d="M${WAVE.map((p) => at(...p)).join('L')}" pathLength="60" fill="none" stroke="#FFC94D" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" stroke-dasharray="26 34"/>` : line('#5F6F8D', 1.700, [[5, 7, 39], [5, -7, 39]])) + onX(c, 5, 4, 7, 21, 24, live ? '' : 'class="s-blink"') + onX('#9FB0CC', 5, -1.5, 1.5, 21, 24) + onX('#9FB0CC', 5, -7, -4, 21, 24) + line('#8896B0', 0.9, ...[7, 9.500].map((z) => [[5, 12, z], [5, -12, z]]));
}
export const sun = (x, y) => `<g transform="translate(${x} ${y})"><circle r="46" fill="url(#sg)"/><g class="s-rays" stroke="#FFC94D" stroke-width="3" stroke-linecap="round">${Array.from({ length: 8 }, (_, i) => { const a = i * Math.PI / 4, c = Math.cos(a), s = Math.sin(a); return `<path d="M${n1(c * 20)} ${n1(s * 20)}L${n1(c * 26)} ${n1(s * 26)}"/>`; }).join('')}</g><circle r="14.500" fill="#FFC94D"/><circle r="14.500" cx="-3" cy="-3" fill="#FFE08A" opacity=".55" transform="scale(.8)"/></g>`;
export const beams = (w) => ['M95 47L134 51', 'M93 59L128 70', 'M87 69L126 90'].map((d) => run(d, '#FFF0B8', w, 0.62)).join('');
export const moon = (x, y) => `<g transform="translate(${x} ${y})"><path d="M6 -14A15 15 0 1 0 14 7 12.500 12.500 0 0 1 6 -14Z" fill="#DDE6F5"/>${[[34, -16, 1.3], [52, 6, 1], [-34, -8, 1.1], [-26, 20, 0.9], [66, -22, 0.9]].map(([a, b, r]) => `<circle cx="${a}" cy="${b}" r="${r}" fill="#AFC0DD"/>`).join('')}</g>`;
export const defs = '<defs><radialGradient id="sg"><stop offset="0" stop-color="#FFC94D" stop-opacity=".55"/><stop offset="1" stop-color="#FFC94D" stop-opacity="0"/></radialGradient></defs>';

// The same drawings, small, for the numbers: what came in (arrow down) and what went out (arrow up).
const BOX = { pv: '-64 -81 128 116', load: '-50 -81 104 112', grid: '-50 -100 100 122', batt: '-38 -81 76 109' };
const BADGE = { gridin: '#FFC53D', gridout: '#3FCF7F', battin: '#5AB0FF', battout: '#5AB0FF' };
export function mini(kind, mark = '') {
  const a = kind === 'pv' ? panel(true) : kind === 'load' ? house(true) : kind === 'grid' ? pylon(true, 0, mark === 'out' ? '#3FCF7F' : '#FFC53D') : battery(80), [x, y, w, h] = BOX[kind].split(' ').map(Number), r = h * 0.19, cx = x + w - r, cy = y + h - r;
  return `<svg class="s-mini" viewBox="${BOX[kind]}" aria-hidden="true">${a}${mark ? `<circle cx="${n1(cx)}" cy="${n1(cy)}" r="${n1(r)}" fill="${BADGE[kind + mark]}" stroke="#0E1624" stroke-width="${n1(r * 0.22)}"/><path transform="translate(${n1(cx)} ${n1(cy)}) scale(${n1(r / 12 * 10) / 10})${mark === 'in' ? '' : ' rotate(180)'}" d="M0-6V6M-5 1.500 0 6.500 5 1.500" fill="none" stroke="#101A2B" stroke-width="3" stroke-linecap="round" stroke-linejoin="round"/>` : ''}</svg>`;
}
