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
    private DictationOverlay? _dictationOverlay;
    private DictationSession? _dictationSession;
    private CancellationTokenSource? _dictationCancellation;
    private readonly Stopwatch _dictationWatch = new();
    private bool _dictationBusy;
    private bool _modelDownloadNotified;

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
                case "system-audio-start":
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

        var session = new SystemAudioSession();
        session.LevelChanged += OnSystemAudioLevel;
        try
        {
            session.Start();
            _systemAudio = session;
            DesktopLog.Write("System audio capture started: " + session.Format);
            SendToWeb(new { type = "system-audio-started" });
        }
        catch (Exception ex)
        {
            session.LevelChanged -= OnSystemAudioLevel;
            session.Dispose();
            DesktopLog.Write("System audio failed: " + ex.Message);
            SendToWeb(new { type = "system-audio-error", error = "Не удалось открыть системный звук: " + ex.Message });
        }
    }

    private void OnSystemAudioLevel(double level)
    {
        DispatcherQueue.TryEnqueue(() => SendToWeb(new { type = "audio-level", level }));
    }

    private async Task StopSystemAudioAsync()
    {
        var session = _systemAudio;
        _systemAudio = null;
        if (session == null)
        {
            SendToWeb(new { type = "system-audio-result", text = "" });
            return;
        }

        session.LevelChanged -= OnSystemAudioLevel;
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

        if (string.IsNullOrWhiteSpace(wavPath) || !File.Exists(wavPath) || new FileInfo(wavPath).Length < 2048)
        {
            SendToWeb(new { type = "system-audio-result", text = "" });
            return;
        }

        var config = ResolveSttConfig();
        if (config == null)
        {
            SendToWeb(new
            {
                type = "system-audio-error",
                error = "API распознавания не настроен. Откройте ECHOES → AI и модели."
            });
            TryDelete(wavPath);
            return;
        }

        try
        {
            DesktopLog.Write($"System STT request: {config.BaseUrl} model={config.Model}");
            var text = await SttClient.TranscribeAsync(wavPath, config, CancellationToken.None);
            DesktopLog.Write($"System STT result length={text.Length}");
            SendToWeb(new { type = "system-audio-result", text });
        }
        catch (SttException ex)
        {
            DesktopLog.Write("System STT error: " + ex.Message);
            SendToWeb(new { type = "system-audio-error", error = ex.Message });
        }
        catch (Exception ex)
        {
            DesktopLog.Write("System STT exception: " + ex.Message);
            SendToWeb(new { type = "system-audio-error", error = "Не удалось распознать системный звук." });
        }
        finally
        {
            TryDelete(wavPath);
        }
    }

    private void CancelSystemAudio()
    {
        var session = _systemAudio;
        _systemAudio = null;
        if (session == null) return;
        session.LevelChanged -= OnSystemAudioLevel;
        session.Dispose();
        DesktopLog.Write("System audio cancelled");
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
            ShowTrayBalloon("ECHOES запущен", "Ctrl+Alt+Space — открыть запись.");
        }
    }

    private void RegisterHotkeys()
    {
        if (_hwnd == IntPtr.Zero) return;
        var main = _hotkeys.Register(_hwnd);
        DesktopLog.Write($"Ctrl+Alt+Space registered: {main}");
        if (!main)
        {
            ShowTrayBalloon("Горячая клавиша недоступна", "Ctrl+Alt+Space уже занят другим приложением.");
        }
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
        DesktopLog.Write("Dictation started");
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

            var text = await _localStt.TranscribeAsync(
                wav,
                status,
                progress,
                cancellation?.Token ?? CancellationToken.None);

            if (cancellation?.IsCancellationRequested == true) return;
            if (string.IsNullOrWhiteSpace(text))
            {
                DesktopLog.Write("Dictation empty");
                ShowTrayBalloon("Диктовка", "Речь не распознана.");
                return;
            }

            var copied = TextDelivery.TryCopy(text);
            SendToWeb(new { type = "dictation-result", text, duration, copied });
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
            ShowTrayBalloon("ECHOES свёрнут в трей", "Ctrl+Alt+Space — открыть запись.");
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
