/* ECHOES — UI: sheets, history, detail, AI, export, settings */

/* ---------- sheets ---------- */
function openSheet(html, opts) {
  opts = opts || {};
  const sh = $('#sheet');
  if (!sh) return;
  sh.className = 'sheet' + (opts.center ? ' center' : '');
  sh.innerHTML = html;
  const ov = $('#overlay');
  ov.classList.add('show');
  void sh.offsetHeight;
  sh.classList.add('show');
  paintIcons(sh);
}
function closeSheet(silent) {
  const sh = $('#sheet');
  if (!sh) return;
  sh.classList.remove('show');
  $('#overlay').classList.remove('show');
  setTimeout(function () { if (!sh.classList.contains('show')) sh.innerHTML = ''; }, 380);
  if (silent) return;
}
function dismissSheet() {
  // закрытие шторки завершённой записи возвращает к записи, как в приложении
  if (S.mode === 'finish' && rec.running === false) { resumeFromFinish(); return; }
  closeSheet(true);
}

let confirmCb = null;
function askConfirm(o) {
  confirmCb = o.cb;
  openSheet(
    '<div class="grab"></div>' +
    '<div class="sheet-head"><div class="st">' + esc(o.title) + '</div></div>' +
    '<div class="dialog-text">' + esc(o.text) + '</div>' +
    '<button class="btn ' + (o.danger === false ? 'primary' : 'danger') + '" data-act="confirm-ok" style="margin-top:16px">' + esc(o.ok || 'Удалить') + '</button>' +
    '<button class="link" data-act="sheet-close">Отмена</button>',
    { center: true }
  );
}

/* ---------- finish ---------- */
function openFinishSheet() {
  const text = rec.committed.join(' ').replace(/\s+/g, ' ').trim();
  const w = wordCount(text);
  const time = new Date().toLocaleTimeString('ru-RU', { hour: '2-digit', minute: '2-digit' });
  openSheet(
    '<div class="grab"></div>' +
    '<div class="sheet-head"><div class="st">Запись завершена</div></div>' +
    '<div class="sheet-meta">' +
      '<div class="m"><b>' + fmtDur(rec.elapsed / 1000) + '</b><span>длительность</span></div>' +
      '<div class="m"><b>' + w + '</b><span>' + plural(w, 'слово', 'слова', 'слов') + '</span></div>' +
      '<div class="m"><b>' + time + '</b><span>создано</span></div>' +
    '</div>' +
    (text
      ? '<div class="preview-box">' + esc(text) + '</div>'
      : '<div class="preview-box">Текст пока не распознан. Запись можно продолжить — ничего не потеряется.</div>') +
    '<button class="btn primary" data-act="save">Сохранить</button>' +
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
  const text = rec.committed.join(' ').replace(/\s+/g, ' ').trim();
  if (!text) {
    closeSheet(true); toIdle(); toast('Пустая запись не сохранена');
    return;
  }
  const stt = S.settings.sttMode === 'api' ? S.aiStt[0] : null;
  const item = {
    id: 'r' + Date.now(),
    title: S.settings.autoTitle ? autoTitle(text) : 'Запись ' + fmtDate(new Date().toISOString()),
    createdAt: new Date().toISOString(),
    duration: Math.max(1, Math.round(rec.elapsed / 1000)),
    audio: S.settings.saveAudio,
    text: text,
    status: 'FINAL',
    engine: stt ? 'Облако · ' + stt.name : 'GigaAM · локально',
    revision: 2,
    summary: null,
    highlights: null
  };
  S.records.unshift(item);
  persistRecords();
  S.hasOwn = true; LS.set('echoes.hasOwn', true);
  LS.del('echoes.draft'); S.draft = null;
  closeSheet(true);
  toIdle();
  nav('home');
  toast(stt ? 'Сохранено · расшифровано облаком' : 'Сохранено · GigaAM');
}

function startRefine(id) {
  const r = S.records.find(function (x) { return x.id === id; });
  if (!r) return;
  r.status = 'REFINING'; r.engine = 'Черновик · локально';
  persistRecords();
  if (S.screen === 'detail' && S.detailId === id) renderDetail();
  setTimeout(function () {
    const cur = S.records.find(function (x) { return x.id === id; });
    if (!cur || cur.status !== 'REFINING') return;
    if (S.demo.cloudFail) {
      cur.status = 'DRAFT_ONLY'; cur.engine = 'Черновик · локально';
    } else {
      cur.draftText = cur.text;
      cur.text = refineText(cur.text);
      cur.status = 'FINAL'; cur.engine = 'Whisper · облако';
      cur.revision = (cur.revision || 1) + 1;
    }
    persistRecords();
    if (S.screen === 'detail' && S.detailId === id) renderDetail();
    if (S.screen === 'history') renderHistory();
    renderHome();
    toast(cur.status === 'FINAL' ? 'Текст уточнён' : 'Черновик сохранён — можно уточнить позже');
  }, 4200);
}

function statusInfo(r) {
  if (!r) return { label: '', short: '', cls: '' };
  if (r.status === 'REFINING') return { label: 'Уточняем', short: 'Уточняем', cls: 'wait' };
  if (r.status === 'DRAFT_ONLY') return { label: 'Черновик', short: 'Черновик', cls: 'draft' };
  if (r.status === 'DRAFT') return { label: 'Черновик', short: 'Черновик', cls: 'draft' };
  return { label: 'Готово', short: 'Готово', cls: 'ok' };
}

function discardRecording() {
  const text = rec.committed.join(' ').replace(/\s+/g, ' ').trim();
  const go = function () {
    if (text) {
      moveToTrash({
        id: 'd' + Date.now(),
        title: S.settings.autoTitle ? autoTitle(text) : 'Запись ' + fmtDate(new Date().toISOString()),
        createdAt: new Date().toISOString(),
        duration: Math.max(1, Math.round(rec.elapsed / 1000)),
        audio: S.settings.saveAudio,
        text: text,
        summary: null,
        highlights: null
      });
    }
    LS.del('echoes.draft'); S.draft = null;
    closeSheet(true);
    toIdle();
    toast(text ? 'Запись в корзине' : 'Запись удалена');
  };
  if (rec.elapsed / 1000 > 0) {
    askConfirm({
      title: 'Удалить запись?',
      text: 'Запись и её текст переместятся в корзину. Восстановить можно 14 дней.',
      ok: 'В корзину',
      cb: go
    });
  } else go();
}

function overwriteRecording() {
  const go = function () { closeSheet(true); toIdle(); startRecording(); };
  if (rec.elapsed > 5000) askConfirm({ title: 'Начать заново?', text: 'Текущая запись и её текст будут удалены.', ok: 'Перезаписать', cb: go });
  else go();
}

/* ---------- recording menu ---------- */
function langLabel() {
  return S.settings.lang === 'ru' ? 'Русский' : S.settings.lang === 'en' ? 'English' : 'Авто';
}

function openRecMenu() {
  openSheet(
    '<div class="grab"></div>' +
    '<div class="sheet-head"><div class="st">Запись ' + fmtDur(currentElapsed() / 1000) + '</div><button class="x" data-act="sheet-close">' + svg('close', 16) + '</button></div>' +
    '<div style="margin-top:10px">' +
      '<div class="setting"><div class="txt"><div class="s-title">Сохранять аудио</div><div class="s-sub">Дорожка рядом с транскрибацией</div></div>' +
        '<button class="switch ' + (S.settings.saveAudio ? 'on' : '') + '" data-act="toggle-audio"></button></div>' +
      '<button class="rowbtn" data-act="minimize">' + svg('back', 17) + 'Свернуть<span class="val">в фон</span></button>' +
      '<button class="rowbtn danger" data-act="discard">' + svg('trash', 17) + 'Удалить запись</button>' +
    '</div>'
  );
}

/* ---------- trash ---------- */
function daysLeft(t) {
  return Math.max(1, Math.ceil((t.deletedAt + TRASH_TTL - Date.now()) / 86400000));
}

function openTrash() {
  purgeTrash();
  nav('trash');
}

function renderTrash() {
  purgeTrash();
  const body = $('#trashBody'); if (!body) return;
  if (!S.trash.length) {
    body.innerHTML = '<div class="empty trash-empty"><div class="orb">' + svg('trash', 26) + '</div>' +
      '<b>Корзина пуста</b><p>Сюда попадают удалённые записи. Их можно восстановить в течение 14 дней.</p></div>';
    return;
  }
  body.innerHTML = S.trash.map(function (t) {
    const left = daysLeft(t);
    return '<div class="trash-card">' +
      '<div class="tc-title">' + esc(t.title) + '</div>' +
      '<div class="tc-meta">' + fmtDate(t.createdAt) + ' · ' + fmtDur(t.duration) + ' · удалится через ' + left + ' ' + plural(left, 'день', 'дня', 'дней') + '</div>' +
      '<div class="tc-actions">' +
        '<button class="rowbtn" style="width:auto;border:0;padding:8px 8px 8px 0" data-act="restore" data-id="' + t.id + '">' + svg('refresh', 16) + 'Восстановить</button>' +
        '<span class="spacer"></span>' +
        '<button class="rowbtn danger" style="width:auto;border:0;padding:8px 0" data-act="purge" data-id="' + t.id + '">' + svg('trash', 16) + 'Удалить навсегда</button>' +
      '</div></div>';
  }).join('');
  paintIcons(body);
}

/* ---------- mic permission ---------- */
function openAudioAsk() {
  openSheet(
    '<div class="grab"></div>' +
    '<div class="sheet-head"><div class="st">Что сохранять?</div></div>' +
    '<div class="sheet-sub">Аудио нужно для плеера и повторного прослушивания. Поменять можно в настройках в любой момент.</div>' +
    '<button class="btn primary" data-act="audio-choice" data-v="1" style="margin-top:16px">Текст + аудио</button>' +
    '<button class="btn ghost" data-act="audio-choice" data-v="0">Только текст</button>'
  );
}

function openMicSheet() {
  openSheet(
    '<div class="grab"></div>' +
    '<div class="sheet-head"><div class="st">Нужен доступ к микрофону</div><button class="x" data-act="sheet-close">' + svg('close', 16) + '</button></div>' +
    '<div class="sheet-sub">ECHOES включает микрофон только по нажатию кнопки. Аудио остаётся на устройстве, пока вы сами им не поделитесь.</div>' +
    '<button class="btn primary" data-act="grant-mic">Разрешить доступ</button>' +
    '<button class="link" data-act="sheet-close">Не сейчас</button>'
  );
}

/* ---------- history ---------- */
function findRecord(id) { return S.records.find(function (r) { return r.id === id; }); }

function renderHistory() {
  const q = S.q.trim().toLowerCase();
  let list = S.records.filter(function (r) { return !q || (r.title + ' ' + r.text).toLowerCase().indexOf(q) >= 0; });
  if (S.sort === 'old') list = list.slice().reverse();

  const meta = $('#histMeta');
  if (meta) {
    meta.textContent = list.length
      ? list.length + ' ' + plural(list.length, 'запись', 'записи', 'записей') + ' · ' + fmtDur(list.reduce(function (a, r) { return a + r.duration; }, 0))
      : (q ? 'Ничего не найдено' : '');
  }
  const cs = $('#clearSearch');
  if (cs) cs.classList.toggle('show', !!q);

  const box = $('#histList');
  if (!box) return;
  if (!list.length) {
    box.innerHTML = q
      ? '<div class="empty"><b>Ничего не найдено</b><p>Попробуйте другое слово — поиск идёт по названию и тексту.</p></div>'
      : '<div class="empty"><div class="orb">' + svg('mic', 26) + '</div><b>Здесь пока пусто</b><p>Первая запись появится здесь сразу после сохранения.</p>' +
        '<button class="btn primary" data-act="start">Начать запись</button></div>';
    return;
  }
  box.innerHTML = list.map(function (r) {
    const st = statusInfo(r);
    return '<div class="row" data-act="open" data-id="' + r.id + '" role="button" tabindex="0">' +
      '<div class="row-main">' +
        '<div class="row-title"><span class="rt">' + esc(r.title) + '</span>' +
          '<span class="badge ' + st.cls + '">' + st.short + '</span>' +
        '</div>' +
        '<div class="row-meta">' + fmtDate(r.createdAt) + ' · ' + fmtDur(r.duration) + '</div>' +
        '<div class="row-snip">' + esc(r.text) + '</div>' +
      '</div>' +
      '<button class="row-more" data-act="more" data-id="' + r.id + '" aria-label="Действия">' + svg('more', 18) + '</button>' +
    '</div>';
  }).join('');
}

function openMoreSheet(id) {
  const r = findRecord(id); if (!r) return;
  openSheet(
    '<div class="grab"></div>' +
    '<div class="sheet-head"><div class="st" style="font-size:14.5px;line-height:1.3">' + esc(r.title) + '</div><button class="x" data-act="sheet-close">' + svg('close', 16) + '</button></div>' +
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
  openSheet(
    '<div class="grab"></div>' +
    '<div class="sheet-head"><div class="st">Название записи</div><button class="x" data-act="sheet-close">' + svg('close', 16) + '</button></div>' +
    '<input class="field" id="renameInput" value="' + esc(r.title) + '" maxlength="80" style="margin-top:14px">' +
    '<button class="btn primary" data-act="rename-save" data-id="' + id + '">Сохранить</button>',
    { center: true }
  );
  setTimeout(function () { const i = $('#renameInput'); if (i) { i.focus(); i.select(); } }, 160);
}

function deleteRecord(id) {
  const r = findRecord(id);
  if (r) moveToTrash(r);
  S.records = S.records.filter(function (x) { return x.id !== id; });
  persistRecords();
  if (S.detailId === id) { S.detailId = null; back(); }
  renderHistory(); renderHome();
  toast(r ? 'Запись в корзине' : 'Запись удалена');
}

/* ---------- detail ---------- */
function currentDetail() { return findRecord(S.detailId); }

function openDetail(id) {
  if (!findRecord(id)) return;
  S.detailId = id;
  S.ai.pending = null; S.ai.error = null;
  stopAudio(true);
  renderDetail();
  nav('detail');
  const body = $('#detailBody'); if (body) body.scrollTop = 0;
}

function renderDetail() {
  const r = currentDetail(); if (!r) { back(); return; }
  const body = $('#detailBody'); if (!body) return;
  const w = wordCount(r.text);
  const playing = S.audio.playing && S.audio.id === r.id;
  const st = statusInfo(r);

  body.innerHTML =
    '<h1 class="d-title"><span>' + esc(r.title) + '</span>' +
      '<button class="edit" data-act="rename" data-id="' + r.id + '" aria-label="Переименовать">' + svg('pencil', 16) + '</button></h1>' +
    '<div class="meta-row"><span>' + fmtDate(r.createdAt) + '</span><span class="sep">·</span><span>' + fmtDur(r.duration) + '</span>' +
      '<span class="sep">·</span><span>' + w + ' ' + plural(w, 'слово', 'слова', 'слов') + '</span>' +
      (r.audio ? '<span class="sep">·</span><span>аудио</span>' : '') + '</div>' +
    '<div class="status-line"><span class="s-chip ' + st.cls + '">' + st.label + '</span>' +
      '<span class="s-note">' + esc(r.engine || '') + '</span>' +
    '</div>' +
    (r.audio
      ? '<div class="player">' +
        '<button class="play" data-act="play" aria-label="Воспроизвести">' + svg(playing ? 'pause' : 'play', 16) + '</button>' +
        '<div class="track" data-act="seek"><div class="fill" id="audioFill" style="width:' + (S.audio.id === r.id ? (r.duration ? S.audio.t / r.duration * 100 : 0) : 0) + '%"></div>' +
          '<div class="knob" id="audioKnob" style="left:' + (S.audio.id === r.id ? (r.duration ? S.audio.t / r.duration * 100 : 0) : 0) + '%"></div></div>' +
        '<div class="ptime"><span id="audioCur">' + fmtDur(S.audio.id === r.id ? S.audio.t : 0) + '</span> / ' + fmtDur(r.duration) + '</div>' +
      '</div>' +
      '<button class="link" style="margin-top:2px" data-act="delete-audio">Удалить аудио</button>'
      : '') +
    '<div class="actions">' +
      '<button class="act" data-act="copy" data-id="' + r.id + '">' + svg('copy', 19) + '<span>Копировать</span></button>' +
      '<button class="act" data-act="share" data-id="' + r.id + '">' + svg('share', 19) + '<span>Поделиться</span></button>' +
      '<button class="act" data-act="export" data-id="' + r.id + '">' + svg('download', 19) + '<span>Экспорт</span></button>' +
    '</div>' +
    aiHTML(r) +
    '<div class="sec-head"><span>Транскрибация</span><span class="cnt">' + w + ' ' + plural(w, 'слово', 'слова', 'слов') + '</span></div>' +
    '<div class="full-text">' + esc(r.text) + '</div>';

  paintIcons(body);
}

/* ---------- AI ---------- */
function aiHTML(r) {
  let out = '<div class="ai">';
  if (r.status === 'DRAFT_ONLY') {
    out += '<div class="ai-warn">Текст не проверен — возможны неточности</div>';
  }
  if (r.summary) {
    out += '<div class="sec-head"><span>Саммари</span></div><div class="full-text">' + esc(r.summary) + '</div>';
  }
  if (r.highlights) {
    out += '<div class="sec-head"><span>Главное</span></div><div class="full-text">' + esc(aiText(r, 'highlights')) + '</div>';
  }
  out += '<div class="ai-row">' +
    '<button class="ai-btn" data-act="ai" data-kind="summary" data-id="' + r.id + '">' + svg('sparkles', 17) + '<span>Саммари</span></button>' +
    '<button class="ai-btn" data-act="ai" data-kind="highlights" data-id="' + r.id + '">' + svg('list', 17) + '<span>Главное</span></button>' +
  '</div>' +
  '<button class="ai-btn" style="width:100%;margin-top:8px" data-act="ai" data-kind="normalize" data-id="' + r.id + '">' +
    svg('check', 17) + '<span>Нормализовать текст</span></button>';
  return out + '</div>';
}

function skeleton(cap) {
  return '<div class="skel"><div class="cap">' + svg('sparkles', 14) + esc(cap) + '</div><div class="line"></div><div class="line"></div><div class="line"></div></div>';
}

let aiResultState = null;

function aiPrompt(kind, text) {
  const custom = S.settings.prompts && S.settings.prompts[kind];
  const p = custom || PROMPT_DEFAULTS[kind];
  return p.indexOf('{transcript}') >= 0
    ? p.replace('{transcript}', text)
    : p + '\n\nТранскрибация:\n' + text;
}

function openAiHandoff(kind, r) {
  copyText(aiPrompt(kind, r.text));
  openSheet(
    '<div class="grab"></div>' +
    '<div class="sheet-head"><div class="st">Куда отправить?</div><button class="x" data-act="sheet-close">' + svg('close', 16) + '</button></div>' +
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

function openAiResult(kind, r) {
  aiResultState = { kind: kind, id: r.id, text: null, loading: true, error: false };
  renderAiResult();
  setTimeout(function () {
    if (!aiResultState || aiResultState.id !== r.id || aiResultState.kind !== kind) return;
    if (!$('#sheet').classList.contains('show')) return;
    if (S.demo.offline || S.demo.aiError) {
      aiResultState.loading = false;
      aiResultState.error = true;
      renderAiResult();
      return;
    }
    aiResultState.loading = false;
    aiResultState.text = kind === 'summary'
      ? summarize(r.text)
      : kind === 'highlights'
        ? aiText({ highlights: extractHighlights(r.text) }, 'highlights')
        : normalizeText(r.text);
    renderAiResult();
  }, 1200);
}

function normalizeText(t) {
  return String(t)
    .replace(/\b(ну|вот|как бы|значит|короче|типа|это самое)\b[,\s]*/gi, '')
    .replace(/\s+/g, ' ')
    .replace(/\s+([,.!?…])/g, '$1')
    .trim();
}

function renderAiResult() {
  const st = aiResultState; if (!st) return;
  const title = st.kind === 'summary' ? 'Саммари' : st.kind === 'highlights' ? 'Главное' : 'Нормализация';
  let body;
  if (st.loading) {
    body = '<div class="skel"><div class="cap">' + svg('sparkles', 14) + 'Считаем…</div><div class="line"></div><div class="line"></div><div class="line"></div></div>';
  } else if (st.error) {
    body = '<div class="ai-err"><b>Не удалось обработать</b><span>Похоже, пропало соединение. Текст записи не пострадал — попробуйте ещё раз.</span></div>';
  } else {
    body = '<div class="fulltext-sheet">' + esc(st.text) + '</div>';
  }
  openSheet(
    '<div class="grab"></div>' +
    '<div class="sheet-head"><div class="st">' + title + '</div><button class="x" data-act="sheet-close">' + svg('close', 16) + '</button></div>' +
    body +
    (st.loading ? '' :
      (st.kind === 'normalize'
        ? '<button class="btn primary" data-act="ai-apply">Применить к тексту</button>'
        : '<button class="btn primary" data-act="ai-save-insight">Сохранить в записи</button>') +
      '<button class="btn ghost" data-act="ai-copy-result">Скопировать ответ</button>' +
      '<button class="btn ghost" data-act="ai-retry">Повторить</button>') +
    '<button class="link" data-act="ai-handoff">Открыть в AI-приложении</button>'
  );
}

function runAI(kind, id) {
  const r = findRecord(id); if (!r) return;
  if (!aiConfigured()) { openAiHandoff(kind, r); return; }
  openAiResult(kind, r);
}

const STOPWORDS = new Set(('и в во не что он на я с со как а то все она так его но да ты к у же вы за бы по только ее мне было вот от меня еще нет о из ему теперь когда даже ну ли если уже или ни быть был него до вас нибудь опять уж вам ведь там потом себя ничего ей может они тут где есть надо ней для мы тебя их чем была сам чтоб без будто чего разве тоже себе под будет ж тогда кто этот того потому этого какой совсем ним здесь этом один почти мой тем чтобы нее сейчас были куда зачем всех никогда можно при наконец два об другой хоть после над больше тот через эти нас про всего них какая много три эту моя впрочем хорошо свою этой перед иногда лучше чуть том нельзя такой им более всегда конечно всю между').split(' '));

function sentences(t) {
  return String(t).replace(/\s+/g, ' ').split(/(?<=[.!?…])\s+/).filter(function (s) { return s.trim().length > 0; });
}

function summarize(text) {
  const sents = sentences(text);
  if (sents.length <= 2) return sents.join(' ');
  const freq = {};
  sents.forEach(function (s) {
    s.toLowerCase().replace(/[^а-яёa-z\s]/gi, ' ').split(/\s+/).forEach(function (w) {
      if (w.length > 3 && !STOPWORDS.has(w)) freq[w] = (freq[w] || 0) + 1;
    });
  });
  const scored = sents.map(function (s, i) {
    const ws = s.toLowerCase().replace(/[^а-яёa-z\s]/gi, ' ').split(/\s+/).filter(function (w) { return w.length > 3 && !STOPWORDS.has(w); });
    const base = ws.reduce(function (a, w) { return a + (freq[w] || 0); }, 0) / Math.max(1, ws.length);
    const pos = i === 0 ? 1.3 : (i === sents.length - 1 ? 1.1 : 1);
    return { s: s, score: base * pos, i: i };
  });
  return scored.slice().sort(function (a, b) { return b.score - a.score; }).slice(0, 3)
    .sort(function (a, b) { return a.i - b.i; }).map(function (x) { return x.s; }).join(' ');
}

function extractHighlights(text) {
  const sents = sentences(text);
  const points = [], tasks = [];
  sents.forEach(function (raw) {
    let s = raw.replace(/^(так|итак|ну|вот|значит|короче|окей|ладно|дальше|продолжаем|отдельно|и последнее)[,.\s]+/i, '').trim();
    if (s.length < 16) return;
    const isTask = /(нужно|надо|следует|не забыть|подготов|провер|отправ|сделать|назнач|соглас|дедлайн|до (понедельника|вторника|среды|четверга|пятницы|конца)|обещал|планиру)/i.test(s);
    (isTask ? tasks : points).push(s);
  });
  const dedupe = function (arr) {
    const seen = new Set();
    return arr.filter(function (s) {
      const k = s.toLowerCase().slice(0, 28);
      if (seen.has(k)) return false;
      seen.add(k); return true;
    });
  };
  let p = dedupe(points).slice(0, 6);
  if (!p.length) p = dedupe(sents).slice(0, 3);
  return { points: p, tasks: dedupe(tasks).slice(0, 4) };
}

function aiText(r, kind) {
  if (kind === 'summary') return r.summary || '';
  const h = r.highlights || { points: [], tasks: [] };
  let out = (h.points || []).map(function (p) { return '• ' + p; }).join('\n');
  if (h.tasks && h.tasks.length) out += '\n\nЗадачи и договорённости:\n' + h.tasks.map(function (t) { return '☐ ' + t; }).join('\n');
  return out;
}

/* ---------- audio ---------- */
function toggleAudio() {
  const r = currentDetail(); if (!r) return;
  if (S.audio.id !== r.id) { S.audio.id = r.id; S.audio.t = 0; }
  S.audio.playing = !S.audio.playing;
  clearInterval(S.audio.timer);
  if (S.audio.playing) S.audio.timer = setInterval(audioTick, 250);
  updatePlayIcon();
}
function audioTick() {
  const r = currentDetail(); if (!r) { stopAudio(true); return; }
  S.audio.t = Math.min(r.duration, S.audio.t + 0.25);
  updateAudioUI(r);
  if (S.audio.t >= r.duration) { stopAudio(false); updatePlayIcon(); }
}
function updateAudioUI(r) {
  const pct = r.duration ? (S.audio.t / r.duration) * 100 : 0;
  const f = $('#audioFill'), k = $('#audioKnob'), c = $('#audioCur');
  if (f) f.style.width = pct + '%';
  if (k) k.style.left = pct + '%';
  if (c) c.textContent = fmtDur(S.audio.t);
}
function updatePlayIcon() {
  const b = $('#detailBody .play');
  if (b) b.innerHTML = svg(S.audio.playing ? 'pause' : 'play', 16);
}
function stopAudio(reset) {
  clearInterval(S.audio.timer);
  S.audio.timer = null;
  S.audio.playing = false;
  if (reset !== false) { S.audio.t = 0; S.audio.id = null; }
  updatePlayIcon();
}

/* ---------- full transcript ---------- */
function openFullTextSheet() {
  const text = fullTranscript();
  openSheet(
    '<div class="grab"></div>' +
    '<div class="sheet-head"><div class="st">Транскрибация</div><button class="x" data-act="sheet-close">' + svg('close', 16) + '</button></div>' +
    (text
      ? '<div class="fulltext-sheet">' + esc(text) + '</div><button class="btn ghost" data-act="copy-full-text">Скопировать текст</button>'
      : '<div class="sheet-sub">Текст пока не распознан.</div>')
  );
}

/* ---------- export ---------- */
const FMT_HINT = {
  txt: 'Обычный текст без оформления',
  md: 'Заголовок, дата и текст в Markdown',
  docx: 'Документ Word с заголовком и абзацами'
};

function openExportSheet(id) {
  const r = findRecord(id); if (!r) return;
  S.exportId = id;
  openSheet(
    '<div class="grab"></div>' +
    '<div class="sheet-head"><div class="st">Экспорт</div><button class="x" data-act="sheet-close">' + svg('close', 16) + '</button></div>' +
    '<div class="sheet-sub">Выберите формат — сразу откроется меню «Поделиться», чтобы отправить файл себе или другим.</div>' +
    '<div class="export-list">' +
      '<button class="export-row" data-act="export-fmt" data-v="txt">' + svg('doc', 20) +
        '<span class="ex-main"><b>Обычный текст</b><small>TXT</small></span>' + svg('right', 16) + '</button>' +
      '<button class="export-row" data-act="export-fmt" data-v="md">' + svg('doc', 20) +
        '<span class="ex-main"><b>Markdown</b><small>MD</small></span>' + svg('right', 16) + '</button>' +
      '<button class="export-row" data-act="export-fmt" data-v="docx">' + svg('doc', 20) +
        '<span class="ex-main"><b>Word</b><small>DOCX</small></span>' + svg('right', 16) + '</button>' +
    '</div>'
  );
}

async function exportFormat(fmt) {
  const r = findRecord(S.exportId) || currentDetail();
  if (!r) return;
  S.fmt = fmt;
  const out = buildExport(r, fmt);
  const file = new File([out.blob], out.name, { type: out.blob.type });
  if (navigator.canShare && navigator.canShare({ files: [file] })) {
    try { await navigator.share({ files: [file], title: out.name }); closeSheet(true); return; } catch (e) {
      if (e && e.name === 'AbortError') return;
    }
  }
  const url = URL.createObjectURL(out.blob);
  const a = document.createElement('a');
  a.href = url; a.download = out.name; a.rel = 'noopener';
  document.body.appendChild(a); a.click(); a.remove();
  setTimeout(function () { URL.revokeObjectURL(url); }, 4000);
  closeSheet(true);
  toast('Файл ' + fmt.toUpperCase() + ' сохранён');
}

const TRANSLIT = { 'а': 'a', 'б': 'b', 'в': 'v', 'г': 'g', 'д': 'd', 'е': 'e', 'ё': 'e', 'ж': 'zh', 'з': 'z', 'и': 'i', 'й': 'y', 'к': 'k', 'л': 'l', 'м': 'm', 'н': 'n', 'о': 'o', 'п': 'p', 'р': 'r', 'с': 's', 'т': 't', 'у': 'u', 'ф': 'f', 'х': 'h', 'ц': 'ts', 'ч': 'ch', 'ш': 'sh', 'щ': 'sch', 'ъ': '', 'ы': 'y', 'ь': '', 'э': 'e', 'ю': 'yu', 'я': 'ya' };
function slug(t) {
  return String(t).toLowerCase().split('').map(function (ch) { return TRANSLIT[ch] !== undefined ? TRANSLIT[ch] : ch; }).join('')
    .replace(/[^a-z0-9]+/g, '-').replace(/^-+|-+$/g, '').slice(0, 50) || 'echoes';
}

function buildExport(r, fmt) {
  const dateStr = fmtDate(r.createdAt, true);
  const name = slug(r.title) + '.' + fmt;
  if (fmt === 'txt') {
    return { name: name, blob: new Blob([r.title + '\n\n' + dateStr + ' · ' + fmtDur(r.duration) + '\n\n' + r.text + '\n'], { type: 'text/plain;charset=utf-8' }) };
  }
  if (fmt === 'md') {
    return { name: name, blob: new Blob(['# ' + r.title + '\n\n**Дата:** ' + dateStr + '  \n**Длительность:** ' + fmtDur(r.duration) + '\n\n---\n\n' + r.text + '\n'], { type: 'text/markdown;charset=utf-8' }) };
  }
  return { name: name, blob: new Blob([docxBytes(r)], { type: 'application/vnd.openxmlformats-officedocument.wordprocessingml.document' }) };
}

async function doExport(share) {
  const r = findRecord(S.exportId) || currentDetail();
  if (!r) return;
  const btn = document.querySelector('[data-act="' + (share ? 'export-share' : 'export-save') + '"]');
  if (btn) { btn.disabled = true; btn.textContent = 'Готовим файл…'; }
  await new Promise(function (res) { setTimeout(res, 420); });
  const out = buildExport(r, S.fmt);
  const file = new File([out.blob], out.name, { type: out.blob.type });
  if (share && navigator.canShare && navigator.canShare({ files: [file] })) {
    try { await navigator.share({ files: [file], title: out.name }); closeSheet(true); return; } catch (e) { return; }
  }
  const url = URL.createObjectURL(out.blob);
  const a = document.createElement('a');
  a.href = url; a.download = out.name; a.rel = 'noopener';
  document.body.appendChild(a); a.click(); a.remove();
  setTimeout(function () { URL.revokeObjectURL(url); }, 4000);
  closeSheet(true);
  toast('Файл ' + S.fmt.toUpperCase() + ' сохранён');
}

function exportAI(id, kind) {
  const r = findRecord(id); if (!r) return;
  const title = (kind === 'summary' ? 'Саммари — ' : 'Главное — ') + r.title;
  const body = '# ' + title + '\n\n' + fmtDate(r.createdAt, true) + '\n\n' + aiText(r, kind) + '\n';
  const blob = new Blob([body], { type: 'text/markdown;charset=utf-8' });
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url; a.download = slug(title) + '.md';
  document.body.appendChild(a); a.click(); a.remove();
  setTimeout(function () { URL.revokeObjectURL(url); }, 3000);
  toast('Файл сохранён');
}

const CRC_TABLE = (function () {
  const t = new Uint32Array(256);
  for (let n = 0; n < 256; n++) {
    let c = n;
    for (let k = 0; k < 8; k++) c = (c & 1) ? (0xEDB88320 ^ (c >>> 1)) : (c >>> 1);
    t[n] = c >>> 0;
  }
  return t;
})();
function crc32(u8) {
  let c = 0xFFFFFFFF;
  for (let i = 0; i < u8.length; i++) c = CRC_TABLE[(c ^ u8[i]) & 0xFF] ^ (c >>> 8);
  return (c ^ 0xFFFFFFFF) >>> 0;
}
function zipStore(files) {
  const enc = new TextEncoder();
  const parts = [], central = [];
  let offset = 0;
  const u16 = function (v) { const b = new Uint8Array(2); new DataView(b.buffer).setUint16(0, v, true); return b; };
  const u32 = function (v) { const b = new Uint8Array(4); new DataView(b.buffer).setUint32(0, v >>> 0, true); return b; };
  files.forEach(function (f) {
    const name = enc.encode(f.name);
    const data = f.data instanceof Uint8Array ? f.data : enc.encode(f.data);
    const crc = crc32(data);
    parts.push(u32(0x04034b50), u16(20), u16(0), u16(0), u16(0), u16(0), u32(crc), u32(data.length), u32(data.length), u16(name.length), u16(0), name, data);
    central.push(u32(0x02014b50), u16(20), u16(20), u16(0), u16(0), u16(0), u16(0), u32(crc), u32(data.length), u32(data.length),
      u16(name.length), u16(0), u16(0), u16(0), u16(0), u32(0), u32(offset), name);
    offset += 30 + name.length + data.length;
  });
  let cdSize = 0;
  central.forEach(function (p) { parts.push(p); cdSize += p.length; });
  parts.push(u32(0x06054b50), u16(0), u16(0), u16(files.length), u16(files.length), u32(cdSize), u32(offset), u16(0));
  const total = parts.reduce(function (a, p) { return a + p.length; }, 0);
  const out = new Uint8Array(total);
  let o = 0;
  parts.forEach(function (p) { out.set(p, o); o += p.length; });
  return out;
}
function docxBytes(r) {
  const x = function (s) { return String(s).replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;'); };
  const run = function (text, o) {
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
  return zipStore([
    { name: '[Content_Types].xml', data: types },
    { name: '_rels/.rels', data: rels },
    { name: 'word/document.xml', data: doc }
  ]);
}

/* ---------- AI connections ---------- */
const LOCAL_MODELS = [
  { id: 'gigaam-v3', name: 'GigaAM-v3', mb: 215, note: 'Русская модель Sber · лучшее качество', live: true },
  { id: 'whisper-tiny', name: 'Whisper tiny', mb: 104, note: 'Быстрая и мультиязычная · без живого текста', live: false },
  { id: 'whisper-base', name: 'Whisper base', mb: 161, note: 'Точнее tiny, но медленнее · без живого текста', live: false }
];

const PROMPTS = [
  { key: 'summary', title: 'Саммари' },
  { key: 'highlights', title: 'Главное' },
  { key: 'normalize', title: 'Нормализация текста' }
];

const PROMPT_DEFAULTS = {
  summary: 'Сделай краткое саммари этой транскрибации. Сохрани основной смысл и факты, не добавляй ничего от себя.\n\nТранскрибация:\n{transcript}',
  highlights: 'Выдели главное из этой транскрибации: ключевые мысли и задачи. Не добавляй факты, которых нет в тексте.\n\nТранскрибация:\n{transcript}',
  normalize: 'Исправь текст распознавания речи: убери повторы и слова-паразиты, восстанови пунктуацию. Верни только исправленный текст.\n\nТекст:\n{transcript}'
};

let promptDraft = null;

function localModel(id) { return LOCAL_MODELS.find(function (m) { return m.id === id; }) || LOCAL_MODELS[0]; }

function openPromptEditor(key) {
  const meta = PROMPTS.find(function (p) { return p.key === key; }) || PROMPTS[0];
  const value = (S.settings.prompts && S.settings.prompts[key]) || PROMPT_DEFAULTS[key];
  promptDraft = key;
  openSheet(
    '<div class="grab"></div>' +
    '<div class="sheet-head"><div class="st">' + meta.title + '</div><button class="x" data-act="sheet-close">' + svg('close', 16) + '</button></div>' +
    '<textarea class="field" id="promptText" rows="9" style="width:100%;resize:vertical;min-height:160px;line-height:1.45">' + esc(value) + '</textarea>' +
    '<div class="api-hint">{transcript} — место, куда подставляется текст записи</div>' +
    '<button class="btn primary" data-act="prompt-save">Сохранить</button>' +
    '<button class="btn ghost" data-act="prompt-reset">Сбросить</button>'
  );
}

function renderLocalModels() {
  return LOCAL_MODELS.map(function (m) {
    const ready = !!S.settings.modelsReady[m.id];
    const selected = S.settings.sttModel === m.id;
    return '<div class="setting">' +
      '<button class="switch ' + (selected ? 'on' : '') + '" data-act="stt-model" data-v="' + m.id + '" aria-label="Выбрать ' + m.name + '" style="margin-right:10px"></button>' +
      '<div class="txt"><div class="s-title">' + m.name + ' · ' + m.mb + ' МБ</div>' +
        '<div class="s-sub">' + m.note + (m.live ? '' : ' · живой текст выключен') + '</div></div>' +
      (ready
        ? '<button class="val" style="color:var(--accent);background:none" data-act="model-delete" data-v="' + m.id + '">✓</button>'
        : '<button class="rowbtn" style="width:auto;border:0;padding:8px 0" data-act="model-download" data-v="' + m.id + '">Скачать</button>') +
    '</div>';
  }).join('');
}

const AI_PRESETS = {
  text: [
    { label: 'Polza AI', name: 'Polza AI', base: 'https://polza.ai/api/v1', model: 'openai/gpt-4o' },
    { label: 'OpenAI', name: 'OpenAI', base: 'https://api.openai.com/v1', model: 'gpt-4o-mini' },
    { label: 'Anthropic', name: 'Anthropic', base: 'https://api.anthropic.com/v1', model: 'claude-sonnet-4-5-20250929' }
  ],
  stt: [
    { label: 'GigaAM (RU)', name: 'GigaAM', base: 'https://polza.ai/api/v1', model: 'ai-sage/gigaam-v3' },
    { label: 'Polza AI', name: 'Polza AI', base: 'https://polza.ai/api/v1', model: 'openai/whisper-large-v3-turbo' },
    { label: 'OpenAI', name: 'OpenAI', base: 'https://api.openai.com/v1', model: 'whisper-1' },
    { label: 'Groq', name: 'Groq', base: 'https://api.groq.com/openai/v1', model: 'whisper-large-v3-turbo' }
  ]
};

const AI_MODELS = {
  text: {
    polza: [
      ['openai/gpt-4o', 'GPT-4o'], ['openai/gpt-4o-mini', 'GPT-4o mini'],
      ['anthropic/claude-sonnet-4-5-20250929', 'Claude Sonnet 4.5'],
      ['google/gemini-2.5-flash', 'Gemini 2.5 Flash'],
      ['deepseek/deepseek-chat', 'DeepSeek Chat'], ['qwen/qwen3-max', 'Qwen3 Max']
    ],
    openai: [['gpt-4o', 'GPT-4o'], ['gpt-4o-mini', 'GPT-4o mini'], ['o1', 'o1'], ['o3-mini', 'o3 mini']],
    anthropic: [['claude-sonnet-4-5-20250929', 'Claude Sonnet 4.5'], ['claude-3-5-haiku', 'Claude Haiku 3.5']]
  },
  stt: {
    polza: [
      ['ai-sage/gigaam-v3', 'GigaAM-v3'],
      ['openai/whisper-large-v3-turbo', 'Whisper Large V3 Turbo'],
      ['openai/whisper-1', 'Whisper 1'],
      ['openai/gpt-4o-transcribe', 'GPT-4o Transcribe'],
      ['google/chirp-3', 'Google Chirp 3'],
      ['nvidia/parakeet-tdt-0.6b-v3', 'NVIDIA Parakeet v3'],
      ['mistralai/voxtral-mini-transcribe', 'Voxtral Mini Transcribe']
    ],
    openai: [['whisper-1', 'Whisper 1'], ['gpt-4o-transcribe', 'GPT-4o Transcribe'], ['gpt-4o-mini-transcribe', 'GPT-4o mini Transcribe']],
    groq: [['whisper-large-v3-turbo', 'Whisper Large V3 Turbo'], ['whisper-large-v3', 'Whisper Large V3']]
  }
};

let aiDraft = null;
let aiDraftKind = 'text';
let aiDraftId = null;
let aiDraftModels = null;

function gainLabel(g) {
  const p = Math.round((g - 1) * 100);
  return p > 0 ? '+' + p + '%' : p < 0 ? p + '%' : '0%';
}

function maskKey(key) {
  key = String(key || '');
  return key.length <= 10 ? '••••••••' : key.slice(0, 4) + '••••••••' + key.slice(-4);
}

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
  const hint = kind === 'text'
    ? 'Саммари и главное считаются в приложении, если добавлен API. Без подключения откроется AI-приложение.'
    : 'Подключите API распознавания речи. Без подключения работает встроенная модель.';
  const addLabel = kind === 'text' ? 'Добавить API текстовой модели' : 'Добавить API модели транскрибации';
  let out = '<div class="group"><div class="group-title">' + title + '</div>' +
    '<div class="api-hint" style="margin-top:0">' + hint + '</div>' +
    '<button class="api-add" data-act="ai-add" data-kind="' + kind + '"><span class="plus">' + svg('plus', 15) + '</span>' + addLabel + '</button>';
  if (!list.length) {
    out += '<div class="api-hint">' + (kind === 'text'
      ? 'Пока нет подключений. Добавьте ключ, ссылку и модель.'
      : 'Встроенная модель работает всегда. Подключение добавит облачную расшифровку при сохранении.') + '</div>';
    if (kind === 'stt' && S.aiText.length && S.aiText[0].key && S.aiText[0].base.indexOf('anthropic.com') < 0) {
      out += '<button class="api-use" data-act="ai-use-text">' + svg('globe', 17) + 'Использовать API текстовой модели</button>' +
        '<div class="api-hint">Ключ и адрес возьмутся из текстового API. Останется выбрать модель распознавания.</div>';
    }
  } else {
    list.forEach(function (c, idx) {
      const selected = idx === 0;
      const expanded = S.aiExpanded[kind] === c.id;
      out += '<div class="api-card' + (selected ? ' sel' : '') + (expanded ? ' open' : '') + '" data-act="ai-toggle" data-kind="' + kind + '" data-id="' + c.id + '">' +
        '<div class="api-card-head">' + svg('globe', 17) +
          '<div class="api-card-main"><div class="api-card-name">' + esc(c.name) + '</div>' +
            '<div class="api-card-model">' + esc(c.model) + '</div></div>' +
          (selected ? '<span class="chk" style="color:var(--accent)">✓</span>' : '') +
          '<span class="chev">›</span></div>' +
        '<div class="api-details">' +
          '<div class="api-detail-line">' + esc(c.base) + '</div>' +
          '<div class="api-detail-line">' + (c.key ? 'Ключ сохранён: ' + esc(maskKey(c.key)) : 'Ключ не задан') + '</div>' +
          '<div class="api-actions">' +
            (selected ? '' : '<button data-act="ai-select" data-kind="' + kind + '" data-id="' + c.id + '">Выбрать</button>') +
            '<button data-act="ai-edit" data-kind="' + kind + '" data-id="' + c.id + '">Модели</button>' +
            '<button class="danger" data-act="ai-delete" data-kind="' + kind + '" data-id="' + c.id + '">Удалить</button>' +
          '</div></div></div>';
    });
  }
  return out + '</div>';
}

function renderAiEditor() {
  const presets = AI_PRESETS[aiDraftKind];
  const list = aiList(aiDraftKind);
  const existing = aiDraftId ? list.find(function (c) { return c.id === aiDraftId; }) : null;
  const hasKey = !!(existing && existing.key);
  const providerOn = function (p) {
    return aiDraft.name === p.name && aiDraft.base === p.base;
  };
  let html = '<div class="grab"></div>' +
    '<div class="sheet-head"><div class="st">' + (aiDraftId ? 'Настроить API' : (aiDraftKind === 'text' ? 'Добавить API текстовой модели' : 'Добавить API модели транскрибации')) +
    '</div><button class="x" data-act="sheet-close">' + svg('close', 16) + '</button></div>' +
    '<div class="api-label">Провайдер</div><div class="api-presets">' +
      presets.map(function (p) {
        return '<button data-act="ai-preset" data-kind="' + aiDraftKind + '" data-v="' + p.name + '" class="' + (providerOn(p) ? 'on' : '') + '">' + p.label + '</button>';
      }).join('') + '</div>' +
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
    const shown = aiDraftModels.filter(function (m) { return !q || m[0].toLowerCase().indexOf(q) >= 0 || m[1].toLowerCase().indexOf(q) >= 0; });
    html += '<div class="api-label">Выберите одну модель</div>' +
      '<input class="field" id="aiSearch" value="' + esc(aiDraft.search || '') + '" placeholder="Поиск по названию или ID">' +
      '<div class="model-list">' + shown.map(function (m) {
        return '<div class="model-row' + (aiDraft.model === m[0] ? ' on' : '') + '" data-act="ai-pick" data-v="' + esc(m[0]) + '">' +
          '<div class="mm"><div class="mname">' + esc(m[1]) + '</div><div class="mid">' + esc(m[0]) + '</div></div>' +
          '<span class="chk">✓</span></div>';
      }).join('') + '</div>' +
      '<div class="modal-note">Polza отдаёт общий каталог. Доступность зависит от баланса и настроек ключа.</div>';
  }
  html += '<div class="modal-note">Ключ шифруется Android Keystore и остаётся на устройстве.</div>' +
    '<button class="btn primary" data-act="ai-save" data-kind="' + aiDraftKind + '" style="margin-top:12px">Сохранить</button>';
  openSheet(html);
}

function openAiEditor(kind, id, load) {
  aiDraftKind = kind;
  aiDraftId = id || null;
  aiDraftModels = null;
  const list = aiList(kind);
  const existing = id ? list.find(function (c) { return c.id === id; }) : null;
  const p = AI_PRESETS[kind][0];
  aiDraft = existing
    ? { name: existing.name, base: existing.base, model: existing.model, search: '' }
    : { name: p.name, base: p.base, model: p.model, search: '' };
  if (load) aiDraftModels = modelsFor(aiDraft.base, kind);
  renderAiEditor();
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

function aiHasStoredKey(kind, id) {
  const c = aiList(kind).find(function (x) { return x.id === id; });
  return !!(c && c.key);
}

/* ---------- settings ---------- */
function renderSettings() {
  const s = S.settings;
  const body = $('#settingsBody'); if (!body) return;
  const themes = [['light', 'Светлая'], ['dark', 'Тёмная'], ['system', 'Системная']];
  body.innerHTML =
    '<div class="group"><div class="group-title">Оформление</div>' +
      '<div class="seg">' + themes.map(function (t) {
        return '<button data-act="theme" data-v="' + t[0] + '" class="' + (s.theme === t[0] ? 'on' : '') + '">' + t[1] + '</button>';
      }).join('') + '</div>' +
      '<div class="palettes">' + PALETTES.map(function (p) {
        return '<button class="pal ' + (s.palette === p.id ? 'on' : '') + '" data-act="palette" data-v="' + p.id + '">' +
          '<span class="sw" style="background:linear-gradient(145deg,' + p.a2 + ',' + p.a + ',' + p.a3 + ')"></span>' +
          '<span class="nm">' + p.name + '</span><span class="chk">✓</span></button>';
      }).join('') + '</div>' +
    '</div>' +
    '<div class="group"><div class="group-title">Запись</div>' +
      '<div class="setting"><div class="txt"><div class="s-title">Язык распознавания</div><div class="s-sub">Авто определяет язык по речи</div></div>' +
        '<select class="mini-select" data-lang>' +
          '<option value="auto"' + (s.lang === 'auto' ? ' selected' : '') + '>Авто</option>' +
          '<option value="ru"' + (s.lang === 'ru' ? ' selected' : '') + '>Русский</option>' +
          '<option value="en"' + (s.lang === 'en' ? ' selected' : '') + '>English</option>' +
        '</select></div>' +
      '<div class="setting"><div class="txt"><div class="s-title">Живой текст</div><div class="s-sub">Распознавание на лету — расходует батарею</div></div>' +
        '<button class="switch ' + (s.liveText ? 'on' : '') + '" data-act="toggle" data-v="liveText"></button></div>' +
      '<div class="setting"><div class="txt"><div class="s-title">Сохранять аудио</div><div class="s-sub">Дорожка рядом с транскрипцией</div></div>' +
        '<button class="switch ' + (s.saveAudio ? 'on' : '') + '" data-act="toggle" data-v="saveAudio" aria-label="Сохранять аудио"></button></div>' +
      '<div class="setting"><div class="txt"><div class="s-title">Автоназвание</div><div class="s-sub">По первым словам записи</div></div>' +
        '<button class="switch ' + (s.autoTitle ? 'on' : '') + '" data-act="toggle" data-v="autoTitle"></button></div>' +
      '<div class="mic-cap">Чувствительность микрофона</div>' +
      '<div class="setting-slider"><input type="range" min="50" max="150" step="10" value="' + Math.round((s.micGain || 1) * 100) + '" data-mic-gain><span class="sv" id="micGainVal">' + gainLabel(s.micGain || 1) + '</span></div>' +
    '</div>' +
    '<div class="group"><div class="group-title">Анимация записи</div>' +
      '<div class="seg">' + [['waves', 'Волны'], ['bars', 'Спектр']].map(function (o) {
        const cur = s.viz === 'bars' ? 'bars' : 'waves';
        return '<button data-act="viz" data-v="' + o[0] + '" class="' + (cur === o[0] ? 'on' : '') + '">' + o[1] + '</button>';
      }).join('') + '</div>' +
      '<div class="prev-cap" style="text-align:left;margin-top:9px">Видно на экране во время записи</div>' +
    '</div>' +
    renderAiSection('text') +
    '<div class="group"><div class="group-title">Распознавание речи</div>' +
      '<div class="seg">' + [['builtin', 'Встроенная'], ['api', 'По API']].map(function (o) {
        const cur = s.sttMode === 'api' ? 'api' : 'builtin';
        return '<button data-act="stt-mode" data-v="' + o[0] + '" class="' + (cur === o[0] ? 'on' : '') + '">' + o[1] + '</button>';
      }).join('') + '</div>' +
      (s.sttMode === 'api'
        ? '<div class="prev-cap" style="text-align:left;margin-top:9px">Подключение для облачной расшифровки — ниже</div>'
        : '<div style="margin-top:9px">' + renderLocalModels() + '</div>') +
    '</div>' +
    (s.sttMode === 'api' ? renderAiSection('stt') : '') +
    '<div class="group"><div class="group-title">Промты</div>' +
      PROMPTS.map(function (p) {
        return '<button class="rowbtn" data-act="prompt-edit" data-v="' + p.key + '">' + svg('pencil', 16) + p.title +
          '<span class="val">Изменить</span></button>';
      }).join('') +
      '<div class="api-hint">{transcript} — место, куда подставляется текст записи</div>' +
    '</div>' +
    '<div class="group"><div class="group-title">Обновления</div>' +
      '<button class="rowbtn" data-act="update-check">' + svg('refresh', 17) + 'Проверить обновления<span class="val" id="updateVal">1.2.0</span></button>' +
    '</div>' +
    '<div class="group"><div class="group-title">Данные</div>' +
      '<button class="rowbtn" data-act="open-trash">' + svg('trash', 17) + 'Корзина' +
        (S.trash.length ? '<span class="val">' + S.trash.length + '</span>' : '') + '</button>' +
      '<button class="rowbtn danger" data-act="clear-history">' + svg('trash', 17) + 'Очистить историю</button>' +
    '</div>' +
    '<div class="ver">ECHOES · 1.2.0 · локально, кроме выбранных API</div>';
  paintIcons(body);
}

/* ---------- demo actions ---------- */
function demoDraft() {
  LS.set('echoes.draft', {
    text: 'Нужно вернуться к экрану завершения записи и убрать лишние действия. Ещё проверить, как выглядит пустая история на маленьком экране.',
    elapsed: 84000,
    at: Date.now()
  });
  S.draft = LS.get('echoes.draft', null);
  if (S.mode !== 'idle') toIdle();
  nav('home');
  renderHome();
  toast('Демо: черновик восстановлен');
}

function restoreDraft() {
  const d = S.draft || LS.get('echoes.draft', null);
  if (!d) return;
  resetRecording();
  const words = String(d.text).trim().split(/\s+/);
  rec.committed = [];
  ensurePara();
  words.forEach(function (w) {
    const s = document.createElement('span');
    s.className = 'w still';
    s.textContent = w + ' ';
    rec.curP.insertBefore(s, rec.interim);
    rec.committed.push(w);
  });
  if (rec.interim) { rec.interim.remove(); rec.interim = null; }
  const empty = $('#trEmpty'); if (empty) empty.style.display = 'none';
  updatePreviewUI();
  rec.base = d.elapsed || 0;
  rec.elapsed = rec.base;
  rec.paused = true;
  rec.running = false;
  setMode('finish');
  updateRecUI();
  openFinishSheet();
  toast('Черновик восстановлен');
}

/* ---------- events ---------- */
document.addEventListener('click', function (e) {
  const el = e.target.closest('[data-act]');
  if (!el) return;
  const act = el.dataset.act, id = el.dataset.id, v = el.dataset.v;

  switch (act) {
    case 'start': startRecording(); break;
    case 'open-full-text': openFullTextSheet(); break;
    case 'copy-full-text': copyText(fullTranscript()); break;
    case 'pause': (S.mode === 'pause' || rec.paused) ? resumeRec() : pauseRec(); break;
    case 'stop': stopRec(); break;
    case 'minimize': closeSheet(true); minimizeRecording(); break;
    case 'rec-menu': openRecMenu(); break;
    case 'resume-view': returnToRecording(); break;
    case 'lang-cycle': (function () {
      S.settings.lang = S.settings.lang === 'auto' ? 'ru' : S.settings.lang === 'ru' ? 'en' : 'auto';
      persistSettings();
      const val = document.querySelector('.rowbtn[data-act="lang-cycle"] .val');
      if (val) val.textContent = langLabel();
      toast('Язык: ' + langLabel());
    })(); break;
    case 'resume': resumeFromFinish(); break;
    case 'overwrite': overwriteRecording(); break;
    case 'discard': discardRecording(); break;
    case 'save': saveRecording(); break;
    case 'grant-mic': S.demo.micDenied = false; renderPanel(); closeSheet(true); startRecording(); break;
    case 'audio-choice':
      S.settings.saveAudio = v === '1';
      S.settings.audioAsked = true;
      persistSettings();
      closeSheet(true);
      startRecording();
      break;
    case 'retry-asr': S.demo.asrError = false; S.demo.offline = false; renderPanel(); updateRecUI(); break;
    case 'jump-end': rec.stick = true; $('#jumpBtn').classList.remove('show'); (function () { const s = $('#trScroll'); if (s) s.scrollTop = s.scrollHeight; })(); break;
    case 'restore-draft': restoreDraft(); break;
    case 'discard-draft': LS.del('echoes.draft'); S.draft = null; renderHome(); toast('Черновик удалён'); break;

    case 'go-history': nav('history'); break;
    case 'go-settings': nav('settings'); break;
    case 'back': back(); break;

    case 'open': openDetail(id); break;
    case 'more': openMoreSheet(id); break;
    case 'rename': openRename(id); break;
    case 'rename-save': (function () {
      const r = findRecord(id); const input = $('#renameInput');
      if (r && input && input.value.trim()) { r.title = input.value.trim(); persistRecords(); }
      closeSheet(true);
      if (S.screen === 'detail') renderDetail(); else renderHistory();
      toast('Название обновлено');
    })(); break;
    case 'delete': askConfirm({ title: 'Удалить запись?', text: 'Запись и её транскрипция переместятся в корзину. Восстановить можно 14 дней.', ok: 'В корзину', cb: function () { closeSheet(true); deleteRecord(id); } }); break;
    case 'delete-current': if (S.detailId) askConfirm({ title: 'Удалить запись?', text: 'Запись и её транскрипция переместятся в корзину. Восстановить можно 14 дней.', ok: 'В корзину', cb: function () { closeSheet(true); deleteRecord(S.detailId); } }); break;

    case 'copy': (function () { const r = findRecord(id); if (r) copyText(r.text); })(); break;
    case 'share': (function () { const r = findRecord(id); if (r) shareText(r); })(); break;
    case 'export': openExportSheet(id); break;
    case 'export-fmt': exportFormat(v); break;
    case 'fmt':
      S.fmt = v;
      document.querySelectorAll('.fmt-row button').forEach(function (b) { b.classList.toggle('on', b.dataset.v === v); });
      const fh = $('#fmtHint'); if (fh) fh.textContent = FMT_HINT[v];
      break;
    case 'export-save': doExport(false); break;
    case 'export-share': doExport(true); break;

    case 'play': toggleAudio(); break;
    case 'seek': (function () {
      const r = currentDetail(); if (!r) return;
      const rect = el.getBoundingClientRect();
      const pct = Math.min(1, Math.max(0, (e.clientX - rect.left) / rect.width));
      if (S.audio.id !== r.id) { S.audio.id = r.id; }
      S.audio.t = pct * r.duration;
      updateAudioUI(r);
    })(); break;

    case 'refine': startRefine(id); toast('Уточняем текст…'); break;
    case 'ai': runAI(el.dataset.kind, id); break;
    case 'ai-copy-result': if (aiResultState && aiResultState.text) copyText(aiResultState.text); break;
    case 'ai-retry': if (aiResultState) runAI(aiResultState.kind, aiResultState.id); break;
    case 'ai-save-insight': (function () {
      const st = aiResultState; if (!st || !st.text) return;
      const r = findRecord(st.id); if (!r) return;
      if (st.kind === 'summary') r.summary = st.text; else r.highlights = extractHighlights(r.text);
      persistRecords();
      closeSheet(true);
      if (S.screen === 'detail') renderDetail(); else renderHistory();
      toast('Сохранено в записи');
    })(); break;
    case 'ai-apply': (function () {
      const st = aiResultState; if (!st || !st.text) return;
      const r = findRecord(st.id); if (!r) return;
      r.text = st.text;
      persistRecords();
      closeSheet(true);
      if (S.screen === 'detail') renderDetail(); else renderHistory();
      toast('Текст обновлён');
    })(); break;
    case 'delete-audio': (function () {
      const r = currentDetail(); if (!r) return;
      askConfirm({ title: 'Удалить аудио?', text: 'Текст и саммари останутся. Аудиодорожку восстановить не получится.', ok: 'Удалить', cb: function () {
        closeSheet(true);
        r.audio = false;
        persistRecords();
        renderDetail();
        toast('Аудио удалено');
      } });
    })(); break;
    case 'ai-handoff':
      if (aiResultState) {
        const r = findRecord(aiResultState.id);
        if (r) openAiHandoff(aiResultState.kind, r);
      }
      break;
    case 'ai-open-app': closeSheet(true); toast('Промпт скопирован — вставьте в чат'); break;
    case 'ai-copy': (function () { const r = findRecord(id); if (r) copyText(aiText(r, el.dataset.kind)); })(); break;
    case 'ai-export': exportAI(id, el.dataset.kind); break;

    case 'toggle-sort': smooth(function () { S.sort = S.sort === 'new' ? 'old' : 'new'; renderHistory(); }); toast(S.sort === 'new' ? 'Сначала новые' : 'Сначала старые'); break;
    case 'clear-search': S.q = ''; const si = $('#searchInput'); if (si) si.value = ''; renderHistory(); break;

    case 'theme': smooth(function () { S.settings.theme = v; persistSettings(); applyTheme(); renderSettings(); }); break;
    case 'palette': smooth(function () { S.settings.palette = v; persistSettings(); applyTheme(); renderSettings(); }); toast('Палитра обновлена'); break;
    case 'viz': smooth(function () { S.settings.viz = v; persistSettings(); buildViz(); renderSettings(); if (rec.running) startViz(); }); break;
    case 'stt-mode': smooth(function () { S.settings.sttMode = v; persistSettings(); renderSettings(); }); break;
    case 'stt-model': S.settings.sttModel = v; persistSettings(); renderSettings(); toast('Модель: ' + localModel(v).name); break;
    case 'model-download': S.settings.modelsReady[v] = true; persistSettings(); renderSettings(); toast('Модель скачана (демо)'); break;
    case 'model-delete': S.settings.modelsReady[v] = false; persistSettings(); renderSettings(); toast('Модель удалена'); break;
    case 'prompt-edit': openPromptEditor(v); break;
    case 'prompt-save': (function () {
      const ta = $('#promptText'); if (!ta) return;
      if (!S.settings.prompts) S.settings.prompts = {};
      const val = ta.value.trim();
      S.settings.prompts[promptDraft] = val === PROMPT_DEFAULTS[promptDraft] ? '' : val;
      persistSettings(); closeSheet(true); renderSettings(); toast('Промпт сохранён');
    })(); break;
    case 'prompt-reset': (function () {
      if (!S.settings.prompts) S.settings.prompts = {};
      S.settings.prompts[promptDraft] = '';
      persistSettings(); closeSheet(true); renderSettings(); toast('Промпт сброшен');
    })(); break;
    case 'update-check': (function () {
      const val = $('#updateVal'); if (val) val.textContent = 'Проверяем…';
      setTimeout(function () {
        const again = $('#updateVal'); if (again) again.textContent = '1.2.0';
        toast('Установлена последняя версия');
      }, 900);
    })(); break;
    case 'toggle-audio':
      S.settings.saveAudio = !S.settings.saveAudio;
      persistSettings();
      el.classList.toggle('on', !!S.settings.saveAudio);
      renderHome();
      updateRecUI();
      break;
    case 'open-trash': openTrash(); break;
    case 'restore': (function () {
      const t = S.trash.find(function (x) { return x.id === id; });
      if (!t) return;
      S.trash = S.trash.filter(function (x) { return x.id !== id; });
      const copy = Object.assign({}, t);
      delete copy.deletedAt;
      S.records.unshift(copy);
      persistTrash(); persistRecords();
      renderHistory(); renderHome(); renderSettings();
      openTrash();
      toast('Запись восстановлена');
    })(); break;
    case 'purge':
      askConfirm({ title: 'Удалить навсегда?', text: 'Запись, аудио и транскрибация будут удалены без возможности восстановления.', ok: 'Удалить', cb: function () {
        closeSheet(true);
        S.trash = S.trash.filter(function (x) { return x.id !== id; });
        persistTrash(); renderTrash(); renderSettings();
        toast('Удалено навсегда');
      } });
      break;
    case 'empty-trash':
      askConfirm({ title: 'Очистить корзину?', text: 'Все удалённые записи исчезнут навсегда.', ok: 'Очистить', cb: function () {
        closeSheet(true);
        S.trash = []; persistTrash(); renderSettings();
        toast('Корзина очищена');
      } });
      break;
    case 'toggle':
      S.settings[v] = !S.settings[v];
      persistSettings();
      if (el.classList.contains('switch')) el.classList.toggle('on', !!S.settings[v]);
      renderHome();
      break;
    case 'clear-history':
      askConfirm({ title: 'Очистить историю?', text: 'Все записи переместятся в корзину и удалятся окончательно через 14 дней.', ok: 'Очистить', cb: function () {
        closeSheet(true);
        S.records.forEach(function (r) { moveToTrash(r); });
        S.records = []; persistRecords();
        renderHistory(); renderHome(); renderSettings();
        toast('История очищена');
      } });
      break;

    case 'ai-add': openAiEditor(el.dataset.kind, null, false); break;
    case 'ai-toggle': (function () {
      const kind = el.dataset.kind, cid = el.dataset.id;
      S.aiExpanded[kind] = S.aiExpanded[kind] === cid ? null : cid;
      renderSettings();
    })(); break;
    case 'ai-edit': openAiEditor(el.dataset.kind, id, true); break;
    case 'ai-select': (function () {
      const kind = el.dataset.kind, list = aiList(kind);
      const c = list.find(function (x) { return x.id === id; });
      if (!c) return;
      const rest = list.filter(function (x) { return x.id !== id; });
      if (kind === 'text') S.aiText = [c].concat(rest); else S.aiStt = [c].concat(rest);
      persistAi(); renderSettings(); toast('API выбран');
    })(); break;
    case 'ai-delete':
      askConfirm({ title: 'Удалить подключение?', text: 'Ключ и настройки этой модели будут удалены с устройства.', ok: 'Удалить', cb: function () {
        closeSheet(true);
        if (el.dataset.kind === 'text') S.aiText = S.aiText.filter(function (x) { return x.id !== id; });
        else S.aiStt = S.aiStt.filter(function (x) { return x.id !== id; });
        persistAi(); renderSettings();
      } });
      break;
    case 'ai-use-text': (function () {
      const t = S.aiText[0]; if (!t) return;
      const model = t.base.indexOf('groq.com') >= 0 ? 'whisper-large-v3-turbo' : (t.base.indexOf('openai.com') >= 0 ? 'whisper-1' : 'openai/whisper-large-v3-turbo');
      S.aiStt.push({ id: 'stt' + Date.now(), name: t.name + ' · STT', base: t.base, key: t.key, model: model });
      persistAi(); renderSettings(); toast('STT API добавлен');
    })(); break;
    case 'ai-preset': (function () {
      syncAiDraft();
      const p = AI_PRESETS[aiDraftKind].find(function (x) { return x.name === v; });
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
      const existing = aiDraftId ? list.find(function (x) { return x.id === aiDraftId; }) : null;
      const key = aiDraft.key || (existing ? existing.key : '');
      if (!key) { toast('Введите API-ключ'); return; }
      const item = { id: aiDraftId || aiDraftKind.charAt(0) + Date.now(), name: aiDraft.name, base: aiDraft.base, key: key, model: aiDraft.model };
      if (existing) {
        const rest = list.filter(function (x) { return x.id !== existing.id; });
        if (aiDraftKind === 'text') S.aiText = [item].concat(rest); else S.aiStt = [item].concat(rest);
      } else {
        if (aiDraftKind === 'text') S.aiText.push(item); else S.aiStt.push(item);
      }
      persistAi(); closeSheet(true); renderSettings(); updateRecUI(); toast('API сохранён');
    })(); break;

    case 'demo': S.demo[v] = !S.demo[v]; renderPanel(); updateRecUI(); renderHome(); break;
    case 'demo-draft': demoDraft(); break;
    case 'demo-audio-ask': S.settings.audioAsked = false; persistSettings(); toast('Спросим при следующей записи'); break;
    case 'seed-history': S.records = seedRecords().map(function (r) {
      if (!r.status) { r.status = 'FINAL'; r.engine = 'GigaAM · локально'; r.revision = 1; }
      return r;
    }); persistRecords(); renderHistory(); renderHome(); toast('Демо-записи возвращены'); break;
    case 'reset-all': localStorage.clear(); location.reload(); break;

    case 'sheet-close': dismissSheet(); break;
    case 'confirm-ok': (function () { const cb = confirmCb; confirmCb = null; if (cb) cb(); })(); break;
  }
});

document.addEventListener('change', function (e) {
  if (e.target.matches('[data-lang]')) {
    S.settings.lang = e.target.value;
    persistSettings();
    renderHome();
  }
});

document.addEventListener('input', function (e) {
  if (e.target.matches('[data-mic-gain]')) {
    S.settings.micGain = Math.max(0.5, Math.min(1.5, Number(e.target.value) / 100));
    persistSettings();
    const label = $('#micGainVal'); if (label) label.textContent = gainLabel(S.settings.micGain);
  }
  if (e.target.id === 'aiSearch') {
    const q = e.target.value.trim().toLowerCase();
    $$('.model-row').forEach(function (row) {
      row.style.display = !q || row.textContent.toLowerCase().indexOf(q) >= 0 ? '' : 'none';
    });
  }
});

document.addEventListener('keydown', function (e) {
  if (e.key === 'Escape') dismissSheet();
  if (e.key === 'Enter' && document.activeElement && document.activeElement.id === 'renameInput') {
    const b = document.querySelector('[data-act="rename-save"]');
    if (b) b.click();
  }
});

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
  if (navigator.share) {
    try { await navigator.share({ title: r.title, text: text }); return; } catch (e) { if (e && e.name === 'AbortError') return; }
  }
  copyText(text);
}

/* ---------- boot ---------- */
function updateClock() {
  const c = $('#sbClock');
  if (c) c.textContent = new Date().toLocaleTimeString('ru-RU', { hour: '2-digit', minute: '2-digit' });
}

applyTheme();
if (S.settings.viz !== 'bars' && S.settings.viz !== 'waves') S.settings.viz = 'waves';
if (S.settings.palette === 'cherry') S.settings.palette = 'graphite';
if (PALETTES.map(function (p) { return p.id; }).indexOf(S.settings.palette) < 0) S.settings.palette = 'lavender';
persistSettings();
applyTheme();
paintIcons();
initViz();
renderPanel();
purgeTrash();
const homeScreen = $('#s-home');
if (homeScreen) homeScreen.dataset.mode = 'idle';
renderHome();
nav('home', { replace: true });
updateClock();
setInterval(updateClock, 20000);

(function () {
  const sc = $('#trScroll');
  if (!sc) return;
  sc.addEventListener('scroll', function () {
    const near = sc.scrollHeight - sc.scrollTop - sc.clientHeight < 56;
    rec.stick = near;
    const j = $('#jumpBtn');
    if (j) j.classList.toggle('show', !near && S.mode !== 'idle');
  });
})();

(function () {
  const si = $('#searchInput');
  if (si) si.addEventListener('input', function (e) { S.q = e.target.value; renderHistory(); });
})();

(function () {
  const ov = $('#overlay');
  if (ov) ov.addEventListener('click', dismissSheet);
})();
