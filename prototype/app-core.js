/* ECHOES — core: state, theme, recording engine, home */
const $ = (s, r = document) => r.querySelector(s);
const $$ = (s, r = document) => Array.from(r.querySelectorAll(s));
const esc = (s) => String(s == null ? '' : s).replace(/[&<>"]/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;' }[c]));

const LS = {
  get(k, d) { try { const v = JSON.parse(localStorage.getItem(k)); return (v === null || v === undefined) ? d : v; } catch (e) { return d; } },
  set(k, v) { try { localStorage.setItem(k, JSON.stringify(v)); } catch (e) {} },
  del(k) { try { localStorage.removeItem(k); } catch (e) {} }
};

function svg(name, size = 20) {
  const filled = FILLED.has(name);
  return '<svg class="ic" width="' + size + '" height="' + size + '" viewBox="0 0 24 24" fill="' + (filled ? 'currentColor' : 'none') +
    '" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">' + (ICON[name] || '') + '</svg>';
}
function paintIcons(root) {
  $$('[data-ic]', root || document).forEach((el) => {
    if (el.dataset.painted) return;
    el.innerHTML = svg(el.dataset.ic, +(el.dataset.size || 20));
    el.dataset.painted = '1';
  });
}

const MONTHS = ['января', 'февраля', 'марта', 'апреля', 'мая', 'июня', 'июля', 'августа', 'сентября', 'октября', 'ноября', 'декабря'];

function fmtDur(sec) {
  sec = Math.max(0, Math.round(sec || 0));
  const h = Math.floor(sec / 3600), m = Math.floor((sec % 3600) / 60), s = sec % 60;
  return h ? h + ':' + String(m).padStart(2, '0') + ':' + String(s).padStart(2, '0')
           : String(m).padStart(2, '0') + ':' + String(s).padStart(2, '0');
}
function fmtDate(iso, full) {
  const d = new Date(iso), now = new Date();
  const same = (a, b) => a.getDate() === b.getDate() && a.getMonth() === b.getMonth() && a.getFullYear() === b.getFullYear();
  const y = new Date(now); y.setDate(now.getDate() - 1);
  const hm = String(d.getHours()).padStart(2, '0') + ':' + String(d.getMinutes()).padStart(2, '0');
  if (same(d, now)) return 'Сегодня, ' + hm;
  if (same(d, y)) return 'Вчера, ' + hm;
  return d.getDate() + ' ' + MONTHS[d.getMonth()] + (full || d.getFullYear() !== now.getFullYear() ? ' ' + d.getFullYear() : '') + ', ' + hm;
}
function wordCount(t) { return (String(t || '').trim().match(/\S+/g) || []).length; }
function plural(n, a, b, c) { const n10 = n % 10, n100 = n % 100; if (n10 === 1 && n100 !== 11) return a; if (n10 >= 2 && n10 <= 4 && (n100 < 10 || n100 >= 20)) return b; return c; }

const SETTINGS_KEY = 'echoes.settings.v2';

const S = {
  settings: Object.assign({ theme: 'system', palette: 'lavender', lang: 'auto', saveAudio: true, autoTitle: true, liveText: true, viz: 'waves', micGain: 1, audioAsked: false, sttMode: 'builtin', sttModel: 'gigaam-v3', prompts: { summary: '', highlights: '', normalize: '' }, modelsReady: { 'gigaam-v3': true, 'whisper-tiny': false, 'whisper-base': false } }, LS.get(SETTINGS_KEY, {})),
  records: LS.get('echoes.records', null),
  draft: LS.get('echoes.draft', null),
  hasOwn: LS.get('echoes.hasOwn', false),
  trash: LS.get('echoes.trash', []),
  aiText: LS.get('echoes.ai.text', []),
  aiStt: LS.get('echoes.ai.stt', []),
  aiExpanded: { text: null, stt: null },
  screen: null,
  stack: [],
  mode: 'idle',
  q: '',
  sort: 'new',
  detailId: null,
  exportId: null,
  fmt: 'txt',
  demo: { offline: false, micDenied: false, asrError: false, aiError: false, noModel: false, cloudFail: false },
  ai: { pending: null, error: null },
  audio: { id: null, playing: false, t: 0, timer: null }
};
if (!S.records) { S.records = seedRecords(); LS.set('echoes.records', S.records); }
S.records.forEach(function (r) {
  if (!r.status) { r.status = 'FINAL'; r.engine = 'GigaAM · локально'; r.revision = 1; }
});

const rec = {
  running: false, paused: false, started: 0, base: 0, elapsed: 0,
  timerId: null, wordId: null, savedAt: 0,
  committed: [], pending: [], pos: { p: 0, w: 0 },
  needPara: true, curP: null, interim: null, stick: true
};

function currentElapsed() {
  if (!rec.running) return rec.elapsed;
  return rec.paused ? rec.base : rec.base + (Date.now() - rec.started);
}

function persistRecords() { LS.set('echoes.records', S.records); }
function persistSettings() { LS.set(SETTINGS_KEY, S.settings); }
function persistTrash() { LS.set('echoes.trash', S.trash); }
function persistAi() {
  LS.set('echoes.ai.text', S.aiText);
  LS.set('echoes.ai.stt', S.aiStt);
}
function aiConfigured() {
  return S.aiText.some(function (c) { return c.key; });
}
function sttConfigured() {
  return S.settings.sttMode === 'api' && S.aiStt.some(function (c) { return c.key; });
}

function textHash(t) { return String(t || '').length + ':' + String(t || '').slice(0, 32); }
function refineText(t) {
  let s = String(t).replace(/\s+/g, ' ').trim();
  s = s.replace(/(^|[.!?…]\s+)([а-яёa-z])/g, function (m, p, c) { return p + c.toUpperCase(); });
  if (s && !/[.!?…]$/.test(s)) s += '.';
  return s;
}

const TRASH_TTL = 14 * 24 * 3600 * 1000;
function purgeTrash() {
  const now = Date.now();
  const before = S.trash.length;
  S.trash = S.trash.filter(function (t) { return now - t.deletedAt < TRASH_TTL; });
  if (S.trash.length !== before) persistTrash();
}
function moveToTrash(item) {
  S.trash.unshift(Object.assign({}, item, { deletedAt: Date.now() }));
  persistTrash();
}

/* ---------- theme ---------- */
const mq = window.matchMedia('(prefers-color-scheme: dark)');
function resolvedTheme() { return S.settings.theme === 'system' ? (mq.matches ? 'dark' : 'light') : S.settings.theme; }
function applyTheme() {
  document.documentElement.dataset.theme = resolvedTheme();
  document.documentElement.dataset.palette = S.settings.palette;
}
mq.addEventListener('change', () => { if (S.settings.theme === 'system') applyTheme(); });

/* ---------- toast ---------- */
let toastT;
function toast(msg) {
  const t = $('#toast'); if (!t) return;
  t.textContent = msg; t.classList.add('show');
  clearTimeout(toastT); toastT = setTimeout(() => t.classList.remove('show'), 2200);
}

/* ---------- nav ---------- */
function nav(name, opts) {
  opts = opts || {};
  if (!opts.replace && S.screen && S.screen !== name) S.stack.push(S.screen);
  S.screen = name;
  $$('.screen').forEach((el) => el.classList.toggle('active', el.id === 's-' + name));
  if (name === 'home') renderHome();
  if (name === 'history') renderHistory();
  if (name === 'settings') renderSettings();
  if (name === 'trash') renderTrash();
  updateRecChipsUI();
  paintIcons();
}
function back() {
  const prev = S.stack.pop() || 'home';
  nav(prev, { replace: true });
}

/* ---------- cross-fade for broad state changes ---------- */
const reduceMotion = window.matchMedia('(prefers-reduced-motion: reduce)');
function smooth(fn) {
  if (!document.startViewTransition || reduceMotion.matches) { fn(); return; }
  document.startViewTransition(fn);
}

/* ---------- recording ---------- */
function setMode(m) {
  S.mode = m;
  const home = $('#s-home');
  if (home) home.dataset.mode = m;
}

function resetRecording() {
  rec.committed = []; rec.pending = []; rec.pos = { p: 0, w: 0 };
  rec.needPara = true; rec.curP = null; rec.stick = true;
  rec.base = 0; rec.elapsed = 0; rec.paused = false;
  const text = $('#trText'); if (text) text.innerHTML = '';
  const empty = $('#trEmpty'); if (empty) empty.style.display = '';
  const sc = $('#trScroll'); if (sc) sc.scrollTop = 0;
  const zone = $('#recTextzone'); if (zone) zone.classList.remove('has-text');
  rec.interim = document.createElement('span');
  rec.interim.className = 'interim';
  rec.interim.textContent = '';
}

function fullTranscript() {
  var words = (rec.committed || []).slice();
  if (rec.pending && rec.pending.length) words = words.concat(rec.pending);
  return words.join(' ').replace(/\s+/g, ' ').trim();
}

function updatePreviewUI() {
  const zone = $('#recTextzone'); if (!zone) return;
  const hasText = !!fullTranscript() || !!(rec.interim && rec.interim.textContent.trim());
  zone.classList.toggle('has-text', hasText);
  if (hasText && rec.stick) {
    const sc = $('#trScroll');
    if (sc) sc.scrollTop = sc.scrollHeight;
  }
}

function ensurePara() {
  if (!rec.curP || rec.needPara) {
    const p = document.createElement('p');
    p.className = 'para';
    $('#trText').appendChild(p);
    rec.curP = p; rec.needPara = false;
    if (rec.interim) p.appendChild(rec.interim);
  }
  if (rec.interim && rec.interim.parentNode !== rec.curP) rec.curP.appendChild(rec.interim);
  return rec.curP;
}

function commitWord(word, animate) {
  const p = ensurePara();
  const s = document.createElement('span');
  s.className = animate === false ? 'w still' : 'w';
  s.textContent = word + ' ';
  if (rec.interim && rec.interim.parentNode === p) p.insertBefore(s, rec.interim);
  else p.appendChild(s);
  rec.committed.push(word);
}

function flushPending() {
  while (rec.pending.length) commitWord(rec.pending.shift());
  if (rec.interim) rec.interim.textContent = '';
}

function nextWord() {
  const paras = LIVE_SCRIPT;
  if (rec.pos.p >= paras.length) rec.pos = { p: 0, w: 0 };
  const words = paras[rec.pos.p].split(/\s+/);
  if (rec.pos.w >= words.length) {
    flushPending();
    rec.pos = { p: rec.pos.p + 1, w: 0 };
    rec.needPara = true;
    if (rec.pos.p >= paras.length) rec.pos = { p: 0, w: 0 };
    return nextWord();
  }
  return words[rec.pos.w++];
}

function tick() {
  if (!rec.running || rec.paused || S.demo.offline || S.demo.asrError) return;
  if (!S.settings.liveText || S.demo.noModel) return;
  const w = nextWord();
  if (!w) return;
  rec.pending.push(w);
  if (rec.pending.length > 3) commitWord(rec.pending.shift());
  if (rec.interim) rec.interim.textContent = rec.pending.join(' ');
  const empty = $('#trEmpty'); if (empty) empty.style.display = 'none';
  updatePreviewUI();
  if (rec.stick) { const sc = $('#trScroll'); if (sc) sc.scrollTop = sc.scrollHeight; }
}

function tickTimer() {
  if (!rec.running) return;
  rec.elapsed = currentElapsed();
  const el = $('#recTimer'); if (el) el.textContent = fmtDur(rec.elapsed / 1000);
  updateRecChipsUI();
  updateRecBanner();
  if (Date.now() - rec.savedAt > 2500) saveDraft();
}

function saveDraft() {
  if (!rec.running || rec.elapsed < 1000) return;
  rec.savedAt = Date.now();
  const text = rec.committed.join(' ');
  if (!text.trim()) return;
  S.draft = { text: text, elapsed: Math.round(rec.elapsed), at: Date.now() };
  LS.set('echoes.draft', S.draft);
}

function startRecording() {
  if (rec.running) { setMode(rec.paused ? 'pause' : 'rec'); startViz(); return; }
  if (S.demo.micDenied) { openMicSheet(); return; }
  if (!S.settings.audioAsked) { openAudioAsk(); return; }
  resetRecording();
  setMode('rec');
  const empty = $('#trEmpty');
  if (empty) {
    const live = S.settings.liveText && !S.demo.noModel;
    const b = empty.querySelector('b'), s = empty.querySelector('span');
    if (b) b.textContent = live ? 'Слушаем…' : 'Текст появится после остановки';
    if (s) s.textContent = live ? 'Говорите — текст будет собираться здесь' : 'Живой текст выключен — расшифровка после записи';
  }
  updateRecUI();
  if (S.screen !== 'home') nav('home');
  rec.running = true;
  rec.started = Date.now();
  rec.base = 0;
  clearInterval(rec.wordId); clearInterval(rec.timerId);
  rec.wordId = setInterval(tick, 280);
  rec.timerId = setInterval(tickTimer, 200);
  const timer = $('#recTimer'); if (timer) timer.textContent = '00:00';
  startViz();
}

function pauseRec() {
  if (!rec.running) return;
  rec.base = currentElapsed();
  rec.elapsed = rec.base;
  rec.paused = true;
  setMode('pause');
  updateRecUI();
}

function resumeRec() {
  if (!rec.running) return;
  rec.paused = false;
  rec.started = Date.now();
  setMode('rec');
  updateRecUI();
}

function stopRec() {
  if (!rec.running) return;
  rec.elapsed = currentElapsed();
  rec.running = false;
  rec.paused = true;
  clearInterval(rec.wordId); clearInterval(rec.timerId);
  rec.wordId = rec.timerId = null;
  if (!S.settings.liveText || S.demo.noModel) {
    const words = LIVE_SCRIPT.slice(0, 2).join(' ').split(/\s+/);
    words.forEach(function (w) { commitWord(w, false); });
    rec.pending = [];
  }
  flushPending();
  if (rec.interim) { rec.interim.remove(); rec.interim = null; }
  updatePreviewUI();
  setMode('finish');
  updateRecUI();
  stopViz();
  openFinishSheet();
}

function resumeFromFinish() {
  if (!rec.committed.length && !rec.elapsed) { closeSheet(true); startRecording(); return; }
  rec.running = true;
  rec.paused = false;
  rec.started = Date.now();
  rec.base = rec.elapsed;
  if (rec.curP) rec.needPara = false;
  rec.interim = document.createElement('span');
  rec.interim.className = 'interim';
  rec.interim.textContent = '';
  setMode('rec');
  updateRecUI();
  startViz();
  closeSheet(true);
}

function toIdle() {
  rec.running = false; rec.paused = false;
  clearInterval(rec.wordId); clearInterval(rec.timerId);
  rec.wordId = rec.timerId = null;
  stopViz();
  resetRecording();
  setMode('idle');
  updateRecUI();
  renderHome();
}

function updateRecUI() {
  updateRecChipsUI();
  const status = $('#recStatus'), dot = $('#recDot'), pauseBtn = $('#pauseBtn'), err = $('#trErr');
  if (!status) return;
  const paused = S.mode === 'pause' || (rec.running && rec.paused);
  if (dot) {
    dot.classList.toggle('paused', paused && !S.demo.offline);
    dot.classList.toggle('warn', !paused && (S.demo.offline || S.demo.asrError));
  }
  if (paused) status.textContent = 'Пауза';
  else if (S.demo.offline) status.textContent = 'Нет подключения';
  else if (S.demo.asrError) status.textContent = 'Ошибка распознавания';
  else status.textContent = 'Запись';

  if (pauseBtn) {
    pauseBtn.innerHTML = svg(paused ? 'play' : 'pause', 16) + '<span>' + (paused ? 'Продолжить' : 'Пауза') + '</span>';
  }
  const badge = $('#recBadge');
  if (badge) badge.textContent = (S.settings.liveText && !S.demo.noModel) ? 'Черновик · локально' : 'Запись локально';
  const cloud = $('#cloudHint');
  if (cloud) cloud.classList.toggle('show', sttConfigured());
  if (err) {
    if (S.demo.offline && !paused) {
      err.innerHTML = '<div class="eb-top">' + svg('wifiOff', 16) + 'Нет подключения</div><p>Запись продолжается. Текст восстановится, когда связь вернётся.</p>';
      err.classList.add('show');
    } else if (S.demo.asrError && !paused) {
      err.innerHTML = '<div class="eb-top">' + svg('alert', 16) + 'Не удалось распознать</div><p>Запись продолжается — текст не потеряется. Попробуйте ещё раз.</p><button data-act="retry-asr">Повторить</button>';
      err.classList.add('show');
    } else err.classList.remove('show');
  }
  updateRecBanner();
}

function updateRecBanner() {
  const b = $('#recBanner'); if (!b) return;
  const on = rec.running && S.mode === 'idle';
  b.classList.toggle('show', on);
  const t = $('#recBannerTime');
  if (t) t.textContent = fmtDur(currentElapsed() / 1000);
}

function minimizeRecording() {
  if (!rec.running) { setMode('idle'); renderHome(); return; }
  setMode('idle');
  stopViz();
  renderHome();
  toast('Запись продолжается');
}

function returnToRecording() {
  if (!rec.running) { startRecording(); return; }
  setMode(rec.paused ? 'pause' : 'rec');
  startViz();
  updateRecUI();
}

function updateRecChipsUI() {
  const show = rec.running && S.screen !== 'home';
  ['#recChipHist', '#recChipDetail'].forEach((sel) => {
    const el = $(sel); if (!el) return;
    el.classList.toggle('show', show);
    const t = el.querySelector('span');
    if (t) t.textContent = fmtDur(currentElapsed() / 1000);
  });
}

/* ---------- home ---------- */
function renderHome() {
  const offline = $('#offlineBanner');
  if (offline) offline.classList.toggle('show', S.demo.offline);
  const draft = $('#draftBanner');
  if (draft) draft.classList.toggle('show', !!S.draft && !rec.running && S.mode === 'idle');
  const modeChip = $('#modeChip');
  if (modeChip) modeChip.textContent = S.settings.saveAudio ? 'Текст + аудио' : 'Только текст';
  renderLast();
  updateRecBanner();
}

function renderLast() {
  const box = $('#lastRec'); if (!box) return;
  const last = S.records[0];
  if (!S.hasOwn || !last) { box.innerHTML = ''; return; }
  box.innerHTML =
    '<button class="last-row" data-act="open" data-id="' + last.id + '">' +
      '<span class="lr-ic">' + svg('echo', 17) + '</span>' +
      '<span class="lr-main">' +
        '<span class="lr-title">' + esc(last.title) + '</span>' +
        '<span class="lr-meta">' + fmtDate(last.createdAt) + ' · ' + fmtDur(last.duration) + '</span>' +
      '</span>' +
      '<span class="chev">›</span>' +
    '</button>';
}

/* ---------- demo ---------- */
function renderPanel() {
  const box = $('#panelToggles'); if (!box) return;
  box.innerHTML = DEMO_TOGGLES.map((t) =>
    '<button class="pbtn ' + (S.demo[t.id] ? 'on' : '') + '" data-act="demo" data-v="' + t.id + '"><span>' + t.label + '</span><span class="tick">✓</span></button>'
  ).join('');
}
