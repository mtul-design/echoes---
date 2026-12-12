(() => {
  const bridge = window.chrome && window.chrome.webview;
  if (!bridge) return;

  const post = (message) => bridge.postMessage(message);
  const css = `
    html[data-echoes-desktop], html[data-echoes-desktop] body {
      background: var(--bg) !important;
      overflow: hidden !important;
    }
    html[data-echoes-desktop] .desktop {
      display: block !important;
      height: 100dvh !important;
      padding: 0 !important;
      background: var(--bg) !important;
    }
    html[data-echoes-desktop] .window {
      width: 100% !important;
      height: 100dvh !important;
      max-width: none !important;
      max-height: none !important;
      border: 0 !important;
      border-radius: 0 !important;
      box-shadow: none !important;
    }
    html[data-echoes-desktop] .titlebar {
      display: none !important;
    }
  `;

  const applyCss = () => {
    if (document.getElementById('echoes-desktop-css')) return;
    const style = document.createElement('style');
    style.id = 'echoes-desktop-css';
    style.textContent = css;
    (document.head || document.documentElement).appendChild(style);
    document.documentElement.dataset.echoesDesktop = '1';
  };

  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', applyCss, { once: true });
  } else {
    applyCss();
  }

  const postHistoryState = () => {
    try {
      const shell = document.querySelector('.app-body');
      post({ type: 'history-state', hidden: !!(shell && shell.classList.contains('history-hidden')) });
    } catch (e) {
      post({ type: 'history-state', hidden: false });
    }
  };

  // Desktop-only actions are handled by the WinUI host.
  document.addEventListener('click', (event) => {
    const target = event.target.closest && event.target.closest('[data-act]');
    if (!target) return;
    const act = target.dataset.act;

    if (act === 'win-tray' || act === 'win-exit') {
      event.preventDefault();
      event.stopImmediatePropagation();
      try { hideModal(); } catch (e) { /* page not ready */ }
      post({ type: act === 'win-tray' ? 'tray' : 'exit' });
      return;
    }
    if (act === 'pick-folder') {
      event.preventDefault();
      event.stopImmediatePropagation();
      post({ type: 'pick-folder' });
      return;
    }
    if (act === 'capture-dictation' || act === 'capture-main') {
      event.preventDefault();
      event.stopImmediatePropagation();
      startHotkeyCapture(act === 'capture-dictation' ? 'dictation' : 'main');
      return;
    }
    if (act === 'toggle-history') {
      setTimeout(postHistoryState, 0);
    }
  }, true);

  const modifierTokens = {
    ControlLeft: 'lctrl', ControlRight: 'rctrl',
    ShiftLeft: 'lshift', ShiftRight: 'rshift',
    AltLeft: 'lalt', AltRight: 'ralt',
    MetaLeft: 'lwin', MetaRight: 'rwin'
  };
  const codeTokens = {
    Space: 'space', Tab: 'tab', Enter: 'enter', NumpadEnter: 'enter',
    Backspace: 'backspace', Delete: 'delete', Insert: 'insert',
    Home: 'home', End: 'end', PageUp: 'pageup', PageDown: 'pagedown',
    ArrowUp: 'up', ArrowDown: 'down', ArrowLeft: 'left', ArrowRight: 'right',
    Semicolon: ';', Quote: "'", Comma: ',', Period: '.', Slash: '/',
    Backslash: '\\', BracketLeft: '[', BracketRight: ']',
    Minus: '-', Equal: '=', Backquote: '`'
  };
  let hotkeyCapture = null;

  function keyToken(code) {
    if (modifierTokens[code]) return modifierTokens[code];
    if (codeTokens[code]) return codeTokens[code];
    if (/^Key[A-Z]$/.test(code)) return code.slice(3).toLowerCase();
    if (/^Digit[0-9]$/.test(code)) return code.slice(5);
    if (/^Numpad[0-9]$/.test(code)) return 'num' + code.slice(6);
    if (/^F([1-9]|1[0-9]|2[0-4])$/.test(code)) return code.toLowerCase();
    return null;
  }

  function startHotkeyCapture(action) {
    if (hotkeyCapture) return;
    const act = action === 'dictation' ? 'capture-dictation' : 'capture-main';
    const field = document.querySelector('[data-act="' + act + '"]');
    hotkeyCapture = { action: action, field: field, pending: null };
    if (field) {
      field.classList.add('capturing');
      field.textContent = 'Нажмите клавиши…';
    }
    post({ type: 'hotkey-capture-start' });
    window.addEventListener('keydown', onCaptureKeyDown, true);
    window.addEventListener('keyup', onCaptureKeyUp, true);
  }

  function endHotkeyCapture(error) {
    const capture = hotkeyCapture;
    if (!capture) return;
    hotkeyCapture = null;
    window.removeEventListener('keydown', onCaptureKeyDown, true);
    window.removeEventListener('keyup', onCaptureKeyUp, true);
    if (capture.field) capture.field.classList.remove('capturing');
    post({ type: 'hotkey-capture-end' });
    if (error) {
      try { toast(error); } catch (e) { /* page not ready */ }
    }
    try { renderMain(); } catch (e) { /* page not ready */ }
  }

  function assignHotkey(value) {
    const capture = hotkeyCapture;
    if (!capture) return;
    const mainToken = String(value).split('+').pop();
    if (capture.action === 'main' && /^(l|r)(ctrl|alt|shift|win)$/.test(mainToken)) {
      endHotkeyCapture('Для открытия записи нужна обычная клавиша с модификаторами.');
      return;
    }
    const other = capture.action === 'dictation' ? S.settings.win.mainHotkey : S.settings.win.dictationKey;
    if (value === other) {
      endHotkeyCapture('Эта комбинация уже назначена другому действию.');
      return;
    }
    try {
      if (capture.action === 'dictation') S.settings.win.dictationKey = value;
      else S.settings.win.mainHotkey = value;
      persistSettings();
    } catch (e) {
      endHotkeyCapture('Не удалось сохранить горячую клавишу');
      return;
    }
    endHotkeyCapture('');
    setTimeout(postWinSettings, 0);
  }

  function onCaptureKeyDown(event) {
    if (!hotkeyCapture) return;
    event.preventDefault();
    event.stopPropagation();
    if (event.key === 'Escape') {
      event.stopImmediatePropagation();
      endHotkeyCapture('');
      return;
    }
    if (event.repeat) return;
    const token = keyToken(event.code);
    if (!token) return;

    const modifiers = [];
    if (event.ctrlKey) modifiers.push('ctrl');
    if (event.altKey) modifiers.push('alt');
    if (event.shiftKey) modifiers.push('shift');
    if (event.metaKey) modifiers.push('win');

    const own = token.length > 1 && token.slice(-4) === 'ctrl' ? 'ctrl' :
                token.length > 1 && token.slice(-3) === 'alt' ? 'alt' :
                token.length > 1 && token.slice(-5) === 'shift' ? 'shift' :
                token.length > 1 && token.slice(-3) === 'win' ? 'win' : null;

    if (own) {
      const others = modifiers.filter((value) => value !== own);
      if (others.length) {
        assignHotkey(others.concat(token).join('+'));
      } else {
        hotkeyCapture.pending = token;
        if (hotkeyCapture.field) hotkeyCapture.field.textContent = '…';
      }
      return;
    }

    const isFunction = /^f([1-9]|1[0-9]|2[0-4])$/.test(token);
    if (!modifiers.length && !isFunction) {
      endHotkeyCapture('Для буквенной клавиши добавьте Ctrl, Alt или Shift.');
      return;
    }
    assignHotkey(modifiers.concat(token).join('+'));
  }

  function onCaptureKeyUp(event) {
    if (!hotkeyCapture) return;
    event.preventDefault();
    event.stopPropagation();
    const token = keyToken(event.code);
    if (!hotkeyCapture.pending || token !== hotkeyCapture.pending) return;

    const pending = hotkeyCapture.pending;
    hotkeyCapture.pending = null;
    if (hotkeyCapture.action === 'main') {
      endHotkeyCapture('Для открытия записи нужна комбинация со второй клавишей.');
      return;
    }
    assignHotkey(pending);
  }

  const postWinSettings = () => {
    try {
      const raw = localStorage.getItem('echoes.desktop.v2.settings');
      const settings = raw ? JSON.parse(raw) : {};
      post({ type: 'win-settings', settings: settings.win || {} });
    } catch (e) {
      post({ type: 'win-settings', settings: {} });
    }
  };

  const postSttSettings = () => {
    try {
      const raw = localStorage.getItem('echoes.desktop.v2.settings');
      const settings = raw ? JSON.parse(raw) : {};
      const stt = JSON.parse(localStorage.getItem('echoes.desktop.v2.ai.stt') || '[]');
      const text = JSON.parse(localStorage.getItem('echoes.desktop.v2.ai.text') || '[]');
      post({
        type: 'stt-settings',
        settings: {
          mode: settings.sttMode || 'builtin',
          lang: settings.lang || 'auto',
          model: settings.sttModel || '',
          stt,
          text
        }
      });
    } catch (e) {
      post({ type: 'stt-settings', settings: {} });
    }
  };

  const postOverlaySettings = () => {
    try {
      const raw = localStorage.getItem('echoes.desktop.v2.settings');
      const settings = raw ? JSON.parse(raw) : {};
      post({
        type: 'overlay-settings',
        viz: settings.viz === 'bars' ? 'bars' : 'waves',
        palette: settings.palette || document.documentElement.dataset.palette || 'lavender'
      });
    } catch (e) {
      post({ type: 'overlay-settings', viz: 'waves', palette: 'lavender' });
    }
  };

  window.addEventListener('load', () => {
    setTimeout(postWinSettings, 250);
    setTimeout(postSttSettings, 300);
    setTimeout(postOverlaySettings, 310);
    setTimeout(postHistoryState, 350);
  });

  document.addEventListener('click', (event) => {
    if (event.target.closest && event.target.closest('[data-act="toggle-win"]')) {
      setTimeout(postWinSettings, 0);
    }
    if (event.target.closest && event.target.closest('[data-act]')) {
      setTimeout(postSttSettings, 60);
      setTimeout(postOverlaySettings, 60);
    }
  });

  bridge.addEventListener('message', (event) => {
    const data = event.data || {};
    try {
      if (data.type === 'hotkey' || data.type === 'new-recording') {
        if (rec && rec.running) nav('rec');
        else startRecording();
      } else if (data.type === 'open-settings') {
        nav('settings');
      } else if (data.type === 'folder' && data.folder) {
        S.settings.win.folder = data.folder;
        persistSettings();
        if (ui.view === 'settings') renderMain();
        toast('Папка записей обновлена');
      } else if (data.type === 'audio-level') {
        rec.nativeLevel = Number(data.level) || 0;
      } else if (data.type === 'dictation-result' && data.text) {
        const text = String(data.text).trim();
        if (!text) return;
        try {
          const iso = new Date().toISOString();
          let title = 'Быстрая диктовка';
          try { title = autoTitle(text) || title; } catch (e) { /* page not ready */ }
          const item = normalizeRecord({
            id: 'd' + Date.now(),
            title: title,
            createdAt: iso,
            duration: Math.max(1, Math.round(Number(data.duration) || 1)),
            audio: false,
            source: 'mic',
            text: text,
            status: 'FINAL',
            engine: 'GigaAM · локально',
            revision: 1,
            summary: null,
            highlights: null
          });
          S.records.unshift(item);
          persistRecords();
          if (document.hasFocus()) nav('detail', item.id);
          else renderMain();
          toast(data.copied === false ? 'Добавлено в историю' : 'Текст скопирован и добавлен в историю');
        } catch (e) {
          try { toast('Текст скопирован'); } catch (e2) { /* page not ready */ }
        }
      } else if (data.type === 'toast' && data.text) {
        toast(data.text);
      }
    } catch (e) {
      // The page may still be booting; the next host message will retry.
    }
  });
})();
