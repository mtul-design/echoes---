/* ECHOES — live recording visualisation: ribbons / spectrum */
const VIZ = { built: null, raf: null, t: 0, level: 0.1, target: 0.45, nodes: [], glow: null, amb: [], grad: null };
const SVGNS = 'http://www.w3.org/2000/svg';
const WAVE_COUNT = 18;

function svgNode(name, attrs) {
  const n = document.createElementNS(SVGNS, name);
  for (const k in attrs) n.setAttribute(k, attrs[k]);
  return n;
}

function vizVariant() {
  return S.settings.viz === 'bars' ? 'bars' : 'waves';
}

/* ---------- setup ---------- */
function initViz() {
  const svg = $('#vizSvg');
  if (!svg) return;
  svg.innerHTML =
    '<defs>' +
      '<linearGradient id="wvGrad" x1="0" y1="0" x2="1" y2="0">' +
        '<stop offset="0" stop-color="var(--wave-a)"/>' +
        '<stop offset=".35" stop-color="var(--wave-b)"/>' +
        '<stop offset=".6" stop-color="var(--wave-c)"/>' +
        '<stop offset=".9" stop-color="var(--wave-a)"/>' +
        '<stop offset="1" stop-color="var(--wave-a)" stop-opacity="0"/>' +
      '</linearGradient>' +
      '<linearGradient id="wvFade" x1="0" y1="0" x2="1" y2="0">' +
        '<stop offset="0" stop-color="#fff" stop-opacity="0"/>' +
        '<stop offset=".05" stop-color="#fff" stop-opacity="1"/>' +
        '<stop offset=".95" stop-color="#fff" stop-opacity="1"/>' +
        '<stop offset="1" stop-color="#fff" stop-opacity="0"/>' +
      '</linearGradient>' +
      '<mask id="wvMask" maskUnits="userSpaceOnUse" x="0" y="0" width="390" height="150">' +
        '<rect x="0" y="0" width="390" height="150" fill="url(#wvFade)"/>' +
      '</mask>' +
      '<radialGradient id="ambGrad">' +
        '<stop offset="0" stop-color="var(--wave-c)" stop-opacity=".20"/>' +
        '<stop offset="1" stop-color="var(--wave-c)" stop-opacity="0"/>' +
      '</radialGradient>' +
      '<filter id="wvGlow" filterUnits="userSpaceOnUse" x="-20" y="-40" width="430" height="230">' +
        '<feGaussianBlur stdDeviation="7"/>' +
      '</filter>' +
      '<pattern id="dotGrid" width="14" height="14" patternUnits="userSpaceOnUse">' +
        '<circle cx="2" cy="2" r=".8" fill="currentColor" opacity=".14"/>' +
      '</pattern>' +
      '<radialGradient id="gridFadeGrad" gradientUnits="userSpaceOnUse" cx="195" cy="75" r="1" gradientTransform="translate(195 75) scale(205 74) translate(-195 -75)">' +
        '<stop offset="0" stop-color="#fff" stop-opacity=".9"/>' +
        '<stop offset=".55" stop-color="#fff" stop-opacity=".38"/>' +
        '<stop offset="1" stop-color="#fff" stop-opacity="0"/>' +
      '</radialGradient>' +
      '<mask id="gridFade"><rect width="390" height="150" fill="url(#gridFadeGrad)"/></mask>' +
      '<linearGradient id="barGrad" x1="0" y1="0" x2="1" y2="0">' +
        '<stop offset="0" stop-color="var(--accent)" stop-opacity="0"/>' +
        '<stop offset=".16" stop-color="var(--accent)"/>' +
        '<stop offset=".44" stop-color="var(--accent2)"/>' +
        '<stop offset=".66" stop-color="var(--accent3)"/>' +
        '<stop offset=".86" stop-color="var(--accent)"/>' +
        '<stop offset="1" stop-color="var(--accent)" stop-opacity="0"/>' +
      '</linearGradient>' +
    '</defs>' +
    '<g id="vizG"></g>';
  VIZ.grad = document.getElementById('wvGrad');
  buildViz();
}

function buildViz() {
  const g = $('#vizG');
  if (!g) return;
  const v = vizVariant();
  VIZ.built = v;
  g.innerHTML = '';
  VIZ.nodes = []; VIZ.amb = []; VIZ.glow = null;
  VIZ.barMain = VIZ.barGlow = null;
  if (VIZ.grad) VIZ.grad.setAttribute('gradientTransform', 'rotate(0 .5 .5)');

  if (v === 'bars') {
    g.appendChild(svgNode('rect', { width: 390, height: 150, fill: 'url(#dotGrid)', mask: 'url(#gridFade)' }));

    for (let i = 0; i < 2; i++) {
      const c = svgNode('ellipse', { cx: 195, cy: 75, rx: 130, ry: 44, fill: 'url(#ambGrad)' });
      g.appendChild(c);
      VIZ.amb.push(c);
    }

    VIZ.barGlow = svgNode('path', {
      fill: 'none', stroke: 'url(#barGrad)', 'stroke-width': 5.5, 'stroke-linecap': 'round',
      filter: 'url(#wvGlow)', opacity: .45
    });
    g.appendChild(VIZ.barGlow);

    VIZ.barMain = svgNode('path', {
      fill: 'none', stroke: 'url(#barGrad)', 'stroke-width': 1.3, 'stroke-linecap': 'round'
    });
    g.appendChild(VIZ.barMain);
    return;
  }

  const group = document.createElementNS(SVGNS, 'g');
  group.setAttribute('mask', 'url(#wvMask)');
  g.appendChild(group);

  const glow = document.createElementNS(SVGNS, 'path');
  glow.setAttribute('fill', 'none');
  glow.setAttribute('stroke', 'url(#wvGrad)');
  glow.setAttribute('stroke-width', '6');
  glow.setAttribute('stroke-linecap', 'round');
  glow.setAttribute('filter', 'url(#wvGlow)');
  glow.setAttribute('vector-effect', 'non-scaling-stroke');
  group.appendChild(glow);
  VIZ.glow = glow;

  for (let i = 0; i < WAVE_COUNT; i++) {
    const off = Math.abs(-1 + 2 * i / (WAVE_COUNT - 1));
    const p = document.createElementNS(SVGNS, 'path');
    p.setAttribute('fill', 'none');
    p.setAttribute('stroke', 'url(#wvGrad)');
    p.setAttribute('stroke-width', (1.95 - 1.05 * off).toFixed(2));
    p.setAttribute('stroke-linecap', 'round');
    p.setAttribute('vector-effect', 'non-scaling-stroke');
    group.appendChild(p);
    VIZ.nodes.push(p);
  }
}

/* smooth bell: zero only at the very edges, rounded top, no flat shoulders */
function drawWaves() {
  const W = 390, H = 150;
  const base = H / 2;
  const lvl = VIZ.level, t = VIZ.t;
  const lv = Math.pow(lvl, 0.7);
  const cy = base + Math.sin(t * 0.55) * 2 * lv;
  const spread = 44;
  const n = VIZ.nodes.length;

  VIZ.nodes.forEach(function (p, i) {
    const off = -1 + 2 * i / (n - 1);
    const edge = Math.abs(off);
    const ampF = 0.3 + 0.7 * Math.pow(1 - edge, 1.6);
    const A = 30 * ampF * lv + 0.7;
    let d = '';

    for (let x = 0; x <= W; x += 5) {
      const u = x / W;
      const env = Math.pow(Math.sin(Math.PI * u), 1.15);
      const ph = i * 0.14;
      const y = cy + off * spread * env
        + A * env * Math.sin(u * Math.PI * 2 * (1.3 + i * 0.02) + t * (0.85 + i * 0.02) + ph)
        + A * 0.32 * env * Math.sin(u * Math.PI * 2 * (2.7 + i * 0.04) - t * 1.1 + ph * 1.4);
      d += (x === 0 ? 'M' : 'L') + x + ' ' + y.toFixed(1) + ' ';
    }

    p.setAttribute('d', d);
    p.setAttribute('opacity', Math.min(1, (0.07 + 0.93 * Math.pow(1 - edge, 1.6)) * (0.4 + 0.6 * lvl) * 1.25).toFixed(2));
    if (i === Math.floor(n / 2) && VIZ.glow) {
      VIZ.glow.setAttribute('d', d);
      VIZ.glow.setAttribute('opacity', (0.1 + 0.24 * lvl).toFixed(2));
    }
  });
}

function drawBars() {
  if (!VIZ.barMain) return;
  const W = 390, H = 150, cy = H / 2;
  const n = 58, pad = 26, gap = (W - pad * 2) / (n - 1);
  const t = VIZ.t;
  const lvl = Math.max(VIZ.level, 0.08);
  let d = '';

  for (let i = 0; i < n; i++) {
    const u = i / (n - 1);
    const edge = Math.pow(Math.sin(Math.PI * u), 0.6);
    const hump = Math.exp(-Math.pow((u - 0.5) / 0.13, 2)) * 1.15
      + Math.exp(-Math.pow((u - 0.25) / 0.085, 2)) * 0.46
      + Math.exp(-Math.pow((u - 0.75) / 0.085, 2)) * 0.42
      + 0.05;
    const wob = 0.58 + 0.42 * Math.sin(i * 0.6 + t * 1.7) * Math.sin(i * 0.19 - t * 0.6);
    const h = 1.4 + 48 * lvl * hump * edge * wob;
    const x = pad + i * gap;
    d += 'M' + x.toFixed(1) + ' ' + (cy - h).toFixed(1) + 'V' + (cy + h).toFixed(1);
  }

  VIZ.barMain.setAttribute('d', d);
  VIZ.barGlow.setAttribute('d', d);

  VIZ.amb.forEach(function (c, i) {
    const cx = 195 + Math.sin(t * 0.19 + i * 2.1) * 46;
    const cyy = 75 + Math.cos(t * 0.23 + i * 1.4) * 10;
    c.setAttribute('cx', cx.toFixed(1));
    c.setAttribute('cy', cyy.toFixed(1));
    c.setAttribute('rx', (125 + 16 * lvl + i * 24).toFixed(1));
    c.setAttribute('ry', (42 + 10 * lvl + i * 9).toFixed(1));
    c.setAttribute('opacity', ((0.20 + 0.38 * lvl) * (0.6 + 0.4 * Math.sin(t * 0.5 + i))).toFixed(2));
  });
}

function vizTick(ts) {
  VIZ.t = ts / 1000;
  const active = rec.running && !rec.paused && !S.demo.offline && !S.demo.asrError;

  if (active) {
    if (!VIZ.external && Math.random() < 0.05) VIZ.target = 0.45 + Math.random() * 0.55;
    VIZ.level += (VIZ.target - VIZ.level) * 0.08;
  } else {
    VIZ.target = 0.05;
    VIZ.level += (0.045 - VIZ.level) * 0.13;
  }

  if (VIZ.built !== vizVariant()) buildViz();
  if (vizVariant() === 'bars') drawBars();
  else drawWaves();

  VIZ.raf = requestAnimationFrame(vizTick);
}

function startViz() {
  if (!VIZ.raf) VIZ.raf = requestAnimationFrame(vizTick);
}
function stopViz() {
  if (VIZ.raf) cancelAnimationFrame(VIZ.raf);
  VIZ.raf = null;
}
