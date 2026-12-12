using System.Collections.Concurrent;
using System.Diagnostics;
using System.IO;
using System.Runtime.InteropServices;
using System.Text.Json;
using Echoes.Desktop.Audio;
using Echoes.Desktop.Dictation;
using Microsoft.UI;
using Microsoft.UI.Windowing;
using Microsoft.UI.Xaml;
using Microsoft.UI.Xaml.Controls;
using Microsoft.Web.WebView2.Core;
using Microsoft.Win32;
using Windows.Graphics;
using Windows.Storage.Pickers;
using WinRT.Interop;

namespace Echoes.Desktop;

public sealed partial class MainWindow : Window
{
    private const int DwmwaUseImmersiveDarkMode = 20;
    private const int DwmwaWindowCornerPreference = 33;
    private const string RunKey = @"Software\Microsoft\Windows\CurrentVersion\Run";

    [DllImport("user32.dll")]
    private static extern bool SetForegroundWindow(IntPtr hWnd);

    [DllImport("user32.dll")]
    private static extern bool IsWindowVisible(IntPtr hWnd);

    [DllImport("user32.dll")]
    private static extern bool IsIconic(IntPtr hWnd);

    [DllImport("user32.dll")]
    private static extern uint GetDpiForWindow(IntPtr hWnd);

    [DllImport("dwmapi.dll")]
    private static extern int DwmSetWindowAttribute(IntPtr hwnd, int attribute, ref int value, int size);

    private readonly bool _startMinimized;
    private readonly string _assetsDir;
    private readonly GlobalHotkeys _hotkeys = new();
    private readonly PushToTalk _pushToTalk = new();
    private readonly LocalStt _localStt = new();
    private string _exportDir;
    private AppWindow? _appWindow;
    private IntPtr _hwnd;
    private bool _loaded;
    private bool _trayEnabled = true;
    private bool? _startupState;
    private bool _allowClose;
    private bool _webReady;
    private SttSettings? _sttSettings;
    private SystemAudioSession? _systemAudio;
    private SystemChunkWorker? _systemChunks;
    private DictationOverlay? _dictationOverlay;
    private DictationSession? _dictationSession;
    private CancellationTokenSource? _dictationCancellation;
    private readonly Stopwatch _dictationWatch = new();
    private readonly List<object> _pendingDictationResults = new();
    private bool _dictationBusy;
    private bool _modelDownloadNotified;
    private string _dictationKeySetting = "rctrl";
    private string _mainHotkeySetting = "ctrl+alt+space";
    private string _mainHotkeyLabel = "Ctrl + Alt + Space";
    private uint _mainHotkeyModifiers = PushToTalk.ModCtrl | PushToTalk.ModAlt;
    private uint _mainHotkeyKey = 0x20;
    private bool _hotkeyCaptureActive;

    public MainWindow()
    {
        DesktopLog.Write("MainWindow ctor");
        InitializeComponent();

        ExtendsContentIntoTitleBar = true;
        SetTitleBar(DragRegion);

        _startMinimized = Environment.GetCommandLineArgs()
            .Any(arg => string.Equals(arg, "--minimized", StringComparison.OrdinalIgnoreCase));
        var appDirectory = Path.GetDirectoryName(Environment.ProcessPath);
        _assetsDir = Path.Combine(
            string.IsNullOrWhiteSpace(appDirectory) ? AppContext.BaseDirectory : appDirectory,
            "Assets");
        _exportDir = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.MyDocuments), "ECHOES");
        Directory.CreateDirectory(_exportDir);

        _hotkeys.HotkeyPressed += OnHotkeyPressed;
        _pushToTalk.Pressed += OnPushToTalkPressed;
        _pushToTalk.Released += OnPushToTalkReleased;
        _pushToTalk.Cancelled += OnPushToTalkCancelled;
        AppWindow.Closing += OnAppWindowClosing;
        Closed += OnClosed;
    }

    private async void RootGrid_Loaded(object sender, RoutedEventArgs e)
    {
        if (_loaded) return;
        _loaded = true;
        DesktopLog.Write("RootGrid loaded");

        _appWindow = AppWindow;
        _hwnd = WindowNative.GetWindowHandle(this);
        ConfigureWindow();
        SetupTray();
        RegisterHotkeys();

        try
        {
            _dictationOverlay = new DictationOverlay();
        }
        catch (Exception ex)
        {
            DesktopLog.Write("Dictation overlay failed: " + ex);
        }

        if (!_pushToTalk.Start())
        {
            ShowTrayBalloon("Диктовка недоступна", "Не удалось перехватить правый Ctrl.");
        }

        try
        {
            await InitializeWebViewAsync();
            DesktopLog.Write("WebView initialized");
        }
        catch (Exception ex)
        {
            DesktopLog.Write("WebView init failed: " + ex);
            Splash.Visibility = Visibility.Visible;
            SplashStatus.Text = "Не удалось запустить WebView2. Установите Microsoft Edge WebView2 Runtime.";
        }
    }

    private void ConfigureWindow()
    {
        if (_appWindow == null) return;

        _appWindow.Title = "ECHOES";
        try
        {
            _appWindow.SetIcon(Path.Combine(_assetsDir, "echoes.ico"));
        }
        catch
        {
            // The window still works without an icon.
        }

        _appWindow.TitleBar.ButtonBackgroundColor = Colors.Transparent;
        _appWindow.TitleBar.ButtonInactiveBackgroundColor = Colors.Transparent;
        _appWindow.TitleBar.ButtonForegroundColor = Colors.White;
        _appWindow.TitleBar.ButtonInactiveForegroundColor = ColorHelper.FromArgb(160, 255, 255, 255);
        _appWindow.TitleBar.ButtonHoverBackgroundColor = ColorHelper.FromArgb(40, 255, 255, 255);
        _appWindow.TitleBar.ButtonPressedBackgroundColor = ColorHelper.FromArgb(60, 255, 255, 255);

        ApplyNativeChrome();

        var scale = _hwnd == IntPtr.Zero ? 1.0 : GetDpiForWindow(_hwnd) / 96.0;
        if (scale <= 0) scale = 1.0;

        var area = DisplayArea.GetFromWindowId(_appWindow.Id, DisplayAreaFallback.Primary).WorkArea;
        var width = Math.Min((int)(1240 * scale), Math.Max(760, area.Width - 80));
        var height = Math.Min((int)(820 * scale), Math.Max(560, area.Height - 80));
        var x = area.X + Math.Max(0, (area.Width - width) / 2);
        var y = area.Y + Math.Max(0, (area.Height - height) / 2);
        _appWindow.MoveAndResize(new RectInt32(x, y, width, height));
    }

    private void ApplyNativeChrome()
    {
        if (_hwnd == IntPtr.Zero) return;
        var corner = 2;
        DwmSetWindowAttribute(_hwnd, DwmwaWindowCornerPreference, ref corner, sizeof(int));
        var dark = 1;
        DwmSetWindowAttribute(_hwnd, DwmwaUseImmersiveDarkMode, ref dark, sizeof(int));
    }

    private async Task InitializeWebViewAsync()
    {
        var userData = Path.Combine(
            Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData),
            "ECHOES",
            "WebView2");
        Directory.CreateDirectory(userData);
        Directory.CreateDirectory(_assetsDir);
        var htmlPath = Path.Combine(_assetsDir, "echoes.html");
        DesktopLog.Write($"Assets dir={_assetsDir} exists={Directory.Exists(_assetsDir)} html={File.Exists(htmlPath)} size={(File.Exists(htmlPath) ? new FileInfo(htmlPath).Length : 0)}");

        var environment = await CoreWebView2Environment.CreateWithOptionsAsync(null, userData, null);
        await Browser.EnsureCoreWebView2Async(environment);

        var core = Browser.CoreWebView2;
        Browser.DefaultBackgroundColor = ColorHelper.FromArgb(255, 8, 9, 14);

        core.Settings.AreDefaultContextMenusEnabled = false;
        core.Settings.AreBrowserAcceleratorKeysEnabled = false;
        core.Settings.IsStatusBarEnabled = false;
        core.Settings.IsZoomControlEnabled = false;
        core.Settings.IsSwipeNavigationEnabled = false;
#if DEBUG
        core.Settings.AreDevToolsEnabled = true;
#else
        core.Settings.AreDevToolsEnabled = false;
#endif

        core.SetVirtualHostNameToFolderMapping("echoes.local", _assetsDir, CoreWebView2HostResourceAccessKind.Allow);
        core.PermissionRequested += OnPermissionRequested;
        core.DownloadStarting += OnDownloadStarting;
        core.WebMessageReceived += OnWebMessageReceived;
        core.NavigationCompleted += OnNavigationCompleted;
        core.NewWindowRequested += (_, args) => args.Handled = true;

        var bootstrapPath = Path.Combine(_assetsDir, "desktop-bootstrap.js");
        if (File.Exists(bootstrapPath))
        {
            var bootstrap = await File.ReadAllTextAsync(bootstrapPath);
            await core.AddScriptToExecuteOnDocumentCreatedAsync(bootstrap);
        }

        core.Navigate("https://echoes.local/echoes.html");
    }

    private void OnNavigationCompleted(object? sender, CoreWebView2NavigationCompletedEventArgs e)
    {
        Splash.Visibility = Visibility.Collapsed;
        _webReady = e.IsSuccess;

        if (!e.IsSuccess)
        {
            Splash.Visibility = Visibility.Visible;
            SplashStatus.Text = "Не удалось загрузить интерфейс ECHOES. Код ошибки: " + e.WebErrorStatus;
            DesktopLog.Write("Navigation failed: " + e.WebErrorStatus);
            return;
        }

        DesktopLog.Write("Navigation completed");
        FlushDictationResults();

        if (_startMinimized) HideToTray(false);
    }

    private void OnPermissionRequested(object? sender, CoreWebView2PermissionRequestedEventArgs e)
    {
        if (e.PermissionKind == CoreWebView2PermissionKind.Microphone ||
            e.PermissionKind == CoreWebView2PermissionKind.ClipboardRead)
        {
            e.State = CoreWebView2PermissionState.Allow;
        }
    }

    private void OnDownloadStarting(object? sender, CoreWebView2DownloadStartingEventArgs e)
    {
        try
        {
            Directory.CreateDirectory(_exportDir);
            var name = Path.GetFileName(e.ResultFilePath);
            if (string.IsNullOrWhiteSpace(name)) name = "ECHOES-export";
            foreach (var invalid in Path.GetInvalidFileNameChars()) name = name.Replace(invalid, '_');

            var target = UniquePath(Path.Combine(_exportDir, name));
            e.ResultFilePath = target;
            e.Handled = true;

            e.DownloadOperation.StateChanged += (_, _) =>
            {
                if (e.DownloadOperation.State == CoreWebView2DownloadState.Completed)
                {
                    ShowTrayBalloon("Файл сохранён", target);
                }
            };
        }
        catch
        {
            e.Handled = false;
        }
    }

    private void OnWebMessageReceived(object? sender, CoreWebView2WebMessageReceivedEventArgs e)
    {
        try
        {
            using var doc = JsonDocument.Parse(e.WebMessageAsJson);
            var root = doc.RootElement;
            var type = root.TryGetProperty("type", out var typeElement) ? typeElement.GetString() : null;

            switch (type)
            {
                case "history-state":
                    if (root.TryGetProperty("hidden", out var hidden))
                    {
                        UpdateHistoryButton(hidden.ValueKind == JsonValueKind.True);
                    }
                    break;
                case "tray":
                    HideToTray(true);
                    break;
                case "exit":
                    ExitApplication();
                    break;
                case "pick-folder":
                    _ = PickExportFolderAsync();
                    break;
                case "win-settings":
                    if (root.TryGetProperty("settings", out var settings)) ApplyDesktopSettings(settings);
                    break;
                case "stt-settings":
                    if (root.TryGetProperty("settings", out var sttSettings))
                    {
                        _sttSettings = SttConfigResolver.Parse(sttSettings);
                        DesktopLog.Write($"STT settings: stt={_sttSettings?.Stt?.Count ?? 0}, text={_sttSettings?.Text?.Count ?? 0}");
                    }
                    break;
                case "overlay-settings":
                    var viz = root.TryGetProperty("viz", out var vizElement) ? vizElement.GetString() : null;
                    var palette = root.TryGetProperty("palette", out var paletteElement) ? paletteElement.GetString() : null;
                    _dictationOverlay?.SetStyle(viz, palette);
                    DesktopLog.Write($"Overlay style: viz={viz}, palette={palette}");
                    break;
                case "hotkey-capture-start":
                    _hotkeyCaptureActive = true;
                    _pushToTalk.Pause();
                    _hotkeys.Suspend();
                    DesktopLog.Write("Hotkey capture: start");
                    break;
                case "hotkey-capture-end":
                    _hotkeyCaptureActive = false;
                    _pushToTalk.Resume();
                    RegisterCurrentMainHotkey();
                    DesktopLog.Write("Hotkey capture: end");
                    break;                case "system-audio-start":
                    StartSystemAudio();
                    break;
                case "system-audio-stop":
                    _ = StopSystemAudioAsync();
                    break;
                case "system-audio-cancel":
                    CancelSystemAudio();
                    break;
            }
        }
        catch
        {
            // Malformed host messages must not break the UI.
        }
    }

    private void UpdateHistoryButton(bool hidden)
    {
        HistoryIcon.Symbol = hidden ? Symbol.ClosePane : Symbol.OpenPane;
        var label = hidden ? "Показать историю" : "Скрыть историю";
        ToolTipService.SetToolTip(HistoryButton, label);
        Microsoft.UI.Xaml.Automation.AutomationProperties.SetName(HistoryButton, label);
    }

    private async void HistoryButton_Click(object sender, RoutedEventArgs e)
    {
        if (!_webReady || Browser.CoreWebView2 == null) return;
        try
        {
            await Browser.CoreWebView2.ExecuteScriptAsync(
                "document.getElementById('historyToggle')?.click();");
        }
        catch
        {
            // The page can be between navigations.
        }
    }

    private void StartSystemAudio()
    {
        if (_systemAudio != null) return;

        var chunked = !string.Equals(_sttSettings?.Mode, "api", StringComparison.OrdinalIgnoreCase);
        var session = new SystemAudioSession(chunked);
        var chunks = chunked ? new SystemChunkWorker(_localStt, OnSystemAudioChunkText) : null;
        session.LevelChanged += OnSystemAudioLevel;
        if (chunks != null) session.ChunkReady += chunks.Add;

        try
        {
            session.Start();
            _systemAudio = session;
            _systemChunks = chunks;
            DesktopLog.Write($"System audio capture started: {session.DeviceName} · {session.Format}{(chunked ? " · chunks" : "")}");
            SendToWeb(new { type = "system-audio-started", device = session.DeviceName });
        }
        catch (Exception ex)
        {
            session.LevelChanged -= OnSystemAudioLevel;
            if (chunks != null) session.ChunkReady -= chunks.Add;
            session.Dispose();
            chunks?.Cancel();
            DesktopLog.Write("System audio failed: " + ex.Message);
            SendToWeb(new { type = "system-audio-error", error = "Не удалось открыть системный звук: " + ex.Message });
        }
    }

    private void OnSystemAudioLevel(double level)
    {
        DispatcherQueue.TryEnqueue(() => SendToWeb(new { type = "audio-level", level }));
    }

    private void OnSystemAudioChunkText(string text)
    {
        DispatcherQueue.TryEnqueue(() => SendToWeb(new { type = "system-audio-chunk", text }));
    }

    private async Task StopSystemAudioAsync()
    {
        var session = _systemAudio;
        var chunks = _systemChunks;
        _systemAudio = null;
        _systemChunks = null;
        if (session == null)
        {
            SendToWeb(new { type = "system-audio-result", text = "" });
            return;
        }

        session.LevelChanged -= OnSystemAudioLevel;
        DesktopLog.Write($"System audio stop: {session.DeviceName}");
        string? wavPath = null;
        try
        {
            wavPath = session.Stop();
        }
        catch (Exception ex)
        {
            DesktopLog.Write("System audio stop failed: " + ex.Message);
        }
        finally
        {
            session.Dispose();
        }

        if (chunks != null)
        {
            session.ChunkReady -= chunks.Add;
            var text = "";
            try
            {
                text = await chunks.CompleteAsync();
            }
            catch (Exception ex)
            {
                DesktopLog.Write("System audio chunks failed: " + ex.Message);
            }

            if (!string.IsNullOrWhiteSpace(text))
            {
                SendToWeb(new { type = "system-audio-result", text });
            }
            else if (chunks.Processed == 0)
            {
                SendToWeb(new
                {
                    type = "system-audio-error",
                    error = "Системный звук не записался. Проверьте, что звук воспроизводится, и повторите."
                });
            }
            else
            {
                SendToWeb(new { type = "system-audio-error", error = "Речь не распознана." });
            }

            return;
        }

        if (string.IsNullOrWhiteSpace(wavPath) || !File.Exists(wavPath) || new FileInfo(wavPath).Length < 2048)
        {
            DesktopLog.Write("System audio empty");
            SendToWeb(new
            {
                type = "system-audio-error",
                error = "Системный звук не записался. Проверьте, что звук воспроизводится, и повторите."
            });
            return;
        }

        DesktopLog.Write($"System audio ready, bytes={new FileInfo(wavPath).Length}");
        var config = ResolveSttConfig();
        if (config == null)
        {
            SendToWeb(new
            {
                type = "system-audio-error",
                error = "API распознавания не настроен. Откройте ECHOES → AI и модели."
            });
            return;
        }

        try
        {
            DesktopLog.Write($"System STT request: {config.BaseUrl} model={config.Model}");
            var text = await SttClient.TranscribeAsync(wavPath, config, CancellationToken.None);
            DesktopLog.Write($"System STT result length={text.Length}");
            if (string.IsNullOrWhiteSpace(text))
            {
                SendToWeb(new { type = "system-audio-error", error = "Речь не распознана." });
                return;
            }

            SendToWeb(new { type = "system-audio-result", text });
        }
        catch (SttException ex)
        {
            DesktopLog.Write("System STT error: " + ex.Message);
            SendToWeb(new { type = "system-audio-error", error = ex.Message });
        }
        catch (Exception ex)
        {
            DesktopLog.Write("System STT exception: " + ex);
            SendToWeb(new { type = "system-audio-error", error = "Не удалось распознать системный звук: " + ex.Message });
        }
        finally
        {
            TryDelete(wavPath);
        }
    }

    private void CancelSystemAudio()
    {
        var session = _systemAudio;
        var chunks = _systemChunks;
        _systemAudio = null;
        _systemChunks = null;
        if (session != null)
        {
            session.LevelChanged -= OnSystemAudioLevel;
            if (chunks != null) session.ChunkReady -= chunks.Add;
            session.Dispose();
            DesktopLog.Write("System audio cancelled");
        }

        chunks?.Cancel();
    }

    private void SetupTray()
    {
        try
        {
            Tray.LeftClickCommand = new DelegateCommand(ShowFromTray);
            Tray.DoubleClickCommand = new DelegateCommand(ShowFromTray);
            Tray.ForceCreate();
        }
        catch (Exception ex)
        {
            DesktopLog.Write("Tray failed: " + ex.Message);
        }

        if (_startMinimized)
        {
            ShowTrayBalloon("ECHOES запущен", $"{_mainHotkeyLabel} — открыть запись.");
        }
    }

    private void RegisterHotkeys()
    {
        if (_hwnd == IntPtr.Zero) return;
        var spec = ParseHotkey(_mainHotkeySetting);
        if (!spec.Valid)
        {
            spec = ParseHotkey("ctrl+alt+space");
            _mainHotkeySetting = "ctrl+alt+space";
        }

        _mainHotkeyModifiers = spec.Modifiers;
        _mainHotkeyKey = spec.Key;
        _mainHotkeyLabel = spec.Label;
        if (!RegisterCurrentMainHotkey())
        {
            ShowTrayBalloon("Горячая клавиша недоступна", $"Сочетание {_mainHotkeyLabel} уже занято.");
        }
    }

    private bool RegisterCurrentMainHotkey()
    {
        if (_hwnd == IntPtr.Zero) return false;
        var registered = _hotkeys.Register(_hwnd, ToRegisterModifiers(_mainHotkeyModifiers), _mainHotkeyKey);
        DesktopLog.Write($"Main hotkey {_mainHotkeyLabel}: {registered}");
        return registered;
    }

    private void OnHotkeyPressed(int id)
    {
        DispatcherQueue.TryEnqueue(() =>
        {
            if (id != GlobalHotkeys.MainHotkeyId) return;
            ShowFromTray();
            SendToWeb(new { type = "hotkey" });
        });
    }

    private void OnPushToTalkPressed()
    {
        if (_dictationBusy) return;

        _dictationBusy = true;
        _dictationCancellation = new CancellationTokenSource();
        _dictationWatch.Restart();

        var session = new DictationSession();
        session.LevelChanged += OnDictationLevel;
        try
        {
            session.Start();
        }
        catch (Exception ex)
        {
            session.LevelChanged -= OnDictationLevel;
            session.Dispose();
            _dictationBusy = false;
            _dictationCancellation.Dispose();
            _dictationCancellation = null;
            DesktopLog.Write("Dictation mic failed: " + ex.Message);
            ShowTrayBalloon("Диктовка недоступна", "Не удалось открыть микрофон: " + ex.Message);
            return;
        }

        _dictationSession = session;
        ShowOverlay(overlay => overlay.BeginListening());
        DesktopLog.Write("Dictation: recording started");
    }

    private async void OnPushToTalkReleased()
    {
        var session = _dictationSession;
        if (session == null) return;
        _dictationSession = null;
        session.LevelChanged -= OnDictationLevel;
        _dictationWatch.Stop();

        _dictationOverlay?.Dismiss();

        var cancellation = _dictationCancellation;
        var duration = Math.Clamp((int)Math.Round(_dictationWatch.Elapsed.TotalSeconds), 1, 3600);
        var status = new Action<string, string>((title, _) =>
        {
            if (!_modelDownloadNotified && title.StartsWith("Скачиваем", StringComparison.Ordinal))
            {
                _modelDownloadNotified = true;
                ShowTrayBalloon("Первый запуск диктовки", "Скачиваем модель GigaAM-v3 (215 МБ, один раз).");
            }
        });
        var progress = new Action<double>(_ => { });

        try
        {
            var wav = session.Stop();
            if (string.IsNullOrWhiteSpace(wav) || !File.Exists(wav) || new FileInfo(wav).Length < 4096)
            {
                DesktopLog.Write("Dictation too short");
                ShowTrayBalloon("Диктовка", "Запись слишком короткая.");
                return;
            }

            DesktopLog.Write($"Dictation: audio ready, bytes={new FileInfo(wav).Length}");
            DesktopLog.Write("Dictation: STT start");
            var text = await _localStt.TranscribeAsync(
                wav,
                status,
                progress,
                cancellation?.Token ?? CancellationToken.None);

            if (cancellation?.IsCancellationRequested == true) return;
            DesktopLog.Write($"Dictation: STT done, length={text.Length}");
            if (string.IsNullOrWhiteSpace(text))
            {
                DesktopLog.Write("Dictation empty");
                ShowTrayBalloon("Диктовка", "Речь не распознана.");
                return;
            }

            var copied = TextDelivery.TryCopy(text);
            DesktopLog.Write($"Dictation: clipboard={copied}");
            SendDictationResult(new { type = "dictation-result", text, duration, copied });
            if (!copied)
            {
                DesktopLog.Write("Dictation clipboard failed");
                ShowTrayBalloon("Диктовка", "Не удалось скопировать текст, но он добавлен в историю.");
            }
            else if (!IsWindowVisible(_hwnd) || IsIconic(_hwnd))
            {
                ShowTrayBalloon("Скопировано в буфер", Shorten(text, 120));
            }

            DesktopLog.Write($"Dictation done: length={text.Length}, copied={copied}");
        }
        catch (OperationCanceledException)
        {
            // Cancelled while the model was loading or downloading.
        }
        catch (Exception ex)
        {
            DesktopLog.Write("Dictation failed: " + ex);
            ShowTrayBalloon("Диктовка не удалась", ex.Message);
        }
        finally
        {
            session.DeleteFile();
            session.Dispose();
            cancellation?.Dispose();
            if (ReferenceEquals(_dictationCancellation, cancellation)) _dictationCancellation = null;
            _dictationBusy = false;
        }
    }

    private void OnPushToTalkCancelled()
    {
        var session = _dictationSession;
        if (session == null)
        {
            _dictationOverlay?.Dismiss();
            return;
        }

        _dictationCancellation?.Cancel();
        _dictationSession = null;
        session.LevelChanged -= OnDictationLevel;
        try { session.Stop(); } catch { }
        session.DeleteFile();
        session.Dispose();
        _dictationWatch.Stop();

        _dictationBusy = false;
        _dictationCancellation?.Dispose();
        _dictationCancellation = null;
        _dictationOverlay?.Dismiss();
        DesktopLog.Write("Dictation cancelled");
    }

    private void OnDictationLevel(double level)
    {
        DispatcherQueue.TryEnqueue(() => _dictationOverlay?.SetLevel(level));
    }

    private void SendDictationResult(object message)
    {
        if (_webReady)
        {
            SendToWeb(message);
            DesktopLog.Write("Dictation: journal message sent");
            return;
        }

        lock (_pendingDictationResults)
        {
            _pendingDictationResults.Add(message);
        }
        DesktopLog.Write("Dictation: journal message queued");
    }

    private void FlushDictationResults()
    {
        List<object> pending;
        lock (_pendingDictationResults)
        {
            if (_pendingDictationResults.Count == 0) return;
            pending = new List<object>(_pendingDictationResults);
            _pendingDictationResults.Clear();
        }

        foreach (var message in pending)
        {
            SendToWeb(message);
        }
        DesktopLog.Write($"Dictation: journal flushed ({pending.Count})");
    }

    private void ShowOverlay(Action<DictationOverlay> update)
    {
        var overlay = _dictationOverlay;
        if (overlay == null) return;
        if (!DispatcherQueue.HasThreadAccess)
        {
            DispatcherQueue.TryEnqueue(() => ShowOverlay(update));
            return;
        }

        try
        {
            update(overlay);
        }
        catch (Exception ex)
        {
            DesktopLog.Write("Overlay update failed: " + ex.Message);
        }
    }

    private void TrayOpen_Click(object sender, RoutedEventArgs e) => ShowFromTray();

    private void TrayRecord_Click(object sender, RoutedEventArgs e)
    {
        ShowFromTray();
        SendToWeb(new { type = "new-recording" });
    }

    private void TraySettings_Click(object sender, RoutedEventArgs e)
    {
        ShowFromTray();
        SendToWeb(new { type = "open-settings" });
    }

    private void TrayExit_Click(object sender, RoutedEventArgs e) => ExitApplication();

    private SttConfig? ResolveSttConfig()
    {
        var fromUi = SttConfigResolver.Resolve(_sttSettings);
        if (fromUi != null) return fromUi;

        var baseUrl = Environment.GetEnvironmentVariable("ECHOES_STT_BASE");
        var key = Environment.GetEnvironmentVariable("ECHOES_STT_KEY");
        if (string.IsNullOrWhiteSpace(baseUrl) || string.IsNullOrWhiteSpace(key)) return null;

        return new SttConfig
        {
            BaseUrl = baseUrl.Trim(),
            Key = key.Trim(),
            Model = Environment.GetEnvironmentVariable("ECHOES_STT_MODEL") ?? "whisper-1",
            Language = "ru"
        };
    }

    private void ShowFromTray()
    {
        try
        {
            AppWindow.Show();
            AppWindow.IsShownInSwitchers = true;
            Activate();
            if (_hwnd != IntPtr.Zero) SetForegroundWindow(_hwnd);
        }
        catch (Exception ex)
        {
            DesktopLog.Write("ShowFromTray failed: " + ex.Message);
        }
    }

    private void HideToTray(bool showBalloon)
    {
        try
        {
            AppWindow.Hide();
            AppWindow.IsShownInSwitchers = false;
        }
        catch (Exception ex)
        {
            DesktopLog.Write("HideToTray failed: " + ex.Message);
        }

        if (showBalloon)
        {
            ShowTrayBalloon("ECHOES свёрнут в трей", $"{_mainHotkeyLabel} — открыть запись.");
        }
    }

    private void ShowTrayBalloon(string title, string text)
    {
        try
        {
            Tray.ShowNotification(title, text);
        }
        catch
        {
            // Notifications are optional.
        }
    }

    private void ExitApplication()
    {
        _allowClose = true;
        Close();
    }

    private void OnAppWindowClosing(AppWindow sender, AppWindowClosingEventArgs args)
    {
        if (_allowClose) return;
        if (_trayEnabled)
        {
            args.Cancel = true;
            HideToTray(true);
        }
    }

    private void ApplyDesktopSettings(JsonElement settings)
    {
        if (settings.TryGetProperty("tray", out var tray))
        {
            _trayEnabled = tray.ValueKind != JsonValueKind.False;
        }

        if (settings.TryGetProperty("startup", out var startup))
        {
            ApplyStartup(startup.ValueKind == JsonValueKind.True);
        }

        if (settings.TryGetProperty("folder", out var folder))
        {
            var value = folder.GetString();
            if (!string.IsNullOrWhiteSpace(value)) SetExportFolder(value);
        }

        if (settings.TryGetProperty("dictationKey", out var dictationKey))
        {
            ApplyDictationHotkey(dictationKey.GetString());
        }

        if (settings.TryGetProperty("mainHotkey", out var mainHotkey))
        {
            ApplyMainHotkey(mainHotkey.GetString());
        }
    }

    private void ApplyDictationHotkey(string? value)
    {
        var setting = string.IsNullOrWhiteSpace(value) ? "rctrl" : value.Trim();
        if (setting == _dictationKeySetting) return;

        var spec = ParseHotkey(setting);
        if (!spec.Valid)
        {
            DesktopLog.Write("Dictation hotkey invalid: " + setting);
            return;
        }

        if (!spec.IsModifier && spec.Modifiers == 0 && !spec.IsFunction)
        {
            ShowTrayBalloon("Горячая клавиша", "Для буквенной клавиши добавьте Ctrl, Alt или Shift.");
            return;
        }

        _dictationKeySetting = setting;
        _pushToTalk.SetHotkey(spec.Modifiers, spec.Key);
        DesktopLog.Write($"Dictation hotkey: {spec.Label}");
    }

    private void ApplyMainHotkey(string? value)
    {
        var setting = string.IsNullOrWhiteSpace(value) ? "ctrl+alt+space" : value.Trim();
        if (setting == _mainHotkeySetting) return;

        var spec = ParseHotkey(setting);
        if (!spec.Valid)
        {
            DesktopLog.Write("Main hotkey invalid: " + setting);
            return;
        }

        if (spec.IsModifier || (spec.Modifiers == 0 && !spec.IsFunction))
        {
            ShowTrayBalloon("Горячая клавиша", "Для открытия записи нужна клавиша или сочетание с Ctrl, Alt, Shift.");
            return;
        }

        _mainHotkeySetting = setting;
        _mainHotkeyModifiers = spec.Modifiers;
        _mainHotkeyKey = spec.Key;
        _mainHotkeyLabel = spec.Label;
        if (_hotkeyCaptureActive) return;

        if (!RegisterCurrentMainHotkey())
        {
            ShowTrayBalloon("Горячая клавиша недоступна", $"Сочетание {_mainHotkeyLabel} уже занято.");
        }
    }

    private readonly record struct HotkeySpec(bool Valid, uint Modifiers, uint Key, string Label)
    {
        public bool IsModifier => PushToTalk.IsModifierKey(Key);
        public bool IsFunction => Key is >= 0x70 and <= 0x87;
    }

    private static HotkeySpec ParseHotkey(string? value)
    {
        if (string.IsNullOrWhiteSpace(value)) return default;

        var parts = value.ToLowerInvariant()
            .Split('+', StringSplitOptions.RemoveEmptyEntries | StringSplitOptions.TrimEntries);
        uint modifiers = 0;
        string? keyToken = null;

        foreach (var part in parts)
        {
            switch (part)
            {
                case "ctrl": modifiers |= PushToTalk.ModCtrl; break;
                case "alt": modifiers |= PushToTalk.ModAlt; break;
                case "shift": modifiers |= PushToTalk.ModShift; break;
                case "win": modifiers |= PushToTalk.ModWin; break;
                default:
                    if (keyToken != null) return default;
                    keyToken = part;
                    break;
            }
        }

        if (keyToken == null) return default;
        var key = MapHotkeyKey(keyToken);
        if (key == 0) return default;

        var labels = new List<string>();
        if ((modifiers & PushToTalk.ModCtrl) != 0) labels.Add("Ctrl");
        if ((modifiers & PushToTalk.ModAlt) != 0) labels.Add("Alt");
        if ((modifiers & PushToTalk.ModShift) != 0) labels.Add("Shift");
        if ((modifiers & PushToTalk.ModWin) != 0) labels.Add("Win");
        labels.Add(MapKeyLabel(keyToken));
        return new HotkeySpec(true, modifiers, key, string.Join(" + ", labels));
    }

    private static uint MapHotkeyKey(string token)
    {
        return token switch
        {
            "lctrl" => 0xA2,
            "rctrl" => 0xA3,
            "lalt" => 0xA4,
            "ralt" => 0xA5,
            "lshift" => 0xA0,
            "rshift" => 0xA1,
            "lwin" => 0x5B,
            "rwin" => 0x5C,
            "space" => 0x20,
            "tab" => 0x09,
            "enter" => 0x0D,
            "backspace" => 0x08,
            "delete" => 0x2E,
            "insert" => 0x2D,
            "home" => 0x24,
            "end" => 0x23,
            "pageup" => 0x21,
            "pagedown" => 0x22,
            "up" => 0x26,
            "down" => 0x28,
            "left" => 0x25,
            "right" => 0x27,
            ";" => 0xBA,
            "'" => 0xDE,
            "," => 0xBC,
            "." => 0xBE,
            "/" => 0xBF,
            "\\" => 0xDC,
            "[" => 0xDB,
            "]" => 0xDD,
            "-" => 0xBD,
            "=" => 0xBB,
            "`" => 0xC0,
            _ when token.Length == 1 && token[0] >= 'a' && token[0] <= 'z' => char.ToUpperInvariant(token[0]),
            _ when token.Length == 1 && token[0] >= '0' && token[0] <= '9' => token[0],
            _ when token.Length is >= 2 and <= 3 && token[0] == 'f' &&
                   int.TryParse(token[1..], out var function) && function is >= 1 and <= 24 =>
                (uint)(0x70 + function - 1),
            _ when token.StartsWith("num") && int.TryParse(token[3..], out var numpad) && numpad is >= 0 and <= 9 =>
                (uint)(0x60 + numpad),
            _ => 0
        };
    }

    private static string MapKeyLabel(string token)
    {
        return token switch
        {
            "lctrl" => "Левый Ctrl",
            "rctrl" => "Правый Ctrl",
            "lalt" => "Левый Alt",
            "ralt" => "Правый Alt",
            "lshift" => "Левый Shift",
            "rshift" => "Правый Shift",
            "lwin" => "Левый Win",
            "rwin" => "Правый Win",
            "space" => "Space",
            "tab" => "Tab",
            "enter" => "Enter",
            "backspace" => "Backspace",
            "delete" => "Delete",
            "insert" => "Insert",
            "home" => "Home",
            "end" => "End",
            "pageup" => "Page Up",
            "pagedown" => "Page Down",
            "up" => "↑",
            "down" => "↓",
            "left" => "←",
            "right" => "→",
            _ when token.Length == 1 => token.ToUpperInvariant(),
            _ when token.Length is >= 2 and <= 3 && token[0] == 'f' => token.ToUpperInvariant(),
            _ when token.StartsWith("num") => "Num " + token[3..],
            _ => token
        };
    }

    private static uint ToRegisterModifiers(uint modifiers)
    {
        return ((modifiers & PushToTalk.ModCtrl) != 0 ? 0x0002u : 0u) |
               ((modifiers & PushToTalk.ModAlt) != 0 ? 0x0001u : 0u) |
               ((modifiers & PushToTalk.ModShift) != 0 ? 0x0004u : 0u) |
               ((modifiers & PushToTalk.ModWin) != 0 ? 0x0008u : 0u);
    }

    private void SetExportFolder(string folder)
    {
        try
        {
            var expanded = Environment.ExpandEnvironmentVariables(folder.Trim());
            if (string.IsNullOrWhiteSpace(expanded)) return;
            Directory.CreateDirectory(expanded);
            _exportDir = expanded;
        }
        catch
        {
            // Keep the previous valid export folder.
        }
    }

    private async Task PickExportFolderAsync()
    {
        try
        {
            var picker = new FolderPicker();
            picker.FileTypeFilter.Add("*");
            InitializeWithWindow.Initialize(picker, _hwnd);

            var folder = await picker.PickSingleFolderAsync();
            if (folder == null) return;
            SetExportFolder(folder.Path);
            SendToWeb(new { type = "folder", folder = _exportDir });
        }
        catch (Exception ex)
        {
            DesktopLog.Write("Folder picker failed: " + ex.Message);
        }
    }

    private void ApplyStartup(bool enabled)
    {
        if (_startupState == enabled) return;
        _startupState = enabled;

        try
        {
            using var key = Registry.CurrentUser.OpenSubKey(RunKey, writable: true);
            if (key == null) return;

            if (enabled)
            {
                var exe = Environment.ProcessPath;
                if (string.IsNullOrWhiteSpace(exe)) return;
                key.SetValue("ECHOES", $"\"{exe}\" --minimized", RegistryValueKind.String);
            }
            else
            {
                key.DeleteValue("ECHOES", throwOnMissingValue: false);
            }
        }
        catch
        {
            // Startup registration is best-effort.
        }
    }

    private void SendToWeb(object message)
    {
        if (!_webReady || Browser.CoreWebView2 == null) return;
        try
        {
            Browser.CoreWebView2.PostWebMessageAsJson(JsonSerializer.Serialize(message));
        }
        catch
        {
            // The page can be between navigations.
        }
    }

    private static string UniquePath(string path)
    {
        if (!File.Exists(path)) return path;
        var directory = Path.GetDirectoryName(path) ?? "";
        var name = Path.GetFileNameWithoutExtension(path);
        var extension = Path.GetExtension(path);

        for (var i = 2; ; i++)
        {
            var candidate = Path.Combine(directory, $"{name} ({i}){extension}");
            if (!File.Exists(candidate)) return candidate;
        }
    }

    private static void TryDelete(string? path)
    {
        if (string.IsNullOrWhiteSpace(path)) return;
        try { File.Delete(path); } catch { }
    }

    private static string Shorten(string value, int max)
    {
        var text = value.Replace("\r", " ").Replace("\n", " ").Trim();
        return text.Length <= max ? text : text[..max] + "…";
    }

    private void OnClosed(object sender, WindowEventArgs args)
    {
        DesktopLog.Write("MainWindow closed");
        CancelSystemAudio();

        _pushToTalk.Dispose();
        _dictationCancellation?.Cancel();
        var session = _dictationSession;
        _dictationSession = null;
        if (session != null)
        {
            session.LevelChanged -= OnDictationLevel;
            try { session.Dispose(); } catch { }
        }
        _dictationCancellation?.Dispose();
        _dictationCancellation = null;

        _dictationOverlay?.Dispose();
        _dictationOverlay = null;
        _localStt.Dispose();

        _hotkeys.Dispose();
        try { Tray.Dispose(); } catch { }
    }

    private sealed class SystemChunkWorker
    {
        private readonly ConcurrentQueue<string> _queue = new();
        private readonly SemaphoreSlim _signal = new(0);
        private readonly CancellationTokenSource _cancellation = new();
        private readonly LocalStt _stt;
        private readonly Action<string> _onText;
        private readonly Task _task;
        private volatile bool _completed;
        private int _processed;
        private string _text = "";

        public SystemChunkWorker(LocalStt stt, Action<string> onText)
        {
            _stt = stt;
            _onText = onText;
            _task = Task.Run(RunAsync);
        }

        public int Processed => Volatile.Read(ref _processed);

        public void Add(string path)
        {
            if (_cancellation.IsCancellationRequested)
            {
                SystemAudioSession.TryDelete(path);
                return;
            }

            _queue.Enqueue(path);
            _signal.Release();
        }

        public async Task<string> CompleteAsync()
        {
            _completed = true;
            _signal.Release();
            await _task;
            return _text.Trim();
        }

        public void Cancel()
        {
            _completed = true;
            _cancellation.Cancel();
            _signal.Release();
            while (_queue.TryDequeue(out var path))
            {
                SystemAudioSession.TryDelete(path);
            }
        }

        private async Task RunAsync()
        {
            while (true)
            {
                await _signal.WaitAsync();
                while (_queue.TryDequeue(out var path))
                {
                    await ProcessAsync(path);
                }

                if (_completed) return;
            }
        }

        private async Task ProcessAsync(string path)
        {
            string? wav = null;
            try
            {
                if (_cancellation.IsCancellationRequested) return;
                Interlocked.Increment(ref _processed);

                wav = SystemAudioSession.ConvertTo16k(path);
                if (wav == null) return;

                var text = await _stt.TranscribeAsync(
                    wav,
                    (_, _) => { },
                    _ => { },
                    _cancellation.Token);
                if (_cancellation.IsCancellationRequested || string.IsNullOrWhiteSpace(text)) return;

                _text = (_text + " " + text.Trim()).Trim();
                _onText(text.Trim());
            }
            catch (OperationCanceledException)
            {
                // Cancelled by the user; the chunk files are deleted below.
            }
            catch (Exception ex)
            {
                DesktopLog.Write("System chunk STT failed: " + ex.Message);
            }
            finally
            {
                SystemAudioSession.TryDelete(path);
                SystemAudioSession.TryDelete(wav);
            }
        }
    }

    private sealed class DelegateCommand(Action execute) : System.Windows.Input.ICommand
    {
        public event EventHandler? CanExecuteChanged
        {
            add { }
            remove { }
        }

        public bool CanExecute(object? parameter) => true;
        public void Execute(object? parameter) => execute();
    }
}
