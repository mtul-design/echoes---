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
  // завершённую запись закрываем только явным действием, не тапом мимо шторки
  if (S.mode === 'finish' && rec.running === false) return;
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
    '<div class="sheet-note"><span class="s-chip draft">Черновик · локально</span>Уточним текст после сохранения</div>' +
    (text
      ? '<div class="preview-box">' + esc(text) + '</div>'
      : '<div class="preview-box">Текст пока не распознан. Запись можно продолжить — ничего не потеряется.</div>') +
    '<button class="btn primary" data-act="save">Сохранить</button>' +
    '<div class="btn-pair">' +
      '<button class="btn ghost" data-act="resume">Продолжить</button>' +
      '<button class="btn ghost" data-act="overwrite">Перезаписать</button>' +
    '</div>' +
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
  const item = {
    id: 'r' + Date.now(),
    title: S.settings.autoTitle ? autoTitle(text) : 'Запись ' + fmtDate(new Date().toISOString()),
    createdAt: new Date().toISOString(),
    duration: Math.max(1, Math.round(rec.elapsed / 1000)),
    audio: S.settings.saveAudio,
    text: text,
    status: 'REFINING',
    engine: 'Черновик · локально',
    revision: 1,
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
  startRefine(item.id);
  toast('Сохранено · уточняем текст');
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
  if (r.status === 'REFINING') return { label: 'Уточняем текст…', short: 'Уточняем', cls: 'wait' };
  if (r.status === 'DRAFT_ONLY') return { label: 'Черновик · локально', short: 'Черновик', cls: 'draft' };
  if (r.status === 'DRAFT') return { label: 'Черновик · локально', short: 'Черновик', cls: 'draft' };
  return { label: r.engine || 'Whisper · облако', short: 'Whisper', cls: 'ok' };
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
  if (rec.elapsed / 1000 > 20) {
    askConfirm({
      title: 'Отменить запись?',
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
      '<button class="rowbtn" data-act="lang-cycle">' + svg('globe', 17) + 'Язык<span class="val">' + langLabel() + '</span></button>' +
      '<button class="rowbtn" data-act="minimize">' + svg('back', 17) + 'Свернуть<span class="val">в фон</span></button>' +
      '<button class="rowbtn danger" data-act="discard">' + svg('trash', 17) + 'Отменить запись</button>' +
    '</div>'
  );
}

/* ---------- trash ---------- */
function daysLeft(t) {
  return Math.max(1, Math.ceil((t.deletedAt + TRASH_TTL - Date.now()) / 86400000));
}

function openTrash() {
  purgeTrash();
  const rows = S.trash.map(function (t) {
    return '<div class="trash-row">' +
      '<div class="trash-main">' +
        '<div class="row-title"><span class="rt">' + esc(t.title) + '</span></div>' +
        '<div class="row-meta">' + fmtDur(t.duration) + ' · удалится через ' + daysLeft(t) + ' ' + plural(daysLeft(t), 'день', 'дня', 'дней') + '</div>' +
      '</div>' +
      '<button class="t-act" data-act="restore" data-id="' + t.id + '" aria-label="Восстановить">' + svg('refresh', 16) + '</button>' +
      '<button class="t-act danger" data-act="purge" data-id="' + t.id + '" aria-label="Удалить навсегда">' + svg('trash', 16) + '</button>' +
    '</div>';
  }).join('');

  openSheet(
    '<div class="grab"></div>' +
    '<div class="sheet-head"><div class="st">Корзина</div><button class="x" data-act="sheet-close">' + svg('close', 16) + '</button></div>' +
    '<div class="sheet-sub">Удалённые записи хранятся 14 дней и затем исчезают сами.</div>' +
    (S.trash.length
      ? '<div class="trash-list">' + rows + '</div><button class="link danger" data-act="empty-trash">Очистить корзину</button>'
      : '<div class="empty" style="padding:34px 10px 26px"><b>Корзина пуста</b><p>Сюда попадают записи, которые вы удалили.</p></div>')
  );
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
          (r.summary || r.highlights ? '<span class="badge">AI</span>' : '') +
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
      (r.status === 'REFINING' ? '<span class="s-note">фоном</span>' : '') +
      (r.status === 'DRAFT_ONLY' ? '<span class="s-note">не проверен</span>' : '') +
    '</div>' +
    (r.status === 'REFINING'
      ? '<div class="refine-banner"><span class="pd"></span>Уточняем текст. Запись уже сохранена, ИИ включится после проверки.</div>'
      : '') +
    (r.status === 'DRAFT_ONLY'
      ? '<div class="refine-banner draft"><span>Черновик не уточнён облаком.</span><button data-act="refine" data-id="' + r.id + '">Уточнить текст</button></div>'
      : '') +
    (r.audio
      ? '<div class="player">' +
        '<button class="play" data-act="play" aria-label="Воспроизвести">' + svg(playing ? 'pause' : 'play', 16) + '</button>' +
        '<div class="track" data-act="seek"><div class="fill" id="audioFill" style="width:' + (S.audio.id === r.id ? (r.duration ? S.audio.t / r.duration * 100 : 0) : 0) + '%"></div>' +
          '<div class="knob" id="audioKnob" style="left:' + (S.audio.id === r.id ? (r.duration ? S.audio.t / r.duration * 100 : 0) : 0) + '%"></div></div>' +
        '<div class="ptime"><span id="audioCur">' + fmtDur(S.audio.id === r.id ? S.audio.t : 0) + '</span> / ' + fmtDur(r.duration) + '</div>' +
      '</div>'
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
  const pending = S.ai.pending && S.ai.pending.id === r.id ? S.ai.pending.kind : null;
  const locked = r.status === 'REFINING' || r.status === 'DRAFT';
  const dis = locked ? ' disabled' : '';
  let out = '<div class="ai">';

  if (locked) out += '<div class="ai-lock">Саммари и главное станут доступны после уточнения текста</div>';
  else if (r.status === 'DRAFT_ONLY') out += '<div class="ai-warn">Текст не проверен — возможны неточности</div>';

  out += '<div class="ai-row">' +
    '<button class="ai-btn ' + (r.summary ? 'on' : '') + '" data-act="ai" data-kind="summary" data-id="' + r.id + '"' + dis + '>' + svg('sparkles', 17) + '<span>Саммари</span></button>' +
    '<button class="ai-btn ' + (r.highlights ? 'on' : '') + '" data-act="ai" data-kind="highlights" data-id="' + r.id + '"' + dis + '>' + svg('list', 17) + '<span>Главное</span></button>' +
  '</div>';

  if ((r.summary || r.highlights) && r.aiHash && r.aiHash !== textHash(r.text)) {
    out += '<div class="ai-stale">Текст изменился после обработки — обновите результат</div>';
  }

  if (pending === 'summary') out += skeleton('Создаём саммари…');
  if (pending === 'highlights') out += skeleton('Выделяем главное…');

  if (r.summary && pending !== 'summary') {
    out += '<div class="ai-card">' +
      '<div class="ai-head"><span>Саммари</span><div class="acts">' +
        '<button data-act="ai-copy" data-kind="summary" data-id="' + r.id + '" aria-label="Копировать">' + svg('copy', 15) + '</button>' +
        '<button data-act="ai-export" data-kind="summary" data-id="' + r.id + '" aria-label="Скачать">' + svg('download', 15) + '</button>' +
        '<button data-act="ai" data-kind="summary" data-id="' + r.id + '" aria-label="Обновить">' + svg('refresh', 15) + '</button>' +
      '</div></div>' +
      '<div class="ai-body">' + esc(r.summary) + '</div></div>';
  }

  if (r.highlights && pending !== 'highlights') {
    const h = r.highlights;
    let list = '<ul>' + (h.points || []).map(function (p) { return '<li>' + esc(p) + '</li>'; }).join('') + '</ul>';
    if (h.tasks && h.tasks.length) {
      list += '<div class="ai-sub"><div class="lbl">Задачи и договорённости</div><ul>' +
        h.tasks.map(function (t) { return '<li>' + esc(t) + '</li>'; }).join('') + '</ul></div>';
    }
    out += '<div class="ai-card">' +
      '<div class="ai-head"><span>Главное</span><div class="acts">' +
        '<button data-act="ai-copy" data-kind="highlights" data-id="' + r.id + '" aria-label="Копировать">' + svg('copy', 15) + '</button>' +
        '<button data-act="ai-export" data-kind="highlights" data-id="' + r.id + '" aria-label="Скачать">' + svg('download', 15) + '</button>' +
        '<button data-act="ai" data-kind="highlights" data-id="' + r.id + '" aria-label="Обновить">' + svg('refresh', 15) + '</button>' +
      '</div></div>' +
      '<div class="ai-body">' + list + '</div></div>';
  }

  const e = S.ai.error;
  if (e && e.id === r.id) {
    out += '<div class="ai-err"><b>Не удалось обработать</b><span>Похоже, пропало соединение. Текст записи не пострадал — попробуйте ещё раз.</span>' +
      '<button data-act="ai" data-kind="' + e.kind + '" data-id="' + r.id + '">Повторить</button></div>';
  }

  return out + '</div>';
}

function skeleton(cap) {
  return '<div class="skel"><div class="cap">' + svg('sparkles', 14) + esc(cap) + '</div><div class="line"></div><div class="line"></div><div class="line"></div></div>';
}

function runAI(kind, id) {
  const r = findRecord(id); if (!r) return;
  if (S.demo.offline) {
    S.ai.pending = null;
    S.ai.error = { id: id, kind: kind };
    renderDetail();
    toast('Нет подключения');
    return;
  }
  S.ai.error = null;
  S.ai.pending = { id: id, kind: kind };
  renderDetail();
  setTimeout(function () {
    const p = S.ai.pending;
    if (!p || p.id !== id || p.kind !== kind) return;
    S.ai.pending = null;
    if (S.demo.aiError) { S.ai.error = { id: id, kind: kind }; renderDetail(); return; }
    if (kind === 'summary') r.summary = summarize(r.text);
    else r.highlights = extractHighlights(r.text);
    r.aiHash = textHash(r.text);
    persistRecords();
    renderDetail();
    toast(kind === 'summary' ? 'Саммари готово' : 'Главное выделено');
  }, 1700);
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
    '<div class="sheet-sub">' + esc(r.title) + ' · ' + fmtDur(r.duration) + '</div>' +
    '<div class="fmt-row">' + ['txt', 'md', 'docx'].map(function (f) {
      return '<button data-act="fmt" data-v="' + f + '" class="' + (S.fmt === f ? 'on' : '') + '">' + f.toUpperCase() + '</button>';
    }).join('') + '</div>' +
    '<div class="sheet-sub" id="fmtHint">' + FMT_HINT[S.fmt] + '</div>' +
    '<button class="btn primary" data-act="export-save" style="margin-top:14px">Сохранить на устройство</button>' +
    '<button class="btn ghost" data-act="export-share">Поделиться файлом</button>'
  );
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
          '<span class="sw" style="background:linear-gradient(145deg,' + p.a2 + ',' + p.a + ')"></span>' +
          '<span class="nm">' + p.name + '</span><span class="chk">✓</span></button>';
      }).join('') + '</div>' +
      '<div class="preview">' +
        '<div class="prev-mic">' + svg('mic', 20) + '</div>' +
        '<div class="prev-lines"><i></i><i></i><i></i></div>' +
      '</div>' +
      '<div class="prev-cap">Превью акцента в интерфейсе</div>' +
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
    '</div>' +
    '<div class="group"><div class="group-title">Анимация записи</div>' +
      '<div class="seg">' + [['waves', 'Волны'], ['bars', 'Спектр']].map(function (o) {
        const cur = s.viz === 'bars' ? 'bars' : 'waves';
        return '<button data-act="viz" data-v="' + o[0] + '" class="' + (cur === o[0] ? 'on' : '') + '">' + o[1] + '</button>';
      }).join('') + '</div>' +
      '<div class="prev-cap" style="text-align:left;margin-top:9px">Видно на экране во время записи</div>' +
    '</div>' +
    '<div class="group"><div class="group-title">Данные</div>' +
      '<button class="rowbtn" data-act="open-trash">' + svg('trash', 17) + 'Корзина' +
        (S.trash.length ? '<span class="val">' + S.trash.length + '</span>' : '') + '</button>' +
      '<button class="rowbtn danger" data-act="clear-history">' + svg('trash', 17) + 'Очистить историю</button>' +
    '</div>' +
    '<div class="ver">ECHOES · прототип 0.1 · данные только на устройстве</div>';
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
    case 'ai-copy': (function () { const r = findRecord(id); if (r) copyText(aiText(r, el.dataset.kind)); })(); break;
    case 'ai-export': exportAI(id, el.dataset.kind); break;

    case 'toggle-sort': smooth(function () { S.sort = S.sort === 'new' ? 'old' : 'new'; renderHistory(); }); toast(S.sort === 'new' ? 'Сначала новые' : 'Сначала старые'); break;
    case 'clear-search': S.q = ''; const si = $('#searchInput'); if (si) si.value = ''; renderHistory(); break;

    case 'theme': smooth(function () { S.settings.theme = v; persistSettings(); applyTheme(); renderSettings(); }); break;
    case 'palette': smooth(function () { S.settings.palette = v; persistSettings(); applyTheme(); renderSettings(); }); toast('Палитра обновлена'); break;
    case 'viz': smooth(function () { S.settings.viz = v; persistSettings(); buildViz(); renderSettings(); if (rec.running) startViz(); }); break;
    case 'open-trash': openTrash(); break;
    case 'restore': (function () {
      const t = S.trash.find(function (x) { return x.id === id; });
      if (!t) return;
      S.trash = S.trash.filter(function (x) { return x.id !== id; });
      const copy = Object.assign({}, t);
      delete copy.deletedAt;
      S.records.unshift(copy);
      persistTrash(); persistRecords();
      renderHistory(); renderHome();
      openTrash();
      toast('Запись восстановлена');
    })(); break;
    case 'purge': S.trash = S.trash.filter(function (x) { return x.id !== id; }); persistTrash(); openTrash(); toast('Удалено навсегда'); break;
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
        renderHistory(); renderHome();
        toast('История очищена');
      } });
      break;

    case 'demo': S.demo[v] = !S.demo[v]; renderPanel(); updateRecUI(); renderHome(); break;
    case 'demo-draft': demoDraft(); break;
    case 'demo-audio-ask': S.settings.audioAsked = false; persistSettings(); toast('Спросим при следующей записи'); break;
    case 'seed-history': S.records = seedRecords().map(function (r) {
      if (!r.status) { r.status = 'FINAL'; r.engine = 'Whisper · облако'; r.revision = 1; }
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
