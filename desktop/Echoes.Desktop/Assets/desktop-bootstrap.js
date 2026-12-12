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
      cursor: grab;
    }
    html[data-echoes-desktop] .titlebar:active {
      cursor: grabbing;
    }
    html[data-echoes-desktop] .titlebar button {
      cursor: pointer;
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

  // Native titlebar: drag anywhere except interactive controls.
  document.addEventListener('mousedown', (event) => {
    if (event.button !== 0) return;
    const titlebar = event.target.closest && event.target.closest('.titlebar');
    if (!titlebar) return;
    if (event.target.closest('button, input, select, textarea, a, [contenteditable="true"]')) return;
    event.preventDefault();
    post({ type: event.detail === 2 ? 'maximize' : 'drag' });
  }, true);

  // Window controls and desktop-only actions are handled natively.
  document.addEventListener('click', (event) => {
    const target = event.target.closest && event.target.closest('[data-act]');
    if (!target) return;
    const act = target.dataset.act;

    if (act === 'win-min') {
      event.preventDefault();
      event.stopImmediatePropagation();
      post({ type: 'minimize' });
      return;
    }
    if (act === 'win-max') {
      event.preventDefault();
      event.stopImmediatePropagation();
      post({ type: 'maximize' });
      return;
    }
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
    }
  }, true);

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

  window.addEventListener('load', () => {
    setTimeout(postWinSettings, 250);
    setTimeout(postSttSettings, 300);
  });
  document.addEventListener('click', (event) => {
    if (event.target.closest && event.target.closest('[data-act="toggle-win"]')) {
      setTimeout(postWinSettings, 0);
    }
    if (event.target.closest && event.target.closest('[data-act]')) {
      setTimeout(postSttSettings, 60);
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
      } else if (data.type === 'toast' && data.text) {
        toast(data.text);
      }
    } catch (e) {
      // The page may still be booting; the next host message will retry.
    }
  });
})();
