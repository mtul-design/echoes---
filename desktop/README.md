# ECHOES for Windows

Windows 11 desktop app. WPF is only the native host: the whole interface is rendered by **WebView2 from the same HTML/CSS/JS prototype** (`prototype/ECHOES — десктоп.html`), so the UI stays HTML and modern.

## What works

- Custom HTML titlebar: drag, resize from any edge, minimize, maximize, close dialog, tray.
- History sidebar with a show/hide button next to the ECHOES logo.
- Input switch on the home screen: **Микрофон / Динамики**.
- **Ctrl+M quick dictation:** hold the shortcut, speak, release. A small overlay appears at the bottom of the screen over a dark gradient. The WAV is sent to the configured STT API; the result is copied to the clipboard and pasted into the focused text field when possible.
- Tray icon and `Ctrl+Alt+Space` for opening the normal recording flow.
- Optional start with Windows, working in tray.
- Microphone permission for the HTML recorder.
- Persistent history/settings through WebView2 `localStorage`.
- Export TXT/MD/DOCX to `%USERPROFILE%\Documents\ECHOES`.
- Folder picker for exports.
- All prototype screens except the removed demo panel.

## Configure quick dictation

Open **ECHOES → AI и модели → Распознавание речи → По API** and add an OpenAI-compatible transcription endpoint (Polza, OpenAI or Groq). The shortcut uses the first configured STT connection; if none exists, it can reuse a compatible text API connection.

The key is stored in the local WebView2 profile. `ECHOES_STT_BASE`, `ECHOES_STT_KEY` and `ECHOES_STT_MODEL` environment variables can also be used by advanced setups.

## Build

Requirements:

- Windows 10/11 x64.
- .NET 9 SDK for building.
- Microsoft Edge WebView2 Runtime for running (preinstalled on Windows 11).

```powershell
dotnet build desktop/Echoes.Desktop.sln -c Debug
dotnet run --project desktop/Echoes.Desktop
```

## Publish EXE

```powershell
.\desktop\publish.ps1
```

The script creates a self-contained Windows x64 build:

```text
desktop\dist\win-x64\ECHOES.exe
```

The `Assets` folder must stay next to `ECHOES.exe` (the script copies it).

## Current limits

- The normal in-app live-text flow uses the browser SpeechRecognition API when WebView2 exposes it; otherwise the prototype demo stream is used. Quick dictation is the real API-backed flow.
- System-sound capture depends on WebView2 screen capture; native WASAPI loopback is the next step.
- Local GigaAM/Whisper models are not wired yet.
- AI insights in the detail screen still use the local demo / AI handoff.
- The prototype HTML remains the single source of UI; edits to `prototype/ECHOES — десктоп.html` automatically flow into the app on the next build.

## Data

- WebView2 profile: `%LOCALAPPDATA%\ECHOES\WebView2`
- Exports: `%USERPROFILE%\Documents\ECHOES`
- Startup registry value: `HKCU\Software\Microsoft\Windows\CurrentVersion\Run\ECHOES`
