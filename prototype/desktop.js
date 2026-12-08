/* ECHOES — desktop: full port of the mobile prototype + audio-source toggle (mic / system sound).
   Reuses data.js (PALETTES, ICON, FILLED, LIVE_SCRIPT, DEMO_TOGGLES, seedRecords) and viz.js. */

/* ---------- helpers ---------- */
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
  return h ? h + ':' + String(m).padStart(2, '0') + ':' + String(s).padStart(2, '0') : String(m).padStart(2, '0') + ':' + String(s).padStart(2, '0');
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
function gainLabel(g) { const p = Math.round((g - 1) * 100); return p > 0 ? '+' + p + '%' : p < 0 ? p + '%' : '0%'; }
function maskKey(k) { k = String(k || ''); return k.length <= 10 ? '••••••••' : k.slice(0, 4) + '••••••••' + k.slice(-4); }

/* ---------- state ---------- */
const SK = 'echoes.desktop.settings';
const S = {
  settings: Object.assign({ theme: 'system', palette: 'lavender', lang: 'auto', saveAudio: true, autoTitle: true, liveText: true, viz: 'waves', micGain: 1, audioAsked: false, source: 'mic', sttMode: 'builtin' }, LS.get(SK, {})),
  records: LS.get('echoes.desktop.records', null),
  draft: LS.get('echoes.desktop.draft', null),
  hasOwn: LS.get('echoes.desktop.hasOwn', false),
  trash: LS.get('echoes.desktop.trash', []),
  aiText: LS.get('echoes.desktop.ai.text', []),
  aiStt: LS.get('echoes.desktop.ai.stt', []),
  aiExpanded: { text: null, stt: null },
  mode: 'idle',
  q: '',
  sort: 'new',
  detailId: null,
  exportId: null,
  demo: { offline: false, micDenied: false, asrError: false, aiError: false, noModel: false, cloudFail: false },
  ai: { pending: null, error: null },
  audio: { id: null, playing: false, t: 0, timer: null }
};
if (!S.records) { S.records = seedRecords(); LS.set('echoes.desktop.records', S.records); }
S.records.forEach((r) => { if (!r.status) { r.status = 'FINAL'; r.engine = 'GigaAM · локально'; r.revision = 1; } });

const rec = {
  running: false, paused: false, started: 0, base: 0, elapsed: 0,
  timerId: null, wordId: null, savedAt: 0, stick: true,
  text: '', int: '', src: 'mic', stream: null, an: null, ctx: null, sr: null, real: false, sim: false, ended: false
};
let V = { k: 'idle', id: null }; // view key: idle | rec | det | trash | set
let phI = 0, phW = [];

const persistRecords = () => LS.set('echoes.desktop.records', S.records);
const persistSettings = () => LS.set(SK, S.settings);
const persistTrash = () => LS.set('echoes.desktop.trash', S.trash);
const persistAi = () => { LS.set('echoes.desktop.ai.text', S.aiText); LS.set('echoes.desktop.ai.stt', S.aiStt); };
const aiConfigured = () => S.aiText.some((c) => c.key);
const sttConfigured = () => S.settings.sttMode === 'api' && S.aiStt.some((c) => c.key);

const TRASH_TTL = 14 * 24 * 3600 * 1000;
function purgeTrash() {
  const now = Date.now(), before = S.trash.length;
  S.trash = S.trash.filter((t) => now - t.deletedAt < TRASH_TTL);
  if (S.trash.length !== before) persistTrash();
}
function moveToTrash(item) { S.trash.unshift(Object.assign({}, item, { deletedAt: Date.now() })); persistTrash(); }
function findRecord(id) { return S.records.find((r) => r.id === id); }
function currentDetail() { return findRecord(V.id); }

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
  clearTimeout(toastT); toastT = setTimeout(() => t.classList.remove('show'), 2400);
}

/* ---------- modal ---------- */
function openModal(html) {
  const m = $('#modal'), ov = $('#ov');
  if (!m) return;
  m.innerHTML = html; m.scrollTop = 0;
  ov.classList.add('on');
  paintIcons(m);
}
function closeModal() { $('#ov').classList.remove('on'); }
function dismissModal() {
  // closing the finished-recording sheet returns to the recording, as in the app
  if (S.mode === 'finish' && rec.running === false) { resumeFromFinish(); return; }
  closeModal();
}

let confirmCb = null;
function askConfirm(o) {
  confirmCb = o.cb;
  openModal(
    '<div class="sheet-head"><div class="st">' + esc(o.title) + '</div><button class="x" data-act="sheet-close">' + svg('close', 18) + '</button></div>' +
    '<div class="dialog-text">' + esc(o.text) + '</div>' +
    '<button class="btn ' + (o.danger === false ? 'pri' : 'dng') + '" data-act="confirm-ok" style="margin-top:16px">' + esc(o.ok || 'Удалить') + '</button>' +
    '<button class="link" data-act="sheet-close">Отмена</button>'
  );
}

/* ---------- view / render ---------- */
function view(k, id) { V = { k: k, id: id || null }; render(); }
function render() { side(); main(); }

function srcName(s) { return s === 'out' ? 'Звук из динамиков' : 'Микрофон'; }

function side() {
  const trashCnt = $('#trashCnt');
  if (trashCnt) { trashCnt.textContent = S.trash.length; trashCnt.style.display = S.trash.length ? '' : 'none'; }
  const q = S.q.trim().toLowerCase();
  let items = S.records.filter((r) => !q || (r.title + ' ' + r.text).toLowerCase().includes(q));
  items = items.slice().sort((a, b) => b.date ? b.date - a.date : new Date(b.createdAt) - new Date(a.createdAt));
  if (S.sort === 'old') items = items.reverse();

  const when = (d) => {
    const now = Date.now(), DAY = 864e5;
    const p = new Date(new Date().getFullYear(), new Date().getMonth(), new Date().getDate()).getTime();
    return d >= p ? 'Сегодня' : d >= p - DAY ? 'Вчера' : 'Ранее';
  };
  const t = (r) => r.date || new Date(r.createdAt).getTime();

  let h = '';
  if (rec.running) h += '<div class="grp">Сейчас</div><button class="item live ' + (V.k === 'rec' ? 'on' : '') + '" data-act="return-rec"><b>Идёт запись</b><span id="liveT">' + fmtDur(currentElapsed() / 1000) + '</span></button>';
  let last = '';
  items.forEach((r) => {
    const g = when(t(r));
    if (g !== last) { h += '<div class="grp">' + g + '</div>'; last = g; }
    h += '<button class="item ' + (V.k === 'det' && V.id === r.id ? 'on' : '') + '" data-act="open" data-id="' + r.id + '"><b>' + esc(r.title) + '</b><span>' + fmtDur(r.duration) + ' · ' + srcName(r.src || 'mic') + '</span></button>';
  });
  if (!items.length) h += '<div class="empty">' + (q ? 'Ничего не найдено' : 'Записей пока нет. Нажмите «Новая запись».') + '</div>';
  $('#list').innerHTML = h;
}

function banners() {
  let h = '';
  if (S.demo.offline) h += '<div class="banner">' + svg('wifiOff', 16) + '<span>Нет подключения — текст сохранится на устройстве</span></div>';
  if (S.draft && !rec.running && S.mode === 'idle') h += '<div class="banner">' + svg('alert', 16) + '<span>Незавершённая запись (' + fmtDur((S.draft.elapsed || 0) / 1000) + ')</span><span class="sp"></span><button data-act="restore-draft">Восстановить</button><button class="b-x" data-act="discard-draft">' + svg('close', 14) + '</button></div>';
  if (rec.running && S.mode === 'idle') h += '<div class="banner">' + svg('mic', 16) + '<span>Идёт запись · <b id="recBannerTime">' + fmtDur(currentElapsed() / 1000) + '</b></span><span class="sp"></span><button data-act="return-rec">Вернуться</button></div>';
  return h;
}

function srcSeg() {
  return '<div class="seg" role="group" aria-label="Источник звука"><button data-act="source" data-v="mic" class="' + (S.settings.source === 'mic' ? 'on' : '') + '">' + svg('mic', 16) + 'Микрофон</button><button data-act="source" data-v="out" class="' + (S.settings.source === 'out' ? 'on' : '') + '">' + svg('echo', 16) + 'Звук из динамиков</button></div>';
}

function idleView() {
  const last = S.records[0];
  let lastRow = '';
  if (S.hasOwn && last) {
    lastRow = '<button class="last-row" data-act="open" data-id="' + last.id + '">' +
      '<span class="lr-ic">' + svg('echo', 16) + '</span>' +
      '<span class="lr-main"><span class="lr-title">' + esc(last.title) + '</span>' +
      '<span class="lr-meta">' + fmtDate(last.createdAt) + ' · ' + fmtDur(last.duration) + '</span></span>' +
      '<span class="chev">›</span></button>';
  }
  return '<div class="pane"><div class="col">' +
    '<div class="hero"><div><h1>Что запишем?</h1><p class="sub">' +
      (S.settings.source === 'mic' ? 'Говорите — расшифровка появится сразу.' : 'Включите видео, лекцию или звонок — ECHOES запишет то, что звучит из динамиков.') +
      '</p></div>' + srcSeg() +
    '<button class="mic" data-act="start" aria-label="Начать запись">' + svg('mic', 40) + '</button>' +
    '<p class="note">' + (S.settings.source === 'mic' ? 'Запись идёт с микрофона.' : 'Браузер попросит выбрать вкладку или экран. Отметьте «Поделиться звуком» — иначе звука не будет.') + '</p></div>' +
    lastRow + '</div></div>';
}

function recView() {
  return '<div class="pane ' + (rec.paused ? 'paused' : '') + '"><div class="col">' +
    '<div class="rtop"><div><div class="time" id="tm">' + fmtDur(currentElapsed() / 1000) + '</div>' +
    '<div class="st"><i></i><span id="stt">' + (rec.paused ? 'Пауза' : 'Запись') + '</span></div></div>' +
    '<div class="badge">' + svg(rec.src === 'out' ? 'echo' : 'mic', 14) + srcName(rec.src) + (rec.sim ? ' · демо' : '') + '</div></div>' +
    '<div class="viz"><svg id="vizSvg" viewBox="0 0 390 150" preserveAspectRatio="none" aria-hidden="true"></svg></div>' +
    (sttConfigured() ? '<div class="hint">' + svg('cloud', 13) + 'Текст примерный. После сохранения расшифруем облачной моделью.</div>' : '') +
    '<div class="rec-textzone" id="recTextzone">' +
      '<div class="rec-preview" id="trScroll"><div id="trText"></div></div>' +
      '<div class="tr-empty" id="trEmpty"><div class="listen-pulse"><i></i><i></i><i></i><i></i></div><b>Слушаем…</b><span>Говорите — текст будет собираться здесь</span></div>' +
      '<button class="preview-more" data-act="open-full-text" id="fullBtn" style="display:none">Весь текст ' + svg('right', 14) + '</button>' +
    '</div>' +
    '<div class="err-box" id="trErr"></div>' +
    '<div class="dock"><button class="btn" data-act="pause">' + svg(rec.paused ? 'play' : 'pause', 16) + (rec.paused ? 'Продолжить' : 'Пауза') + '</button><button class="btn pri" data-act="stop">' + svg('stop', 15) + 'Завершить</button></div>' +
    '</div></div>';
}

function main() {
  const m = $('#main');
  stopViz();
  if (V.k === 'det' && !findRecord(V.id)) V = { k: 'idle', id: null };
  let h = banners();
  if (V.k === 'rec' && rec.running) h += recView();
  else if (V.k === 'det') h += detView(findRecord(V.id));
  else if (V.k === 'trash') h += trashView();
  else if (V.k === 'set') h += setView();
  else h += idleView();
  m.innerHTML = h;
  if (V.k === 'rec' && rec.running) { initViz(); trUpdate(); updateRecStatus(); startViz(); }
}

function updateRecStatus() {
  const st = $('#stt'); if (!st) return;
  if (rec.paused) st.textContent = 'Пауза';
  else if (S.demo.offline) st.textContent = 'Нет подключения';
  else if (S.demo.asrError) st.textContent = 'Ошибка распознавания';
  else st.textContent = 'Запись';
  const err = $('#trErr'); if (!err) return;
  if (S.demo.offline && !rec.paused) {
    err.innerHTML = '<div class="eb-top">' + svg('wifiOff', 16) + 'Нет подключения</div><p>Запись продолжается. Текст восстановится, когда связь вернётся.</p>';
    err.classList.add('show');
  } else if (S.demo.asrError && !rec.paused) {
    err.innerHTML = '<div class="eb-top">' + svg('alert', 16) + 'Не удалось распознать</div><p>Запись продолжается — текст не потеряется. Попробуйте ещё раз.</p><button data-act="retry-asr">Повторить</button>';
    err.classList.add('show');
  } else err.classList.remove('show');
}

/* ---------- recording engine ---------- */
function currentElapsed() {
  if (!rec.running) return rec.elapsed;
  return rec.paused ? rec.base : rec.base + (Date.now() - rec.started);
}

function trUpdate() {
  const e = $('#trText'); if (!e || !rec) return;
  const has = !!(rec.text || rec.int);
  const empty = $('#trEmpty'); if (empty) empty.style.display = has ? 'none' : '';
  const full = $('#fullBtn'); if (full) full.style.display = has ? '' : 'none';
  e.innerHTML = esc(rec.text) + (rec.int ? '<span class="interim"> ' + esc(rec.int) + '</span>' : '');
  const sc = $('#trScroll'); if (sc && rec.stick) sc.scrollTop = sc.scrollHeight;
}

function simWord() {
  if (!phW.length) {
    const para = LIVE_SCRIPT[phI++ % LIVE_SCRIPT.length];
    phW = para.split(/\s+/);
  }
  return phW.shift();
}

function simTick() {
  if (!rec.running || rec.paused || S.demo.offline || S.demo.asrError) return;
  if (!S.settings.liveText || S.demo.noModel) return;
  if (rec.real) return;
  const w = simWord();
  if (!w) return;
  rec.text += (rec.text ? ' ' : '') + w;
  trUpdate();
}

function tickTimer() {
  if (!rec.running) return;
  rec.elapsed = currentElapsed();
  const tm = $('#tm'); if (tm) tm.textContent = fmtDur(rec.elapsed / 1000);
  const liveT = $('#liveT'); if (liveT) liveT.textContent = fmtDur(rec.elapsed / 1000);
  const bt = $('#recBannerTime'); if (bt) bt.textContent = fmtDur(rec.elapsed / 1000);
  if (Date.now() - rec.savedAt > 2500) saveDraft();
}

function saveDraft() {
  if (!rec.running || rec.elapsed < 1000) return;
  rec.savedAt = Date.now();
  if (!rec.text.trim()) return;
  S.draft = { text: rec.text, elapsed: Math.round(rec.elapsed), at: Date.now() };
  LS.set('echoes.desktop.draft', S.draft);
}

function analyserLevel() {
  if (!rec.an) return 0;
  const d = new Uint8Array(rec.an.frequencyBinCount);
  rec.an.getByteFrequencyData(d);
  let s = 0; for (let i = 0; i < d.length; i++) s += d[i];
  return s / d.length / 255;
}

async function startRecording() {
  if (rec.running) { view('rec'); return; }
  if (S.demo.micDenied) { openMicSheet(); return; }
  if (!S.settings.audioAsked) { openAudioAsk(); return; }

  rec.text = ''; rec.int = ''; rec.stick = true; phI = 0; phW = [];
  rec.base = 0; rec.elapsed = 0; rec.paused = false; rec.ended = false;
  rec.real = false; rec.sim = false; rec.stream = null; rec.an = null; rec.ctx = null; rec.sr = null;

  // real audio source: microphone or system sound (loopback)
  const src = S.settings.source;
  rec.src = src;
  try {
    const stream = src === 'mic'
      ? await navigator.mediaDevices.getUserMedia({ audio: true })
      : await navigator.mediaDevices.getDisplayMedia({ audio: true, video: true });
    if (!stream.getAudioTracks().length) { stream.getTracks().forEach((t) => t.stop()); rec.sim = true; toast('Звук не передаётся — включите «Поделиться звуком». Запущен демо-режим'); }
    else rec.stream = stream;
  } catch (e) {
    rec.sim = true;
    toast(src === 'mic' ? 'Нет доступа к микрофону — запущен демо-режим' : 'Захват экрана отменён — запущен демо-режим');
  }

  if (rec.stream) {
    try {
      rec.ctx = new AudioContext();
      rec.an = rec.ctx.createAnalyser();
      rec.an.fftSize = 256;
      rec.ctx.createMediaStreamSource(rec.stream).connect(rec.an);
      VIZ.external = rec.an;
      rec.stream.getTracks().forEach((t) => { t.onended = () => { if (rec.running && !rec.ended) stop(); }; });
    } catch (e) { rec.sim = true; }
  }

  // real speech recognition for microphone
  const SR = window.SpeechRecognition || window.webkitSpeechRecognition;
  if (rec.stream && src === 'mic' && SR && S.settings.lang !== 'auto') {
    try {
      const s = new SR();
      s.lang = S.settings.lang === 'ru' ? 'ru-RU' : S.settings.lang === 'en' ? 'en-US' : S.settings.lang;
      s.continuous = true; s.interimResults = true;
      s.onresult = (ev) => {
        if (!rec.running || rec.paused) return;
        let f = '', i = '';
        for (let k = ev.resultIndex; k < ev.results.length; k++) { const r = ev.results[k]; (r.isFinal ? f += r[0].transcript + ' ' : i += r[0].transcript); }
        rec.text += f; rec.int = i.trim(); trUpdate();
      };
      s.onend = () => { if (rec.running && !rec.ended && !rec.paused) { try { s.start(); } catch (e) {} } };
      s.start();
      rec.sr = s; rec.real = true;
    } catch (e) {}
  }

  rec.running = true;
  rec.started = Date.now();
  rec.savedAt = Date.now();
  clearInterval(rec.wordId); clearInterval(rec.timerId);
  rec.wordId = setInterval(simTick, 260);
  rec.timerId = setInterval(tickTimer, 200);
  rec.levelId = setInterval(() => { if (rec.an && !rec.paused && VIZ.external) VIZ.target = Math.min(1, analyserLevel() * 1.7); }, 110);
  S.mode = 'rec';
  view('rec');
}

function pauseRec() {
  if (!rec.running) return;
  rec.base = currentElapsed(); rec.elapsed = rec.base;
  rec.paused = true;
  if (rec.sr) { try { rec.sr.stop(); } catch (e) {} }
  S.mode = 'pause';
  render();
}
function resumeRec() {
  if (!rec.running) return;
  rec.paused = false; rec.started = Date.now();
  if (rec.sr) { try { rec.sr.start(); } catch (e) {} }
  S.mode = 'rec';
  render();
}

function stop() {
  if (!rec.running) return;
  rec.ended = true;
  rec.elapsed = currentElapsed();
  rec.running = false;
  rec.paused = true;
  clearInterval(rec.wordId); clearInterval(rec.timerId); clearInterval(rec.levelId);
  rec.wordId = rec.timerId = rec.levelId = null;
  if (!S.settings.liveText || S.demo.noModel) rec.text = LIVE_SCRIPT.slice(0, 2).join(' ');
  if (rec.sr) { try { rec.sr.stop(); } catch (e) {} rec.sr = null; }
  if (rec.stream) rec.stream.getTracks().forEach((t) => t.stop());
  if (rec.ctx) { try { rec.ctx.close(); } catch (e) {} }
  VIZ.external = null;
  S.mode = 'finish';
  render();
  openFinishSheet();
}

function minimizeRecording() {
  if (!rec.running) { S.mode = 'idle'; view('idle'); return; }
  S.mode = 'idle';
  view('idle');
  toast('Запись продолжается');
}
function returnToRecording() {
  if (!rec.running) { view('idle'); return; }
  S.mode = rec.paused ? 'pause' : 'rec';
  view('rec');
}

/* ---------- finish sheet ---------- */
function openFinishSheet() {
  const text = rec.text.trim();
  const w = wordCount(text);
  const time = new Date().toLocaleTimeString('ru-RU', { hour: '2-digit', minute: '2-digit' });
  openModal(
    '<div class="sheet-head"><div class="st">Запись завершена</div><button class="x" data-act="sheet-close">' + svg('close', 18) + '</button></div>' +
    '<div class="sheet-meta">' +
      '<div class="m"><b>' + fmtDur(rec.elapsed / 1000) + '</b><span>длительность</span></div>' +
      '<div class="m"><b>' + w + '</b><span>' + plural(w, 'слово', 'слова', 'слов') + '</span></div>' +
      '<div class="m"><b>' + time + '</b><span>создано</span></div>' +
    '</div>' +
    (text ? '<div class="preview-box">' + esc(text) + '</div>' : '<div class="preview-box">Текст пока не распознан. Запись можно продолжить — ничего не потеряется.</div>') +
    '<button class="btn pri" data-act="save">Сохранить</button>' +
    '<button class="btn ghost" data-act="resume">Продолжить запись</button>' +
    '<button class="btn ghost" data-act="overwrite">Перезаписать</button>' +
    '<button class="link danger" data-act="discard">Удалить запись</button>'
  );
}

function autoTitle(text) {
  let t = String(text).replace(/\s+/g, ' ').trim();
  const opener = /^(так|итак|ну|вот|значит|короче|окей|ладно|поехали|записываю|записал|пишу|тест|проверка)[,.\s!—–-]+/i;
  let guard = 0;
  while (opener.test(t) && guard++ < 4) t = t.replace(opener, '');
  const all = t.split(' ');
  let title = all.slice(0, 7).join(' ').replace(/[,.;:!?—–-]+$/, '');
  title = title.charAt(0).toUpperCase() + title.slice(1);
  return title + (all.length > 7 ? '…' : '');
}

function saveRecording() {
  const text = rec.text.replace(/\s+/g, ' ').trim();
  if (!text) { closeModal(); S.mode = 'idle'; render(); toast('Пустая запись не сохранена'); return; }
  const stt = S.settings.sttMode === 'api' ? S.aiStt[0] : null;
  const item = {
    id: 'r' + Date.now(),
    title: S.settings.autoTitle ? autoTitle(text) : 'Запись ' + fmtDate(new Date().toISOString()),
    createdAt: new Date().toISOString(),
    duration: Math.max(1, Math.round(rec.elapsed / 1000)),
    audio: S.settings.saveAudio,
    src: rec.src,
    text: text,
    status: 'FINAL',
    engine: stt ? 'Облако · ' + stt.name : 'GigaAM · локально',
    revision: 2,
    summary: null, highlights: null
  };
  S.records.unshift(item);
  persistRecords();
  S.hasOwn = true; LS.set('echoes.desktop.hasOwn', true);
  LS.del('echoes.desktop.draft'); S.draft = null;
  closeModal();
  S.mode = 'idle';
  view('det', item.id);
  toast(stt ? 'Сохранено · расшифровано облаком' : 'Сохранено · GigaAM');
}

function discardRecording() {
  const text = rec.text.replace(/\s+/g, ' ').trim();
  const go = () => {
    if (text) {
      moveToTrash({
        id: 'd' + Date.now(),
        title: S.settings.autoTitle ? autoTitle(text) : 'Запись ' + fmtDate(new Date().toISOString()),
        createdAt: new Date().toISOString(),
        duration: Math.max(1, Math.round(rec.elapsed / 1000)),
        audio: S.settings.saveAudio,
        src: rec.src,
        text: text, summary: null, highlights: null
      });
    }
    LS.del('echoes.desktop.draft'); S.draft = null;
    closeModal(); S.mode = 'idle';
    view('idle');
    toast(text ? 'Запись в корзине' : 'Запись удалена');
  };
  if (rec.elapsed / 1000 > 0) {
    askConfirm({ title: 'Удалить запись?', text: 'Запись и её текст переместятся в корзину. Восстановить можно 14 дней.', ok: 'В корзину', cb: go });
  } else go();
}

function overwriteRecording() {
  const go = () => { closeModal(); S.mode = 'idle'; startRecording(); };
  if (rec.elapsed > 5000) askConfirm({ title: 'Начать заново?', text: 'Текущая запись и её текст будут удалены.', ok: 'Перезаписать', cb: go });
  else go();
}

function resumeFromFinish() {
  if (!rec.text.trim() && !rec.elapsed) { closeModal(); startRecording(); return; }
  rec.real = false; rec.sim = true; // stream was released on stop — continue in demo mode
  rec.running = true;
  rec.paused = false;
  rec.started = Date.now();
  rec.base = rec.elapsed;
  rec.savedAt = Date.now();
  clearInterval(rec.wordId); clearInterval(rec.timerId);
  rec.wordId = setInterval(simTick, 260);
  rec.timerId = setInterval(tickTimer, 200);
  rec.levelId = setInterval(() => { if (rec.an && !rec.paused && VIZ.external) VIZ.target = Math.min(1, analyserLevel() * 1.7); }, 110);
  S.mode = 'rec';
  closeModal();
  view('rec');
}

/* ---------- recording menu / full text ---------- */
function openRecMenu() {
  openModal(
    '<div class="sheet-head"><div class="st">Запись ' + fmtDur(currentElapsed() / 1000) + '</div><button class="x" data-act="sheet-close">' + svg('close', 18) + '</button></div>' +
    '<div style="margin-top:10px">' +
      '<button class="rowbtn" data-act="minimize">' + svg('back', 17) + 'Свернуть<span class="val">в фон</span></button>' +
      '<button class="rowbtn danger" data-act="discard">' + svg('trash', 17) + 'Удалить запись</button>' +
    '</div>'
  );
}
function openFullTextSheet() {
  const text = (rec.text + ' ' + rec.int).replace(/\s+/g, ' ').trim();
  openModal(
    '<div class="sheet-head"><div class="st">Транскрибация</div><button class="x" data-act="sheet-close">' + svg('close', 18) + '</button></div>' +
    (text ? '<div class="fulltext-sheet">' + esc(text) + '</div><button class="btn ghost" data-act="copy-full-text">Скопировать текст</button>' : '<div class="sheet-sub">Текст пока не распознан.</div>')
  );
}

/* ---------- audio ask / mic sheet ---------- */
function openAudioAsk() {
  openModal(
    '<div class="sheet-head"><div class="st">Что сохранять?</div><button class="x" data-act="sheet-close">' + svg('close', 18) + '</button></div>' +
    '<div class="sheet-sub">Аудио нужно для плеера и повторного прослушивания. Поменять можно в настройках в любой момент.</div>' +
    '<button class="btn pri" data-act="audio-choice" data-v="1" style="margin-top:16px">Текст + аудио</button>' +
    '<button class="btn ghost" data-act="audio-choice" data-v="0">Только текст</button>'
  );
}
function openMicSheet() {
  openModal(
    '<div class="sheet-head"><div class="st">Нужен доступ к микрофону</div><button class="x" data-act="sheet-close">' + svg('close', 18) + '</button></div>' +
    '<div class="sheet-sub">ECHOES включает микрофон только по нажатию кнопки. Аудио остаётся на устройстве, пока вы сами им не поделитесь.</div>' +
    '<button class="btn pri" data-act="grant-mic">Разрешить доступ</button>' +
    '<button class="link" data-act="sheet-close">Не сейчас</button>'
  );
}

/* ---------- history / detail ---------- */
function statusInfo(r) {
  if (!r) return { label: '', short: '', cls: '' };
  if (r.status === 'DRAFT_ONLY' || r.status === 'DRAFT') return { label: 'Черновик', short: 'Черновик', cls: 'draft' };
  return { label: 'Готово', short: 'Готово', cls: 'ok' };
}

function detView(r) {
  const w = wordCount(r.text);
  const playing = S.audio.playing && S.audio.id === r.id;
  const st = statusInfo(r);
  return '<div class="pane"><div class="col">' +
    '<div class="d-title"><span>' + esc(r.title) + '</span><button class="edit" data-act="rename" data-id="' + r.id + '" aria-label="Переименовать">' + svg('pencil', 16) + '</button></div>' +
    '<div class="meta-row"><span>' + fmtDate(r.createdAt) + '</span><span class="sep">·</span><span>' + fmtDur(r.duration) + '</span>' +
      '<span class="sep">·</span><span>' + w + ' ' + plural(w, 'слово', 'слова', 'слов') + '</span>' +
      '<span class="sep">·</span><span>' + srcName(r.src || 'mic') + '</span>' +
      (r.audio ? '<span class="sep">·</span><span>аудио</span>' : '') + '</div>' +
    '<div class="status-line"><span class="s-chip ' + st.cls + '">' + st.label + '</span><span class="s-note">' + esc(r.engine || '') + '</span></div>' +
    (r.audio ? '<div class="player"><button class="play" data-act="play" aria-label="Воспроизвести">' + svg(playing ? 'pause' : 'play', 16) + '</button>' +
      '<div class="track" data-act="seek"><div class="fill" id="audioFill" style="width:' + (S.audio.id === r.id ? (r.duration ? S.audio.t / r.duration * 100 : 0) : 0) + '%"></div><div class="knob" id="audioKnob" style="left:' + (S.audio.id === r.id ? (r.duration ? S.audio.t / r.duration * 100 : 0) : 0) + '%"></div></div>' +
      '<div class="ptime"><span id="audioCur">' + fmtDur(S.audio.id === r.id ? S.audio.t : 0) + '</span> / ' + fmtDur(r.duration) + '</div></div>' : '') +
    '<div class="actions">' +
      '<button class="act" data-act="copy" data-id="' + r.id + '">' + svg('copy', 19) + '<span>Копировать</span></button>' +
      '<button class="act" data-act="share" data-id="' + r.id + '">' + svg('share', 19) + '<span>Поделиться</span></button>' +
      '<button class="act" data-act="export" data-id="' + r.id + '">' + svg('download', 19) + '<span>Экспорт</span></button>' +
    '</div>' +
    aiHTML(r) +
    '<div class="sec-head"><span>Транскрибация</span><span class="cnt">' + w + ' ' + plural(w, 'слово', 'слова', 'слов') + '</span></div>' +
    '<div class="full-text">' + esc(r.text) + '</div>' +
    '</div></div>';
}

function openMoreSheet(id) {
  const r = findRecord(id); if (!r) return;
  openModal(
    '<div class="sheet-head"><div class="st" style="font-size:14.5px;line-height:1.3">' + esc(r.title) + '</div><button class="x" data-act="sheet-close">' + svg('close', 18) + '</button></div>' +
    '<div class="sheet-sub">' + fmtDate(r.createdAt) + ' · ' + fmtDur(r.duration) + '</div>' +
    '<div style="margin-top:12px">' +
      '<button class="rowbtn" data-act="rename" data-id="' + id + '">' + svg('pencil', 17) + 'Переименовать</button>' +
      '<button class="rowbtn" data-act="copy" data-id="' + id + '">' + svg('copy', 17) + 'Копировать текст</button>' +
      '<button class="rowbtn" data-act="share" data-id="' + id + '">' + svg('share', 17) + 'Поделиться</button>' +
      '<button class="rowbtn" data-act="export" data-id="' + id + '">' + svg('download', 17) + 'Экспорт</button>' +
      '<button class="rowbtn danger" data-act="delete" data-id="' + id + '">' + svg('trash', 17) + 'Удалить запись</button>' +
    '</div>'
  );
}

function openRename(id) {
  const r = findRecord(id); if (!r) return;
  openModal(
    '<div class="sheet-head"><div class="st">Название записи</div><button class="x" data-act="sheet-close">' + svg('close', 18) + '</button></div>' +
    '<input class="field" id="renameInput" value="' + esc(r.title) + '" maxlength="80" style="margin-top:14px">' +
    '<button class="btn pri" data-act="rename-save" data-id="' + id + '">Сохранить</button>'
  );
  setTimeout(() => { const i = $('#renameInput'); if (i) { i.focus(); i.select(); } }, 120);
}

function deleteRecord(id) {
  const r = findRecord(id);
  if (r) moveToTrash(r);
  S.records = S.records.filter((x) => x.id !== id);
  persistRecords();
  if (V.id === id) view('idle');
  else render();
  toast(r ? 'Запись в корзине' : 'Запись удалена');
}

/* ---------- trash ---------- */
function daysLeft(t) { return Math.max(1, Math.ceil((t.deletedAt + TRASH_TTL - Date.now()) / 86400000)); }

function trashView() {
  purgeTrash();
  if (!S.trash.length) {
    return '<div class="pane"><div class="col"><h1>Корзина</h1><p class="sub">Удалённые записи хранятся 14 дней.</p><div class="empty" style="margin-top:40px">' + svg('trash', 26) + '<p>Сюда попадают удалённые записи. Их можно восстановить в течение 14 дней.</p></div></div></div>';
  }
  return '<div class="pane"><div class="col"><h1>Корзина</h1><p class="sub">Удалённые записи хранятся 14 дней.</p>' +
    S.trash.map((t) => {
      const left = daysLeft(t);
      return '<div class="trow"><div><b>' + esc(t.title) + '</b><span>Удалится через ' + left + ' ' + plural(left, 'день', 'дня', 'дней') + '</span></div>' +
        '<button class="btn" data-act="restore" data-id="' + t.id + '">Восстановить</button>' +
        '<button class="btn dng" data-act="purge" data-id="' + t.id + '" aria-label="Удалить навсегда">' + svg('close', 15) + '</button></div>';
    }).join('') + '</div></div>';
}

/* ---------- audio player ---------- */
function toggleAudio() {
  const r = currentDetail(); if (!r) return;
  if (S.audio.id !== r.id) { S.audio.id = r.id; S.audio.t = 0; }
  S.audio.playing = !S.audio.playing;
  clearInterval(S.audio.timer);
  if (S.audio.playing) S.audio.timer = setInterval(audioTick, 250);
  render();
}
function audioTick() {
  const r = currentDetail(); if (!r) { stopAudio(true); return; }
  S.audio.t = Math.min(r.duration, S.audio.t + 0.25);
  updateAudioUI(r);
  if (S.audio.t >= r.duration) { stopAudio(false); render(); }
}
function updateAudioUI(r) {
  const pct = r.duration ? (S.audio.t / r.duration) * 100 : 0;
  const f = $('#audioFill'), k = $('#audioKnob'), c = $('#audioCur');
  if (f) f.style.width = pct + '%';
  if (k) k.style.left = pct + '%';
  if (c) c.textContent = fmtDur(S.audio.t);
}
function stopAudio(reset) {
  clearInterval(S.audio.timer);
  S.audio.timer = null;
  S.audio.playing = false;
  if (reset !== false) { S.audio.t = 0; S.audio.id = null; }
}

/* ---------- AI (summary / highlights) ---------- */
function aiHTML(r) {
  let out = '<div class="ai">';
  if (r.status === 'DRAFT_ONLY') out += '<div class="ai-warn">Текст не проверен — возможны неточности</div>';
  out += '<div class="ai-row">' +
    '<button class="ai-btn" data-act="ai" data-kind="summary" data-id="' + r.id + '">' + svg('sparkles', 17) + '<span>Саммари</span></button>' +
    '<button class="ai-btn" data-act="ai" data-kind="highlights" data-id="' + r.id + '">' + svg('list', 17) + '<span>Главное</span></button>' +
    '</div></div>';
  return out;
}

function aiPrompt(kind, text) {
  return (kind === 'summary'
    ? 'Сделай краткое саммари этой транскрибации. Сохрани основной смысл и факты, не добавляй ничего от себя.'
    : 'Выдели главное из этой транскрибации: ключевые мысли и задачи. Не добавляй факты, которых нет в тексте.') +
    '\n\nТранскрибация:\n' + text;
}

function openAiHandoff(kind, r) {
  copyText(aiPrompt(kind, r.text));
  openModal(
    '<div class="sheet-head"><div class="st">Куда отправить?</div><button class="x" data-act="sheet-close">' + svg('close', 18) + '</button></div>' +
    '<div class="sheet-sub">Промпт и транскрибация скопированы в буфер. Если приложение не вставит текст само, вставьте его в чат.</div>' +
    '<div style="margin-top:12px">' +
      '<button class="rowbtn" data-act="ai-open-app">' + svg('globe', 18) + 'Claude</button>' +
      '<button class="rowbtn" data-act="ai-open-app">' + svg('globe', 18) + 'ChatGPT</button>' +
      '<button class="rowbtn" data-act="ai-open-app">' + svg('globe', 18) + 'Qwen</button>' +
      '<button class="rowbtn" data-act="ai-open-app">' + svg('share', 18) + 'Другое приложение</button>' +
    '</div>' +
    '<button class="link" data-act="sheet-close">Закрыть</button>'
  );
}

let aiResultState = null;
function runAI(kind, id) {
  const r = findRecord(id); if (!r) return;
  if (!aiConfigured()) { openAiHandoff(kind, r); return; }
  aiResultState = { kind: kind, id: r.id, text: null, loading: true, error: false };
  renderAiResult();
  setTimeout(() => {
    if (!aiResultState || aiResultState.id !== r.id || aiResultState.kind !== kind) return;
    if (!$('#ov').classList.contains('on')) return;
    if (S.demo.offline || S.demo.aiError) { aiResultState.loading = false; aiResultState.error = true; renderAiResult(); return; }
    aiResultState.loading = false;
    aiResultState.text = kind === 'summary' ? summarize(r.text) : aiText({ highlights: extractHighlights(r.text) }, 'highlights');
    renderAiResult();
  }, 1200);
}
function renderAiResult() {
  const st = aiResultState; if (!st) return;
  const title = st.kind === 'summary' ? 'Саммари' : 'Главное';
  let body;
  if (st.loading) body = '<div class="skel"><div class="cap">' + svg('sparkles', 14) + 'Считаем…</div><div class="line"></div><div class="line"></div><div class="line"></div></div>';
  else if (st.error) body = '<div class="ai-err"><b>Не удалось обработать</b><span>Похоже, пропало соединение. Текст записи не пострадал — попробуйте ещё раз.</span></div>';
  else body = '<div class="fulltext-sheet">' + esc(st.text) + '</div>';
  openModal(
    '<div class="sheet-head"><div class="st">' + title + '</div><button class="x" data-act="sheet-close">' + svg('close', 18) + '</button></div>' +
    body +
    (st.loading ? '' : '<button class="btn ghost" data-act="ai-copy-result">Скопировать ответ</button><button class="btn ghost" data-act="ai-retry">Повторить</button>') +
    '<button class="link" data-act="ai-handoff">Открыть в AI-приложении</button>'
  );
}

const STOPWORDS = new Set(('и в во не что он на я с со как а то все она так его но да ты к у же вы за бы по только ее мне было вот от меня еще нет о из ему теперь когда даже ну ли если уже или ни быть был него до вас нибудь опять уж вам ведь там потом себя ничего ей может они тут где есть надо ней для мы тебя их чем была сам чтоб без будто чего разве тоже себе под будет ж тогда кто этот того потому этого какой совсем ним здесь этом один почти мой тем чтобы нее сейчас были куда зачем всех никогда можно при наконец два об другой хоть после над больше тот через эти нас про всего них какая много три эту моя впрочем хорошо своей эту перед иногда лучше чуть том нельзя такой им более всегда конечно всю между').split(' '));
function sentences(t) { return String(t).replace(/\s+/g, ' ').split(/(?<=[.!?…])\s+/).filter((s) => s.trim().length > 0); }
function summarize(text) {
  const sents = sentences(text);
  if (sents.length <= 2) return sents.join(' ');
  const freq = {};
  sents.forEach((s) => {
    s.toLowerCase().replace(/[^а-яёa-z\s]/gi, ' ').split(/\s+/).forEach((w) => { if (w.length > 3 && !STOPWORDS.has(w)) freq[w] = (freq[w] || 0) + 1; });
  });
  const scored = sents.map((s, i) => {
    const ws = s.toLowerCase().replace(/[^а-яёa-z\s]/gi, ' ').split(/\s+/).filter((w) => w.length > 3 && !STOPWORDS.has(w));
    const base = ws.reduce((a, w) => a + (freq[w] || 0), 0) / Math.max(1, ws.length);
    const pos = i === 0 ? 1.3 : (i === sents.length - 1 ? 1.1 : 1);
    return { s: s, score: base * pos, i: i };
  });
  return scored.slice().sort((a, b) => b.score - a.score).slice(0, 3).sort((a, b) => a.i - b.i).map((x) => x.s).join(' ');
}
function extractHighlights(text) {
  const sents = sentences(text);
  const points = [], tasks = [];
  sents.forEach((raw) => {
    let s = raw.replace(/^(так|итак|ну|вот|значит|короче|окей|ладно|дальше|продолжаем|отдельно|и последнее)[,.\s]+/i, '').trim();
    if (s.length < 16) return;
    const isTask = /(нужно|надо|следует|не забыть|подготов|провер|отправ|сделать|назнач|соглас|дедлайн|до (понедельника|вторника|среды|четверга|пятницы|конца)|обещал|планиру)/i.test(s);
    (isTask ? tasks : points).push(s);
  });
  const dedupe = (arr) => {
    const seen = new Set();
    return arr.filter((s) => { const k = s.toLowerCase().slice(0, 28); if (seen.has(k)) return false; seen.add(k); return true; });
  };
  let p = dedupe(points).slice(0, 6);
  if (!p.length) p = dedupe(sents).slice(0, 3);
  return { points: p, tasks: dedupe(tasks).slice(0, 4) };
}
function aiText(r, kind) {
  if (kind === 'summary') return r.summary || '';
  const h = r.highlights || { points: [], tasks: [] };
  let out = (h.points || []).map((p) => '• ' + p).join('\n');
  if (h.tasks && h.tasks.length) out += '\n\nЗадачи и договорённости:\n' + h.tasks.map((t) => '☐ ' + t).join('\n');
  return out;
}

/* ---------- export ---------- */
function openExportSheet(id) {
  const r = findRecord(id); if (!r) return;
  S.exportId = id;
  openModal(
    '<div class="sheet-head"><div class="st">Экспорт</div><button class="x" data-act="sheet-close">' + svg('close', 18) + '</button></div>' +
    '<div class="sheet-sub">Выберите формат — файл сразу сохранится.</div>' +
    '<div class="export-list">' +
      '<button class="export-row" data-act="export-fmt" data-v="txt">' + svg('doc', 20) + '<span class="ex-main"><b>Обычный текст</b><small>TXT</small></span>' + svg('right', 16) + '</button>' +
      '<button class="export-row" data-act="export-fmt" data-v="md">' + svg('doc', 20) + '<span class="ex-main"><b>Markdown</b><small>MD</small></span>' + svg('right', 16) + '</button>' +
      '<button class="export-row" data-act="export-fmt" data-v="docx">' + svg('doc', 20) + '<span class="ex-main"><b>Word</b><small>DOCX</small></span>' + svg('right', 16) + '</button>' +
    '</div>'
  );
}

const TRANSLIT = { 'а': 'a', 'б': 'b', 'в': 'v', 'г': 'g', 'д': 'd', 'е': 'e', 'ё': 'e', 'ж': 'zh', 'з': 'z', 'и': 'i', 'й': 'y', 'к': 'k', 'л': 'l', 'м': 'm', 'н': 'n', 'о': 'o', 'п': 'p', 'р': 'r', 'с': 's', 'т': 't', 'у': 'u', 'ф': 'f', 'х': 'h', 'ц': 'ts', 'ч': 'ch', 'ш': 'sh', 'щ': 'sch', 'ъ': '', 'ы': 'y', 'ь': '', 'э': 'e', 'ю': 'yu', 'я': 'ya' };
function slug(t) {
  return String(t).toLowerCase().split('').map((ch) => TRANSLIT[ch] !== undefined ? TRANSLIT[ch] : ch).join('')
    .replace(/[^a-z0-9]+/g, '-').replace(/^-+|-+$/g, '').slice(0, 50) || 'echoes';
}
function buildExport(r, fmt) {
  const dateStr = fmtDate(r.createdAt, true);
  const name = slug(r.title) + '.' + fmt;
  if (fmt === 'txt') return { name, blob: new Blob([r.title + '\n\n' + dateStr + ' · ' + fmtDur(r.duration) + '\n\n' + r.text + '\n'], { type: 'text/plain;charset=utf-8' }) };
  if (fmt === 'md') return { name, blob: new Blob(['# ' + r.title + '\n\n**Дата:** ' + dateStr + '  \n**Длительность:** ' + fmtDur(r.duration) + '\n\n---\n\n' + r.text + '\n'], { type: 'text/markdown;charset=utf-8' }) };
  return { name, blob: new Blob([docxBytes(r)], { type: 'application/vnd.openxmlformats-officedocument.wordprocessingml.document' }) };
}
async function exportFormat(fmt) {
  const r = findRecord(S.exportId) || currentDetail();
  if (!r) return;
  const out = buildExport(r, fmt);
  const file = new File([out.blob], out.name, { type: out.blob.type });
  if (navigator.canShare && navigator.canShare({ files: [file] })) {
    try { await navigator.share({ files: [file], title: out.name }); closeModal(); return; } catch (e) { if (e && e.name === 'AbortError') return; }
  }
  const url = URL.createObjectURL(out.blob);
  const a = document.createElement('a');
  a.href = url; a.download = out.name; a.rel = 'noopener';
  document.body.appendChild(a); a.click(); a.remove();
  setTimeout(() => URL.revokeObjectURL(url), 4000);
  closeModal();
  toast('Файл ' + fmt.toUpperCase() + ' сохранён');
}
function exportAI(id, kind) {
  const r = findRecord(id); if (!r) return;
  const title = (kind === 'summary' ? 'Саммари — ' : 'Главное — ') + r.title;
  const blob = new Blob(['# ' + title + '\n\n' + fmtDate(r.createdAt, true) + '\n\n' + aiText(r, kind) + '\n'], { type: 'text/markdown;charset=utf-8' });
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url; a.download = slug(title) + '.md';
  document.body.appendChild(a); a.click(); a.remove();
  setTimeout(() => URL.revokeObjectURL(url), 3000);
  toast('Файл сохранён');
}

const CRC_TABLE = (() => {
  const t = new Uint32Array(256);
  for (let n = 0; n < 256; n++) { let c = n; for (let k = 0; k < 8; k++) c = (c & 1) ? (0xEDB88320 ^ (c >>> 1)) : (c >>> 1); t[n] = c >>> 0; }
  return t;
})();
function crc32(u8) { let c = 0xFFFFFFFF; for (let i = 0; i < u8.length; i++) c = CRC_TABLE[(c ^ u8[i]) & 0xFF] ^ (c >>> 8); return (c ^ 0xFFFFFFFF) >>> 0; }
function zipStore(files) {
  const enc = new TextEncoder();
  const parts = [], central = [];
  let offset = 0;
  const u16 = (v) => { const b = new Uint8Array(2); new DataView(b.buffer).setUint16(0, v, true); return b; };
  const u32 = (v) => { const b = new Uint8Array(4); new DataView(b.buffer).setUint32(0, v >>> 0, true); return b; };
  files.forEach((f) => {
    const name = enc.encode(f.name);
    const data = f.data instanceof Uint8Array ? f.data : enc.encode(f.data);
    const crc = crc32(data);
    parts.push(u32(0x04034b50), u16(20), u16(0), u16(0), u16(0), u16(0), u32(crc), u32(data.length), u32(data.length), u16(name.length), u16(0), name, data);
    central.push(u32(0x02014b50), u16(20), u16(20), u16(0), u16(0), u16(0), u16(0), u32(crc), u32(data.length), u32(data.length), u16(name.length), u16(0), u16(0), u16(0), u16(0), u32(0), u32(offset), name);
    offset += 30 + name.length + data.length;
  });
  let cdSize = 0;
  central.forEach((p) => { parts.push(p); cdSize += p.length; });
  parts.push(u32(0x06054b50), u16(0), u16(0), u16(files.length), u16(files.length), u32(cdSize), u32(offset), u16(0));
  const total = parts.reduce((a, p) => a + p.length, 0);
  const out = new Uint8Array(total);
  let o = 0;
  parts.forEach((p) => { out.set(p, o); o += p.length; });
  return out;
}
function docxBytes(r) {
  const x = (s) => String(s).replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;');
  const run = (text, o) => {
    o = o || {};
    return '<w:p><w:pPr><w:spacing w:after="' + (o.after || 160) + '" w:line="300" w:lineRule="auto"/></w:pPr>' +
      '<w:r><w:rPr><w:rFonts w:ascii="Calibri" w:hAnsi="Calibri"/><w:sz w:val="' + (o.size || 24) + '"/><w:color w:val="' + (o.color || '1F2433') + '"/>' +
      (o.bold ? '<w:b/>' : '') + '</w:rPr><w:t xml:space="preserve">' + x(text) + '</w:t></w:r></w:p>';
  };
  const sents = sentences(r.text);
  let body = '';
  for (let i = 0; i < sents.length; i += 3) body += run(sents.slice(i, i + 3).join(' '));
  const doc = '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>' +
    '<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body>' +
      run(r.title, { size: 36, bold: true, after: 80 }) +
      run(fmtDate(r.createdAt, true) + '  ·  ' + fmtDur(r.duration), { size: 20, color: '7A8194', after: 340 }) +
      body +
      '<w:sectPr><w:pgSz w:w="11906" w:h="16838"/><w:pgMar w:top="1417" w:right="1417" w:bottom="1417" w:left="1417" w:header="708" w:footer="708" w:gutter="0"/></w:sectPr>' +
    '</w:body></w:document>';
  const types = '<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">' +
    '<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>' +
    '<Default Extension="xml" ContentType="application/xml"/>' +
    '<Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/></Types>';
  const rels = '<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">' +
    '<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/></Relationships>';
  return zipStore([{ name: '[Content_Types].xml', data: types }, { name: '_rels/.rels', data: rels }, { name: 'word/document.xml', data: doc }]);
}

/* ---------- AI connections ---------- */
const AI_PRESETS = {
  text: [
    { label: 'Polza AI', name: 'Polza AI', base: 'https://polza.ai/api/v1', model: 'openai/gpt-4o' },
    { label: 'OpenAI', name: 'OpenAI', base: 'https://api.openai.com/v1', model: 'gpt-4o-mini' },
    { label: 'Anthropic', name: 'Anthropic', base: 'https://api.anthropic.com/v1', model: 'claude-sonnet-4-5-20250929' }
  ],
  stt: [
    { label: 'Polza AI', name: 'Polza AI', base: 'https://polza.ai/api/v1', model: 'openai/whisper-large-v3-turbo' },
    { label: 'OpenAI', name: 'OpenAI', base: 'https://api.openai.com/v1', model: 'whisper-1' },
    { label: 'Groq', name: 'Groq', base: 'https://api.groq.com/openai/v1', model: 'whisper-large-v3-turbo' }
  ]
};
const AI_MODELS = {
  text: {
    polza: [['openai/gpt-4o', 'GPT-4o'], ['openai/gpt-4o-mini', 'GPT-4o mini'], ['anthropic/claude-sonnet-4-5-20250929', 'Claude Sonnet 4.5'], ['google/gemini-2.5-flash', 'Gemini 2.5 Flash'], ['deepseek/deepseek-chat', 'DeepSeek Chat'], ['qwen/qwen3-max', 'Qwen3 Max']],
    openai: [['gpt-4o', 'GPT-4o'], ['gpt-4o-mini', 'GPT-4o mini'], ['o1', 'o1'], ['o3-mini', 'o3 mini']],
    anthropic: [['claude-sonnet-4-5-20250929', 'Claude Sonnet 4.5'], ['claude-3-5-haiku', 'Claude Haiku 3.5']]
  },
  stt: {
    polza: [['openai/whisper-large-v3-turbo', 'Whisper Large V3 Turbo'], ['openai/whisper-1', 'Whisper 1'], ['openai/gpt-4o-transcribe', 'GPT-4o Transcribe'], ['google/chirp-3', 'Google Chirp 3'], ['nvidia/parakeet-tdt-0.6b-v3', 'NVIDIA Parakeet v3'], ['mistralai/voxtral-mini-transcribe', 'Voxtral Mini Transcribe']],
    openai: [['whisper-1', 'Whisper 1'], ['gpt-4o-transcribe', 'GPT-4o Transcribe'], ['gpt-4o-mini-transcribe', 'GPT-4o mini Transcribe']],
    groq: [['whisper-large-v3-turbo', 'Whisper Large V3 Turbo'], ['whisper-large-v3', 'Whisper Large V3']]
  }
};
let aiDraft = null, aiDraftKind = 'text', aiDraftId = null, aiDraftModels = null;
function aiList(kind) { return kind === 'text' ? S.aiText : S.aiStt; }
function modelsFor(base, kind) {
  const low = String(base || '').toLowerCase();
  const pack = AI_MODELS[kind];
  if (low.indexOf('polza.ai') >= 0) return pack.polza;
  if (low.indexOf('openai.com') >= 0) return pack.openai;
  if (low.indexOf('anthropic.com') >= 0) return pack.anthropic || pack.openai;
  if (low.indexOf('groq.com') >= 0) return pack.groq || pack.openai;
  return pack.polza;
}

function renderAiSection(kind) {
  const list = aiList(kind);
  const title = kind === 'text' ? 'Текстовая модель' : 'Модель транскрибации';
  const hint = kind === 'text' ? 'Саммари и главное считаются в приложении, если добавлен API. Без подключения откроется AI-приложение.' : 'Подключите API распознавания речи. Без подключения работает встроенная модель.';
  const addLabel = kind === 'text' ? 'Добавить API текстовой модели' : 'Добавить API модели транскрибации';
  let out = '<div class="group-title" style="margin-top:20px">' + title + '</div><div class="api-hint" style="margin-top:0">' + hint + '</div>' +
    '<button class="api-add" data-act="ai-add" data-kind="' + kind + '"><span class="plus">' + svg('plus', 15) + '</span>' + addLabel + '</button>';
  if (!list.length) {
    out += '<div class="api-hint">' + (kind === 'text' ? 'Пока нет подключений. Добавьте ключ, ссылку и модель.' : 'Встроенная модель работает всегда. Подключение добавит облачную расшифровку при сохранении.') + '</div>';
    if (kind === 'stt' && S.aiText.length && S.aiText[0].key && S.aiText[0].base.indexOf('anthropic.com') < 0) {
      out += '<button class="api-use" data-act="ai-use-text">' + svg('globe', 17) + 'Использовать API текстовой модели</button>';
    }
  } else {
    list.forEach((c, idx) => {
      const selected = idx === 0;
      const expanded = S.aiExpanded[kind] === c.id;
      out += '<div class="api-card' + (selected ? ' sel' : '') + (expanded ? ' open' : '') + '" data-act="ai-toggle" data-kind="' + kind + '" data-id="' + c.id + '">' +
        '<div class="api-card-head">' + svg('globe', 17) +
          '<div class="api-card-main"><div class="api-card-name">' + esc(c.name) + '</div><div class="api-card-model">' + esc(c.model) + '</div></div>' +
          (selected ? '<span class="chk" style="color:var(--accent)">✓</span>' : '') + '<span class="chev">›</span></div>' +
        '<div class="api-details"><div class="api-detail-line">' + esc(c.base) + '</div>' +
          '<div class="api-detail-line">' + (c.key ? 'Ключ сохранён: ' + esc(maskKey(c.key)) : 'Ключ не задан') + '</div>' +
          '<div class="api-actions">' +
            (selected ? '' : '<button data-act="ai-select" data-kind="' + kind + '" data-id="' + c.id + '">Выбрать</button>') +
            '<button data-act="ai-edit" data-kind="' + kind + '" data-id="' + c.id + '">Модели</button>' +
            '<button class="danger" data-act="ai-delete" data-kind="' + kind + '" data-id="' + c.id + '">Удалить</button>' +
          '</div></div></div>';
    });
  }
  return out;
}

function openAiEditor(kind, id, load) {
  aiDraftKind = kind; aiDraftId = id || null; aiDraftModels = null;
  const list = aiList(kind);
  const existing = id ? list.find((c) => c.id === id) : null;
  const p = AI_PRESETS[kind][0];
  aiDraft = existing ? { name: existing.name, base: existing.base, model: existing.model, search: '' } : { name: p.name, base: p.base, model: p.model, search: '' };
  if (load) aiDraftModels = modelsFor(aiDraft.base, kind);
  renderAiEditor();
}
function renderAiEditor() {
  const presets = AI_PRESETS[aiDraftKind];
  const list = aiList(aiDraftKind);
  const existing = aiDraftId ? list.find((c) => c.id === aiDraftId) : null;
  const hasKey = !!(existing && existing.key);
  const providerOn = (p) => aiDraft.name === p.name && aiDraft.base === p.base;
  let html = '<div class="sheet-head"><div class="st">' + (aiDraftId ? 'Настроить API' : (aiDraftKind === 'text' ? 'Добавить API текстовой модели' : 'Добавить API модели транскрибации')) +
    '</div><button class="x" data-act="sheet-close">' + svg('close', 18) + '</button></div>' +
    '<div class="api-label">Провайдер</div><div class="api-presets">' +
      presets.map((p) => '<button data-act="ai-preset" data-kind="' + aiDraftKind + '" data-v="' + p.name + '" class="' + (providerOn(p) ? 'on' : '') + '">' + p.label + '</button>').join('') + '</div>' +
    '<div class="api-form">' +
      '<div class="api-label">Название</div><input class="field" id="aiName" value="' + esc(aiDraft.name) + '">' +
      '<div class="api-label">Ссылка (Base URL)</div><input class="field" id="aiBase" value="' + esc(aiDraft.base) + '">' +
      '<div class="api-label">API-ключ</div><input class="field" id="aiKey" type="password" value="' + esc(aiDraft.key || '') + '" placeholder="' + (hasKey ? '••••••••••••' : 'Вставьте ключ') + '">' +
      (hasKey ? '<div class="modal-note">Ключ сохранён: ' + esc(maskKey(existing.key)) + '. Оставьте поле пустым, чтобы не менять.</div>' : '') +
      '<div class="api-label">Модель</div><input class="field" id="aiModel" value="' + esc(aiDraft.model) + '">' +
      '<button class="api-add" data-act="ai-load" data-kind="' + aiDraftKind + '" style="margin-top:10px"><span class="plus">' + svg('refresh', 15) + '</span>Загрузить модели</button>' +
    '</div>';
  if (aiDraftModels) {
    const q = (aiDraft.search || '').toLowerCase();
    const shown = aiDraftModels.filter((m) => !q || m[0].toLowerCase().indexOf(q) >= 0 || m[1].toLowerCase().indexOf(q) >= 0);
    html += '<div class="api-label">Выберите одну модель</div>' +
      '<input class="field" id="aiSearch" value="' + esc(aiDraft.search || '') + '" placeholder="Поиск по названию или ID">' +
      '<div class="model-list">' + shown.map((m) => '<div class="model-row' + (aiDraft.model === m[0] ? ' on' : '') + '" data-act="ai-pick" data-v="' + esc(m[0]) + '"><div class="mm"><div class="mname">' + esc(m[1]) + '</div><div class="mid">' + esc(m[0]) + '</div></div><span class="chk">✓</span></div>').join('') + '</div>' +
      '<div class="modal-note">Polza отдаёт общий каталог. Доступность зависит от баланса и настроек ключа.</div>';
  }
  html += '<div class="modal-note">Ключ шифруется и остаётся на устройстве.</div>' +
    '<button class="btn pri" data-act="ai-save" data-kind="' + aiDraftKind + '" style="margin-top:12px">Сохранить</button>';
  openModal(html);
}
function syncAiDraft() {
  if (!aiDraft) return;
  const name = $('#aiName'), base = $('#aiBase'), key = $('#aiKey'), model = $('#aiModel'), search = $('#aiSearch');
  if (name) aiDraft.name = name.value.trim();
  if (base) aiDraft.base = base.value.trim();
  if (key) aiDraft.key = key.value.trim();
  if (model) aiDraft.model = model.value.trim();
  if (search) aiDraft.search = search.value.trim();
}

/* ---------- settings ---------- */
function setView() {
  const s = S.settings;
  const themes = [['light', 'Светлая'], ['dark', 'Тёмная'], ['system', 'Системная']];
  return '<div class="pane"><div class="col"><h1>Настройки</h1><p class="sub">Данные хранятся локально в браузере.</p>' +
    '<div class="group"><div class="group-title">Оформление</div>' +
      '<div class="seg">' + themes.map((t) => '<button data-act="theme" data-v="' + t[0] + '" class="' + (s.theme === t[0] ? 'on' : '') + '">' + t[1] + '</button>').join('') + '</div>' +
      '<div class="palettes">' + PALETTES.map((p) => '<button class="pal ' + (s.palette === p.id ? 'on' : '') + '" data-act="palette" data-v="' + p.id + '"><span class="sw" style="background:linear-gradient(145deg,' + p.a2 + ',' + p.a + ')"></span><span class="nm">' + p.name + '</span><span class="chk">✓</span></button>').join('') + '</div>' +
    '</div>' +
    '<div class="group"><div class="group-title">Запись</div>' +
      '<div class="setting"><div class="txt"><div class="s-title">Источник звука</div><div class="s-sub">Микрофон или всё, что играет из динамиков (видео, лекции, созвоны)</div></div>' + srcSeg() + '</div>' +
      '<div class="setting"><div class="txt"><div class="s-title">Язык распознавания</div><div class="s-sub">Авто определяет язык по речи</div></div>' +
        '<select class="mini-select" data-lang>' +
          '<option value="auto"' + (s.lang === 'auto' ? ' selected' : '') + '>Авто</option>' +
          '<option value="ru"' + (s.lang === 'ru' ? ' selected' : '') + '>Русский</option>' +
          '<option value="en"' + (s.lang === 'en' ? ' selected' : '') + '>English</option>' +
        '</select></div>' +
      '<div class="setting"><div class="txt"><div class="s-title">Живой текст</div><div class="s-sub">Распознавание на лету — расходует батарею</div></div><button class="switch ' + (s.liveText ? 'on' : '') + '" data-act="toggle" data-v="liveText"></button></div>' +
      '<div class="setting"><div class="txt"><div class="s-title">Сохранять аудио</div><div class="s-sub">Дорожка рядом с транскрипцией</div></div><button class="switch ' + (s.saveAudio ? 'on' : '') + '" data-act="toggle" data-v="saveAudio"></button></div>' +
      '<div class="setting"><div class="txt"><div class="s-title">Автоназвание</div><div class="s-sub">По первым словам записи</div></div><button class="switch ' + (s.autoTitle ? 'on' : '') + '" data-act="toggle" data-v="autoTitle"></button></div>' +
      '<div class="mic-cap">Чувствительность микрофона</div>' +
      '<div class="setting-slider"><input type="range" min="50" max="150" step="10" value="' + Math.round((s.micGain || 1) * 100) + '" data-mic-gain><span class="sv" id="micGainVal">' + gainLabel(s.micGain || 1) + '</span></div>' +
    '</div>' +
    '<div class="group"><div class="group-title">Анимация записи</div>' +
      '<div class="seg">' + [['waves', 'Волны'], ['bars', 'Спектр']].map((o) => '<button data-act="viz" data-v="' + o[0] + '" class="' + ((s.viz === 'bars' ? 'bars' : 'waves') === o[0] ? 'on' : '') + '">' + o[1] + '</button>').join('') + '</div>' +
    '</div>' +
    renderAiSection('text') +
    '<div class="group"><div class="group-title" style="margin-top:20px">Распознавание речи</div>' +
      '<div class="seg">' + [['builtin', 'Встроенная'], ['api', 'По API']].map((o) => '<button data-act="stt-mode" data-v="' + o[0] + '" class="' + ((s.sttMode === 'api' ? 'api' : 'builtin') === o[0] ? 'on' : '') + '">' + o[1] + '</button>').join('') + '</div>' +
      (s.sttMode === 'api'
        ? '<div class="api-hint" style="margin-top:9px">Подключение для облачной расшифровки — ниже</div>'
        : '<div class="setting"><div class="txt"><div class="s-title">GigaAM-v3 · встроенная</div><div class="s-sub">215 МБ · скачана · работает офлайн</div></div><span class="val" style="color:var(--accent)">✓</span></div>') +
    '</div>' +
    (s.sttMode === 'api' ? renderAiSection('stt') : '') +
    '<div class="group"><div class="group-title" style="margin-top:20px">Данные</div>' +
      '<button class="rowbtn" data-act="open-trash">' + svg('trash', 17) + 'Корзина' + (S.trash.length ? '<span class="val">' + S.trash.length + '</span>' : '') + '</button>' +
      '<button class="rowbtn danger" data-act="clear-history">' + svg('trash', 17) + 'Очистить историю</button>' +
      '<div class="row"><button class="btn" data-act="seed-history">Вернуть демо</button><button class="btn dng" data-act="reset-all">Сбросить всё</button></div>' +
    '</div>' +
    '<div class="group"><div class="group-title" style="margin-top:20px">Демо-состояния</div>' +
      '<div class="demo-grid">' + DEMO_TOGGLES.map((t) => '<button class="pbtn ' + (S.demo[t.id] ? 'on' : '') + '" data-act="demo" data-v="' + t.id + '"><span>' + t.label + '</span><span class="tick">✓</span></button>').join('') + '</div>' +
      '<div class="row"><button class="btn" data-act="demo-draft">Незавершённая запись</button><button class="btn" data-act="demo-audio-ask">Первый вопрос про аудио</button></div>' +
    '</div>' +
    '<div class="ver">ECHOES · 1.1.0 · десктоп · локально, кроме выбранных API</div>' +
  '</div></div>';
}

/* ---------- demo helpers ---------- */
function demoDraft() {
  LS.set('echoes.desktop.draft', { text: 'Нужно вернуться к экрану завершения записи и убрать лишние действия. Ещё проверить, как выглядит пустая история на маленьком экране.', elapsed: 84000, at: Date.now() });
  S.draft = LS.get('echoes.desktop.draft', null);
  S.mode = 'idle';
  view('idle');
  toast('Демо: черновик восстановлен');
}
function restoreDraft() {
  const d = S.draft || LS.get('echoes.desktop.draft', null);
  if (!d) return;
  rec.text = d.text || '';
  rec.int = '';
  rec.base = d.elapsed || 0;
  rec.elapsed = rec.base;
  rec.paused = true;
  rec.running = false;
  rec.src = 'mic';
  S.mode = 'finish';
  render();
  openFinishSheet();
  toast('Черновик восстановлен');
}

/* ---------- clipboard / share ---------- */
async function copyText(t) {
  if (!t) return;
  try { await navigator.clipboard.writeText(t); toast('Скопировано'); }
  catch (err) {
    const ta = document.createElement('textarea');
    ta.value = t; ta.style.position = 'fixed'; ta.style.opacity = '0';
    document.body.appendChild(ta); ta.select();
    try { document.execCommand('copy'); toast('Скопировано'); } catch (e2) { toast('Не удалось скопировать'); }
    ta.remove();
  }
}
async function shareText(r) {
  const text = r.title + '\n\n' + r.text;
  if (navigator.share) { try { await navigator.share({ title: r.title, text: text }); return; } catch (e) { if (e && e.name === 'AbortError') return; } }
  copyText(text);
}

/* ---------- events ---------- */
document.addEventListener('click', (e) => {
  const el = e.target.closest('[data-act],#newBtn,#trashBtn,#setBtn');
  if (!el) {
    if (e.target.id === 'ov') dismissModal();
    return;
  }
  if (el.id === 'newBtn') { S.mode = 'idle'; view('idle'); return; }
  if (el.id === 'trashBtn') { view('trash'); return; }
  if (el.id === 'setBtn') { view('set'); return; }
  const act = el.dataset.act, id = el.dataset.id, v = el.dataset.v;

  switch (act) {
    case 'start': startRecording(); break;
    case 'source': S.settings.source = v; persistSettings(); render(); break;
    case 'open-full-text': openFullTextSheet(); break;
    case 'copy-full-text': copyText((rec.text + ' ' + rec.int).replace(/\s+/g, ' ').trim()); break;
    case 'pause': (S.mode === 'pause' || rec.paused) ? resumeRec() : pauseRec(); break;
    case 'stop': stop(); break;
    case 'minimize': closeModal(); minimizeRecording(); break;
    case 'return-rec': returnToRecording(); break;
    case 'resume': resumeFromFinish(); break;
    case 'overwrite': overwriteRecording(); break;
    case 'discard': discardRecording(); break;
    case 'save': saveRecording(); break;
    case 'grant-mic': S.demo.micDenied = false; closeModal(); startRecording(); break;
    case 'audio-choice':
      S.settings.saveAudio = v === '1';
      S.settings.audioAsked = true;
      persistSettings();
      closeModal();
      startRecording();
      break;
    case 'retry-asr': S.demo.asrError = false; S.demo.offline = false; updateRecStatus(); break;
    case 'restore-draft': restoreDraft(); break;
    case 'discard-draft': LS.del('echoes.desktop.draft'); S.draft = null; render(); toast('Черновик удалён'); break;

    case 'open': view('det', id); break;
    case 'more': openMoreSheet(id); break;
    case 'rename': openRename(id); break;
    case 'rename-save': (function () {
      const r = findRecord(id); const input = $('#renameInput');
      if (r && input && input.value.trim()) { r.title = input.value.trim(); persistRecords(); }
      closeModal();
      render();
      toast('Название обновлено');
    })(); break;
    case 'delete': askConfirm({ title: 'Удалить запись?', text: 'Запись и её транскрипция переместятся в корзину. Восстановить можно 14 дней.', ok: 'В корзину', cb: function () { closeModal(); deleteRecord(id); } }); break;
    case 'delete-current': if (V.id) askConfirm({ title: 'Удалить запись?', text: 'Запись и её транскрипция переместятся в корзину. Восстановить можно 14 дней.', ok: 'В корзину', cb: function () { closeModal(); deleteRecord(V.id); } }); break;

    case 'copy': { const r = findRecord(id); if (r) copyText(r.text); } break;
    case 'share': { const r = findRecord(id); if (r) shareText(r); } break;
    case 'export': openExportSheet(id); break;
    case 'export-fmt': exportFormat(v); break;

    case 'play': toggleAudio(); break;
    case 'seek': (function () {
      const r = currentDetail(); if (!r) return;
      const rect = el.getBoundingClientRect();
      const pct = Math.min(1, Math.max(0, (e.clientX - rect.left) / rect.width));
      if (S.audio.id !== r.id) S.audio.id = r.id;
      S.audio.t = pct * r.duration;
      updateAudioUI(r);
    })(); break;

    case 'ai': runAI(el.dataset.kind, id); break;
    case 'ai-copy-result': if (aiResultState && aiResultState.text) copyText(aiResultState.text); break;
    case 'ai-retry': if (aiResultState) runAI(aiResultState.kind, aiResultState.id); break;
    case 'ai-handoff': if (aiResultState) { const r = findRecord(aiResultState.id); if (r) openAiHandoff(aiResultState.kind, r); } break;
    case 'ai-open-app': closeModal(); toast('Промпт скопирован — вставьте в чат'); break;

    case 'toggle-sort': S.sort = S.sort === 'new' ? 'old' : 'new'; side(); toast(S.sort === 'new' ? 'Сначала новые' : 'Сначала старые'); break;
    case 'clear-search': S.q = ''; const si = $('#q'); if (si) si.value = ''; side(); break;

    case 'theme': S.settings.theme = v; persistSettings(); applyTheme(); render(); break;
    case 'palette': S.settings.palette = v; persistSettings(); applyTheme(); render(); toast('Палитра обновлена'); break;
    case 'viz': S.settings.viz = v; persistSettings(); render(); break;
    case 'stt-mode': S.settings.sttMode = v; persistSettings(); render(); break;
    case 'open-trash': view('trash'); break;
    case 'restore': (function () {
      const t = S.trash.find((x) => x.id === id);
      if (!t) return;
      S.trash = S.trash.filter((x) => x.id !== id);
      const copy = Object.assign({}, t);
      delete copy.deletedAt;
      S.records.unshift(copy);
      persistTrash(); persistRecords();
      view('trash');
      toast('Запись восстановлена');
    })(); break;
    case 'purge': askConfirm({ title: 'Удалить навсегда?', text: 'Запись, аудио и транскрибация будут удалены без возможности восстановления.', ok: 'Удалить', cb: function () {
      closeModal();
      S.trash = S.trash.filter((x) => x.id !== id);
      persistTrash(); render();
      toast('Удалено навсегда');
    } }); break;
    case 'toggle': S.settings[v] = !S.settings[v]; persistSettings(); render(); break;
    case 'clear-history': askConfirm({ title: 'Очистить историю?', text: 'Все записи переместятся в корзину и удалятся окончательно через 14 дней.', ok: 'Очистить', cb: function () {
      closeModal();
      S.records.forEach((r) => moveToTrash(r));
      S.records = []; persistRecords();
      render();
      toast('История очищена');
    } }); break;

    case 'ai-add': openAiEditor(el.dataset.kind, null, false); break;
    case 'ai-toggle': (function () {
      const kind = el.dataset.kind, cid = el.dataset.id;
      S.aiExpanded[kind] = S.aiExpanded[kind] === cid ? null : cid;
      render();
    })(); break;
    case 'ai-edit': openAiEditor(el.dataset.kind, id, true); break;
    case 'ai-select': (function () {
      const kind = el.dataset.kind, list = aiList(kind);
      const c = list.find((x) => x.id === id);
      if (!c) return;
      const rest = list.filter((x) => x.id !== id);
      if (kind === 'text') S.aiText = [c].concat(rest); else S.aiStt = [c].concat(rest);
      persistAi(); render(); toast('API выбран');
    })(); break;
    case 'ai-delete': askConfirm({ title: 'Удалить подключение?', text: 'Ключ и настройки этой модели будут удалены с устройства.', ok: 'Удалить', cb: function () {
      closeModal();
      if (el.dataset.kind === 'text') S.aiText = S.aiText.filter((x) => x.id !== id);
      else S.aiStt = S.aiStt.filter((x) => x.id !== id);
      persistAi(); render();
    } }); break;
    case 'ai-use-text': (function () {
      const t = S.aiText[0]; if (!t) return;
      const model = t.base.indexOf('groq.com') >= 0 ? 'whisper-large-v3-turbo' : (t.base.indexOf('openai.com') >= 0 ? 'whisper-1' : 'openai/whisper-large-v3-turbo');
      S.aiStt.push({ id: 'stt' + Date.now(), name: t.name + ' · STT', base: t.base, key: t.key, model: model });
      persistAi(); render(); toast('STT API добавлен');
    })(); break;
    case 'ai-preset': (function () {
      syncAiDraft();
      const p = AI_PRESETS[aiDraftKind].find((x) => x.name === v);
      if (!p) return;
      aiDraft.name = p.name; aiDraft.base = p.base; aiDraft.model = p.model; aiDraftModels = null;
      renderAiEditor();
    })(); break;
    case 'ai-load': syncAiDraft(); aiDraftModels = modelsFor(aiDraft.base, aiDraftKind); renderAiEditor(); break;
    case 'ai-pick': syncAiDraft(); aiDraft.model = v; renderAiEditor(); break;
    case 'ai-save': (function () {
      syncAiDraft();
      if (!aiDraft.name || !aiDraft.base || !aiDraft.model) { toast('Заполните название, ссылку и модель'); return; }
      const list = aiList(aiDraftKind);
      const existing = aiDraftId ? list.find((x) => x.id === aiDraftId) : null;
      const key = aiDraft.key || (existing ? existing.key : '');
      if (!key) { toast('Введите API-ключ'); return; }
      const item = { id: aiDraftId || aiDraftKind.charAt(0) + Date.now(), name: aiDraft.name, base: aiDraft.base, key: key, model: aiDraft.model };
      if (existing) {
        const rest = list.filter((x) => x.id !== existing.id);
        if (aiDraftKind === 'text') S.aiText = [item].concat(rest); else S.aiStt = [item].concat(rest);
      } else {
        if (aiDraftKind === 'text') S.aiText.push(item); else S.aiStt.push(item);
      }
      persistAi(); closeModal(); render(); toast('API сохранён');
    })(); break;

    case 'demo': S.demo[v] = !S.demo[v]; updateRecStatus(); render(); break;
    case 'demo-draft': demoDraft(); break;
    case 'demo-audio-ask': S.settings.audioAsked = false; persistSettings(); toast('Спросим при следующей записи'); break;
    case 'seed-history': S.records = seedRecords().map((r) => { if (!r.status) { r.status = 'FINAL'; r.engine = 'Whisper · облако'; r.revision = 1; } return r; }); persistRecords(); render(); toast('Демо-записи возвращены'); break;
    case 'reset-all': localStorage.clear(); location.reload(); break;

    case 'sheet-close': dismissModal(); break;
    case 'confirm-ok': (function () { const cb = confirmCb; confirmCb = null; if (cb) cb(); })(); break;
  }
});

document.addEventListener('change', (e) => {
  if (e.target.matches('[data-lang]')) { S.settings.lang = e.target.value; persistSettings(); render(); }
});
document.addEventListener('input', (e) => {
  if (e.target.id === 'q') { S.q = e.target.value; side(); }
  if (e.target.matches('[data-mic-gain]')) {
    S.settings.micGain = Math.max(0.5, Math.min(1.5, Number(e.target.value) / 100));
    persistSettings();
    const label = $('#micGainVal'); if (label) label.textContent = gainLabel(S.settings.micGain);
  }
  if (e.target.id === 'aiSearch') {
    const q = e.target.value.trim().toLowerCase();
    $$('.model-row').forEach((row) => { row.style.display = !q || row.textContent.toLowerCase().indexOf(q) >= 0 ? '' : 'none'; });
  }
});
document.addEventListener('keydown', (e) => {
  if (e.key === 'Escape') dismissModal();
  if (e.key === 'Enter' && document.activeElement && document.activeElement.id === 'renameInput') {
    const b = document.querySelector('[data-act="rename-save"]');
    if (b) b.click();
  }
});

/* ---------- boot ---------- */
applyTheme();
if (S.settings.viz !== 'bars' && S.settings.viz !== 'waves') S.settings.viz = 'waves';
if (PALETTES.map((p) => p.id).indexOf(S.settings.palette) < 0) S.settings.palette = 'lavender';
persistSettings();
paintIcons();
purgeTrash();
render();

// transcript scroll: stick to bottom unless user scrolls up
document.addEventListener('scroll', (e) => {
  const sc = e.target;
  if (!sc || sc.id !== 'trScroll') return;
  const near = sc.scrollHeight - sc.scrollTop - sc.clientHeight < 56;
  rec.stick = near;
}, true);
