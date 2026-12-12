# ECHOES for Windows

Windows 11 desktop app. The native shell is **WinUI 3**, the whole interface is rendered by **WebView2** from the HTML prototype (`prototype/ECHOES — десктоп.html`).

## What works

- Native WinUI 3 window with working move, resize, minimize, maximize and close.
- Custom title bar with the ECHOES logo, history toggle and native caption buttons.
- History sidebar with a show/hide button next to the logo.
- Input switch on the home screen: **Микрофон / Динамики**.
- Recording screen, history, trash, settings, AI/model settings and export screens from the prototype.
- Tray icon and `Ctrl+Alt+Space` to open the recording screen.
- Quick dictation anywhere: hold the assigned key, speak, release. A small pill shows the blinking record dot, timer and the selected waveform/spectrum animation; on release the text is recognized locally, copied to the clipboard and added to the ECHOES history.
- Hotkeys are assigned in **Настройки → Запись**: click the value and press any key or combination. The recording hotkey also supports bare modifiers (for example right Ctrl); the open-recording hotkey needs a modifier + key or a function key.
- Local GigaAM-v3 speech recognition through sherpa-onnx; the model is downloaded once (~215 MB).
- Optional start with Windows, working in tray.
- Microphone permission for the HTML recorder.
- System sound through Windows WASAPI loopback; no screen capture or screen sharing.
- Persistent history/settings through WebView2 `localStorage`.
- Export TXT/MD/DOCX to `%USERPROFILE%\Documents\ECHOES`.
- Folder picker for exports.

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

- The in-app live-text flow uses the browser SpeechRecognition API when WebView2 exposes it; otherwise the prototype demo stream is used.
- Quick dictation uses the local GigaAM-v3 model. The model is downloaded on the first dictation to `%LOCALAPPDATA%\ECHOES\models\gigaam-v3`.
- System-sound transcription follows the selected mode: local GigaAM-v3 in «Встроенная» or an OpenAI-compatible STT endpoint in «По API» (settings or the `ECHOES_STT_BASE` / `ECHOES_STT_KEY` / `ECHOES_STT_MODEL` environment variables). In the built-in mode the loopback stream is cut into 4–6 s pieces at pauses and the text appears live while recording.
- Whisper local models are not wired on desktop yet; the built-in mode always uses GigaAM-v3.
- A bare letter or digit cannot be a global hotkey (it would block typing); add Ctrl/Alt/Shift. Bare modifiers are allowed for quick dictation only.
- Right Ctrl is not received while an elevated window is focused (Windows UIPI restriction).
- AI insights in the detail screen still use the local demo / AI handoff.
- The prototype HTML remains the single source of UI; edits to `prototype/ECHOES — десктоп.html` automatically flow into the app on the next build.

## Data

- WebView2 profile: `%LOCALAPPDATA%\ECHOES\WebView2`
- Local GigaAM-v3 model: `%LOCALAPPDATA%\ECHOES\models\gigaam-v3`
- Exports: `%USERPROFILE%\Documents\ECHOES`
- Startup registry value: `HKCU\Software\Microsoft\Windows\CurrentVersion\Run\ECHOES`
