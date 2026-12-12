using System.ComponentModel;
using System.IO;
using System.Runtime.InteropServices;
using System.Text.Json;
using System.Windows;
using System.Windows.Interop;
using System.Windows.Threading;
using Echoes.Desktop.Dictation;
using Microsoft.Web.WebView2.Core;
using Microsoft.Win32;
using WinForms = System.Windows.Forms;

namespace Echoes.Desktop;

public partial class MainWindow : Window
{
    private const int WmHotkey = 0x0312;
    private const int HotkeyId = 0xEC40;
    private const int DictationHotkeyId = 0xEC41;
    private const uint ModAlt = 0x0001;
    private const uint ModControl = 0x0002;
    private const uint ModNoRepeat = 0x4000;
    private const uint VkSpace = 0x20;
    private const uint VkM = 0x4D;
    private const uint VkControl = 0x11;
    private const uint VkEscape = 0x1B;
    private const int DwmwaUseImmersiveDarkMode = 20;
    private const int DwmwaWindowCornerPreference = 33;
    private const string RunKey = @"Software\Microsoft\Windows\CurrentVersion\Run";

    [DllImport("user32.dll", SetLastError = true)]
    private static extern bool RegisterHotKey(IntPtr hWnd, int id, uint fsModifiers, uint vk);

    [DllImport("user32.dll", SetLastError = true)]
    private static extern bool UnregisterHotKey(IntPtr hWnd, int id);

    [DllImport("user32.dll")]
    private static extern bool SetForegroundWindow(IntPtr hWnd);

    [DllImport("user32.dll")]
    private static extern IntPtr GetForegroundWindow();

    [DllImport("user32.dll")]
    private static extern short GetAsyncKeyState(int vKey);

    [DllImport("user32.dll")]
    private static extern bool ReleaseCapture();

    [DllImport("user32.dll")]
    private static extern IntPtr SendMessage(IntPtr hWnd, int msg, IntPtr wParam, IntPtr lParam);

    [DllImport("dwmapi.dll")]
    private static extern int DwmSetWindowAttribute(IntPtr hwnd, int attribute, ref int value, int size);

    private readonly bool _startMinimized;
    private readonly string _assetsDir;
    private readonly DispatcherTimer _dictationPoll;
    private string _exportDir;
    private WinForms.NotifyIcon? _tray;
    private System.Drawing.Icon? _trayIcon;
    private HwndSource? _hwndSource;
    private IntPtr _hwnd;
    private bool _trayEnabled = true;
    private bool? _startupState;
    private bool _allowClose;
    private bool _hotkeyRegistered;
    private bool _dictationHotkeyRegistered;
    private bool _hotkeysInitialized;
    private bool _webReady;
    private DictationOverlay? _dictationOverlay;
    private IntPtr _dictationOverlayHandle;
    private DictationSession? _dictationSession;
    private SttSettings? _sttSettings;
    private IntPtr _dictationTarget;
    private DateTime _dictationStarted;
    private bool _dictationCompleting;

    public MainWindow()
    {
        DesktopLog.Write("MainWindow ctor");
        InitializeComponent();

        _startMinimized = Environment.GetCommandLineArgs()
            .Any(arg => string.Equals(arg, "--minimized", StringComparison.OrdinalIgnoreCase));
        _assetsDir = Path.Combine(AppContext.BaseDirectory, "Assets");
        _exportDir = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.MyDocuments), "ECHOES");
        Directory.CreateDirectory(_exportDir);

        _dictationPoll = new DispatcherTimer { Interval = TimeSpan.FromMilliseconds(35) };
        _dictationPoll.Tick += OnDictationPoll;

        Loaded += OnLoaded;
        Closing += OnClosing;
        Closed += OnClosed;

        if (_startMinimized)
        {
            WindowState = WindowState.Minimized;
            ShowInTaskbar = false;
        }
    }

    protected override void OnSourceInitialized(EventArgs e)
    {
        base.OnSourceInitialized(e);
        _hwnd = new WindowInteropHelper(this).Handle;
        DesktopLog.Write($"OnSourceInitialized hwnd={_hwnd}");
        _hwndSource = HwndSource.FromHwnd(_hwnd);
        _hwndSource?.AddHook(WndProc);
        ApplyNativeChrome();
        TryRegisterHotKey();
    }

    private void ApplyNativeChrome()
    {
        var corner = 2; // DWMWCP_ROUND
        DwmSetWindowAttribute(_hwnd, DwmwaWindowCornerPreference, ref corner, sizeof(int));
        var dark = 1;
        DwmSetWindowAttribute(_hwnd, DwmwaUseImmersiveDarkMode, ref dark, sizeof(int));
    }

    private void ResizeEdge(object sender, System.Windows.Input.MouseButtonEventArgs e)
    {
        if (e.LeftButton != System.Windows.Input.MouseButtonState.Pressed) return;
        if (sender is not FrameworkElement element) return;
        if (!int.TryParse(element.Tag?.ToString(), out var hit)) return;

        if (WindowState == WindowState.Maximized)
        {
            WindowState = WindowState.Normal;
        }

        try
        {
            ReleaseCapture();
            SendMessage(_hwnd, 0x00A2 /* WM_NCLBUTTONDOWN */, new IntPtr(hit), IntPtr.Zero);
        }
        catch
        {
            // Native resize is best-effort.
        }
    }

    private void StartWindowDrag()
    {
        try
        {
            if (WindowState == WindowState.Maximized)
            {
                WindowState = WindowState.Normal;
            }

            ReleaseCapture();
            SendMessage(_hwnd, 0x00A2 /* WM_NCLBUTTONDOWN */, new IntPtr(2 /* HTCAPTION */), IntPtr.Zero);
        }
        catch
        {
            DesktopLog.Write("Window drag failed");
        }
    }

    private async void OnLoaded(object sender, RoutedEventArgs e)
    {
        DesktopLog.Write("MainWindow OnLoaded");
        Loaded -= OnLoaded;
        SetupTray();
        DesktopLog.Write("Tray ready");
        TryRegisterHotKey();
        DesktopLog.Write("Hotkeys done");

        try
        {
            await InitializeWebViewAsync();
            DesktopLog.Write("WebView initialized");
        }
        catch (Exception ex)
        {
            DesktopLog.Write("WebView init failed: " + ex);
            Splash.Visibility = Visibility.Collapsed;
            System.Windows.MessageBox.Show(
                this,
                "Не удалось запустить WebView2.\n\nУстановите Microsoft Edge WebView2 Runtime и перезапустите ECHOES.\n\n" + ex.Message,
                "ECHOES",
                MessageBoxButton.OK,
                MessageBoxImage.Error);
        }
    }

    private async Task InitializeWebViewAsync()
    {
        var userData = Path.Combine(
            Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData),
            "ECHOES",
            "WebView2");
        Directory.CreateDirectory(userData);
        Directory.CreateDirectory(_assetsDir);

        var environment = await CoreWebView2Environment.CreateAsync(null, userData);
        await Browser.EnsureCoreWebView2Async(environment);

        var core = Browser.CoreWebView2;
        Browser.DefaultBackgroundColor = System.Drawing.Color.FromArgb(8, 9, 14);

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
            System.Windows.MessageBox.Show(
                this,
                "Не удалось загрузить интерфейс ECHOES. Код ошибки: " + e.WebErrorStatus,
                "ECHOES",
                MessageBoxButton.OK,
                MessageBoxImage.Error);
            return;
        }

        if (_startMinimized) Hide();
    }

    private void OnPermissionRequested(object? sender, CoreWebView2PermissionRequestedEventArgs e)
    {
        if (e.PermissionKind == CoreWebView2PermissionKind.Microphone)
        {
            e.State = CoreWebView2PermissionState.Allow;
        }
        else if (e.PermissionKind == CoreWebView2PermissionKind.ClipboardRead)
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
                case "drag":
                    StartWindowDrag();
                    break;
                case "minimize":
                    WindowState = WindowState.Minimized;
                    break;
                case "maximize":
                    WindowState = WindowState == WindowState.Maximized ? WindowState.Normal : WindowState.Maximized;
                    break;
                case "tray":
                    HideToTray(true);
                    break;
                case "exit":
                    ExitApplication();
                    break;
                case "pick-folder":
                    PickExportFolder();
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
            }
        }
        catch
        {
            // Ignore malformed host messages; the UI must stay alive.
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

    private void PickExportFolder()
    {
        var dialog = new OpenFolderDialog
        {
            Title = "Папка записей ECHOES",
            Multiselect = false,
            InitialDirectory = Directory.Exists(_exportDir) ? _exportDir : Environment.GetFolderPath(Environment.SpecialFolder.MyDocuments)
        };

        if (dialog.ShowDialog(this) == true)
        {
            SetExportFolder(dialog.FolderName);
            SendToWeb(new { type = "folder", folder = _exportDir });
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
            // Startup registration is best-effort; the app still works.
        }
    }

    private void SetupTray()
    {
        try
        {
            var processPath = Environment.ProcessPath;
            if (!string.IsNullOrWhiteSpace(processPath))
            {
                _trayIcon = System.Drawing.Icon.ExtractAssociatedIcon(processPath);
            }
        }
        catch
        {
            _trayIcon = null;
        }

        _trayIcon ??= System.Drawing.SystemIcons.Application;

        _tray = new WinForms.NotifyIcon
        {
            Icon = _trayIcon,
            Text = "ECHOES — Ctrl+M: быстрая диктовка",
            Visible = true
        };

        var menu = new WinForms.ContextMenuStrip();
        var openItem = new WinForms.ToolStripMenuItem("Открыть ECHOES");
        openItem.Click += (_, _) => ShowFromTray();
        var recordItem = new WinForms.ToolStripMenuItem("Начать запись");
        recordItem.Click += (_, _) =>
        {
            ShowFromTray();
            SendToWeb(new { type = "new-recording" });
        };
        var settingsItem = new WinForms.ToolStripMenuItem("Настройки");
        settingsItem.Click += (_, _) =>
        {
            ShowFromTray();
            SendToWeb(new { type = "open-settings" });
        };
        var exitItem = new WinForms.ToolStripMenuItem("Выход");
        exitItem.Click += (_, _) => ExitApplication();

        menu.Items.Add(openItem);
        menu.Items.Add(recordItem);
        menu.Items.Add(settingsItem);
        menu.Items.Add(new WinForms.ToolStripSeparator());
        menu.Items.Add(exitItem);

        _tray.ContextMenuStrip = menu;
        _tray.DoubleClick += (_, _) => ShowFromTray();

        if (_startMinimized)
        {
            ShowTrayBalloon("ECHOES запущен", "Ctrl+M — быстрая диктовка. Ctrl+Alt+Space — открыть запись.");
        }
    }

    private void TryRegisterHotKey()
    {
        if (_hotkeysInitialized) return;
        DesktopLog.Write($"TryRegisterHotKey hwnd={_hwnd}");
        if (_hwnd == IntPtr.Zero) return;
        _hotkeysInitialized = true;
        try
        {
            _hotkeyRegistered = RegisterHotKey(_hwnd, HotkeyId, ModControl | ModAlt | ModNoRepeat, VkSpace);
            _dictationHotkeyRegistered = RegisterHotKey(_hwnd, DictationHotkeyId, ModControl | ModNoRepeat, VkM);
        }
        catch
        {
            _hotkeyRegistered = false;
            _dictationHotkeyRegistered = false;
        }

        if (!_dictationHotkeyRegistered)
        {
            DesktopLog.Write("Ctrl+M registration failed");
            ShowTrayBalloon("Быстрая диктовка недоступна", "Ctrl+M уже занят другим приложением.");
        }
        else
        {
            DesktopLog.Write("Ctrl+M registered");
        }
        DesktopLog.Write($"Ctrl+Alt+Space registered: {_hotkeyRegistered}");
    }

    private IntPtr WndProc(IntPtr hwnd, int msg, IntPtr wParam, IntPtr lParam, ref bool handled)
    {
        if (msg == WmHotkey)
        {
            DesktopLog.Write($"WM_HOTKEY id=0x{wParam.ToInt32():X}");
        }

        if (msg == WmHotkey && wParam.ToInt32() == HotkeyId)
        {
            handled = true;
            Dispatcher.BeginInvoke(new Action(() =>
            {
                ShowFromTray();
                SendToWeb(new { type = "hotkey" });
            }));
        }
        else if (msg == WmHotkey && wParam.ToInt32() == DictationHotkeyId)
        {
            handled = true;
            Dispatcher.BeginInvoke(new Action(BeginDictation));
        }

        return IntPtr.Zero;
    }

    private void BeginDictation()
    {
        DesktopLog.Write($"BeginDictation session={_dictationSession != null} completing={_dictationCompleting} registered={_dictationHotkeyRegistered}");
        if (_dictationSession != null || _dictationCompleting) return;
        if (!_dictationHotkeyRegistered)
        {
            ShowTrayBalloon("Быстрая диктовка недоступна", "Ctrl+M уже занят другим приложением.");
            return;
        }

        CloseDictationOverlay();
        _dictationTarget = GetForegroundWindow();

        var overlay = new DictationOverlay();
        overlay.Closed += (_, _) =>
        {
            if (ReferenceEquals(_dictationOverlay, overlay))
            {
                _dictationOverlay = null;
                _dictationOverlayHandle = IntPtr.Zero;
            }
        };
        _dictationOverlay = overlay;
        overlay.ShowAt(SystemParameters.WorkArea);
        _dictationOverlayHandle = new WindowInteropHelper(overlay).Handle;
        overlay.StartRecording();
        DesktopLog.Write($"Overlay shown handle={_dictationOverlayHandle}");

        var session = new DictationSession();
        session.LevelChanged += OnDictationLevel;
        _dictationSession = session;

        try
        {
            session.Start();
            DesktopLog.Write("Microphone started");
        }
        catch (Exception ex)
        {
            DesktopLog.Write("Microphone failed: " + ex.Message);
            session.Dispose();
            _dictationSession = null;
            overlay.ShowError("Микрофон недоступен");
            return;
        }

        _dictationStarted = DateTime.UtcNow;
        _dictationPoll.Start();
    }

    private void OnDictationLevel(double level)
    {
        Dispatcher.BeginInvoke(new Action(() => _dictationOverlay?.SetLevel(level)));
    }

    private void OnDictationPoll(object? sender, EventArgs e)
    {
        if (_dictationSession == null)
        {
            _dictationPoll.Stop();
            return;
        }

        if ((GetAsyncKeyState((int)VkEscape) & 0x8000) != 0)
        {
            CancelDictation();
            return;
        }

        var controlDown = (GetAsyncKeyState((int)VkControl) & 0x8000) != 0;
        var mDown = (GetAsyncKeyState((int)VkM) & 0x8000) != 0;
        var tooLong = (DateTime.UtcNow - _dictationStarted).TotalSeconds > 300;

        if (!controlDown || !mDown || tooLong)
        {
            _ = CompleteDictationAsync();
        }
    }

    private async Task CompleteDictationAsync()
    {
        if (_dictationCompleting) return;
        _dictationCompleting = true;
        _dictationPoll.Stop();

        var overlay = _dictationOverlay;
        var session = _dictationSession;
        _dictationSession = null;
        overlay?.ShowAnalyzing();

        string? wavPath = null;
        try
        {
            if (session == null) return;
            wavPath = session.Stop();
            if (string.IsNullOrWhiteSpace(wavPath) || !File.Exists(wavPath) || new FileInfo(wavPath).Length < 2048)
            {
                overlay?.ShowError("Запись слишком короткая");
                return;
            }

            var config = ResolveSttConfig();
            if (config == null)
            {
                overlay?.ShowError("API распознавания не настроен. Откройте ECHOES → AI и модели.");
                return;
            }

            DesktopLog.Write($"STT request: {config.BaseUrl} model={config.Model}");
            var text = await SttClient.TranscribeAsync(wavPath, config, CancellationToken.None);
            DesktopLog.Write($"STT result length={text.Length}");
            if (string.IsNullOrWhiteSpace(text))
            {
                overlay?.ShowError("Речь не распознана");
                return;
            }

            var (copied, pasted) = await DeliverDictationAsync(text);
            DesktopLog.Write($"Delivery copied={copied} pasted={pasted}");
            if (!copied)
            {
                overlay?.ShowError("Не удалось скопировать текст");
                return;
            }

            overlay?.ShowDone(pasted, text);
        }
        catch (SttException ex)
        {
            DesktopLog.Write("STT error: " + ex.Message);
            overlay?.ShowError(ex.Message);
        }
        catch (Exception ex)
        {
            DesktopLog.Write("STT exception: " + ex.Message);
            overlay?.ShowError("Не удалось распознать. Проверьте API и сеть.");
        }
        finally
        {
            session?.Dispose();
            if (!string.IsNullOrWhiteSpace(wavPath))
            {
                try { File.Delete(wavPath); } catch { }
            }
            _dictationCompleting = false;
        }
    }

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

    private async Task<(bool Copied, bool Pasted)> DeliverDictationAsync(string text)
    {
        if (!TextDelivery.Copy(text)) return (false, false);

        var target = _dictationTarget;
        DesktopLog.Write($"Delivery target={target} own={_hwnd} overlay={_dictationOverlayHandle}");
        if (target == IntPtr.Zero || target == _hwnd || target == _dictationOverlayHandle)
        {
            return (true, false);
        }

        var foreground = GetForegroundWindow();
        DesktopLog.Write($"Delivery foreground={foreground}");
        if (foreground == _dictationOverlayHandle || foreground == _hwnd)
        {
            SetForegroundWindow(target);
            await Task.Delay(60);
            foreground = GetForegroundWindow();
            DesktopLog.Write($"Delivery foreground after restore={foreground}");
        }

        if (foreground != target) return (true, false);

        var editable = await TextDelivery.IsFocusedInputAsync();
        if (!editable) editable = TextDelivery.HasEditableFocus();
        DesktopLog.Write($"Delivery editable={editable}");
        if (!editable) return (true, false);

        TextDelivery.PasteWithCtrlV();
        return (true, true);
    }

    private void CancelDictation()
    {
        _dictationPoll.Stop();
        var session = _dictationSession;
        _dictationSession = null;
        session?.Dispose();
        _dictationOverlay?.ShowError("Отменено");
        _dictationCompleting = false;
    }

    private void CloseDictationOverlay()
    {
        if (_dictationOverlay == null) return;
        try { _dictationOverlay.Close(); } catch { }
        _dictationOverlay = null;
        _dictationOverlayHandle = IntPtr.Zero;
    }

    private void ShowFromTray()
    {
        ShowInTaskbar = true;
        if (!IsVisible) Show();
        if (WindowState == WindowState.Minimized) WindowState = WindowState.Normal;
        Activate();
        Topmost = true;
        Topmost = false;
        SetForegroundWindow(_hwnd);
    }

    private void HideToTray(bool showBalloon)
    {
        Hide();
        ShowInTaskbar = false;
        if (showBalloon)
        {
            ShowTrayBalloon("ECHOES свёрнут в трей", "Ctrl+M — быстрая диктовка. Ctrl+Alt+Space — открыть запись.");
        }
    }

    private void ShowTrayBalloon(string title, string text)
    {
        if (_tray == null) return;
        _tray.BalloonTipTitle = title;
        _tray.BalloonTipText = text;
        _tray.BalloonTipIcon = WinForms.ToolTipIcon.Info;
        _tray.ShowBalloonTip(2500);
    }

    private void ExitApplication()
    {
        _allowClose = true;
        Close();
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
            // The page can be between navigations; the next action will retry.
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

    private void OnClosing(object? sender, CancelEventArgs e)
    {
        if (_allowClose) return;
        if (_trayEnabled)
        {
            e.Cancel = true;
            HideToTray(true);
        }
    }

    private void OnClosed(object? sender, EventArgs e)
    {
        _dictationPoll.Stop();
        _dictationSession?.Dispose();
        _dictationSession = null;
        CloseDictationOverlay();

        if (_hotkeyRegistered && _hwnd != IntPtr.Zero)
        {
            UnregisterHotKey(_hwnd, HotkeyId);
        }
        if (_dictationHotkeyRegistered && _hwnd != IntPtr.Zero)
        {
            UnregisterHotKey(_hwnd, DictationHotkeyId);
        }

        _hwndSource?.RemoveHook(WndProc);
        if (_tray != null)
        {
            _tray.Visible = false;
            _tray.Dispose();
            _tray = null;
        }
        _trayIcon?.Dispose();
        _trayIcon = null;
    }
}
