using System.Diagnostics;
using System.Runtime.InteropServices;
using System.Windows;
using System.Windows.Controls;
using System.Windows.Interop;
using System.Windows.Media;
using System.Windows.Media.Animation;
using System.Windows.Shapes;
using System.Windows.Threading;
using MediaColor = System.Windows.Media.Color;

namespace Echoes.Desktop;

public partial class DictationOverlay : Window
{
    private const int GwlExStyle = -20;
    private const int WsExTransparent = 0x00000020;
    private const int WsExToolWindow = 0x00000080;
    private const int WsExNoActivate = 0x08000000;

    [DllImport("user32.dll")]
    private static extern int GetWindowLong(IntPtr hWnd, int nIndex);

    [DllImport("user32.dll")]
    private static extern int SetWindowLong(IntPtr hWnd, int nIndex, int dwNewLong);

    [DllImport("user32.dll")]
    private static extern bool SetWindowPos(IntPtr hWnd, IntPtr hWndInsertAfter, int x, int y, int cx, int cy, uint flags);

    private static readonly IntPtr HwndTopmost = new(-1);
    private const uint SwpNoSize = 0x0001;
    private const uint SwpNoMove = 0x0002;
    private const uint SwpNoActivate = 0x0010;

    private readonly Border[] _bars = new Border[8];
    private readonly DispatcherTimer _tick;
    private readonly Stopwatch _watch = new();
    private DispatcherTimer? _dismissTimer;
    private double _level;
    private double _targetLevel;
    private double _phase;
    private bool _recording;

    public DictationOverlay()
    {
        InitializeComponent();

        _tick = new DispatcherTimer { Interval = TimeSpan.FromMilliseconds(50) };
        _tick.Tick += OnTick;

        BuildBars();
    }

    protected override void OnSourceInitialized(EventArgs e)
    {
        base.OnSourceInitialized(e);
        var handle = new WindowInteropHelper(this).Handle;
        var styles = GetWindowLong(handle, GwlExStyle);
        SetWindowLong(handle, GwlExStyle,
            styles | WsExTransparent | WsExToolWindow | WsExNoActivate);
    }

    public void ShowAt(Rect workArea)
    {
        Left = workArea.Left;
        Top = workArea.Top;
        Width = workArea.Width;
        Height = workArea.Height;

        Root.Opacity = 0;
        Pill.Opacity = 0;
        if (Pill.RenderTransform is TranslateTransform translate) translate.Y = 14;

        Show();
        SetWindowPos(new WindowInteropHelper(this).Handle, HwndTopmost, 0, 0, 0, 0,
            SwpNoSize | SwpNoMove | SwpNoActivate);

        Root.BeginAnimation(OpacityProperty, new DoubleAnimation(0, 1, TimeSpan.FromMilliseconds(150)));
        Pill.BeginAnimation(OpacityProperty, new DoubleAnimation(0, 1, TimeSpan.FromMilliseconds(180))
        {
            BeginTime = TimeSpan.FromMilliseconds(30)
        });
        if (Pill.RenderTransform is TranslateTransform pillTranslate)
        {
            pillTranslate.BeginAnimation(TranslateTransform.YProperty, new DoubleAnimation(14, 0, TimeSpan.FromMilliseconds(220))
            {
                EasingFunction = new CubicEase { EasingMode = EasingMode.EaseOut }
            });
        }
    }

    public void StartRecording()
    {
        _recording = true;
        _watch.Restart();
        _tick.Start();
        StatusText.Text = "Запись";
        SubText.Text = "Отпустите Ctrl+M, чтобы завершить";
        TimerText.Text = "0:00";
        SetBadge(Colors.White, MediaColor.FromRgb(122, 92, 255));
        SetBarsColor(MediaColor.FromRgb(122, 92, 255));
        RecordDot.Opacity = 1;
    }

    public void SetLevel(double level)
    {
        if (_recording) _targetLevel = Math.Clamp(level, 0, 1);
    }

    public void ShowAnalyzing()
    {
        _recording = false;
        _watch.Stop();
        _tick.Start();
        StatusText.Text = "Распознаём…";
        SubText.Text = "Отправляем запись в модель";
        TimerText.Text = FormatTime(_watch.Elapsed);
        SetBadge(Colors.White, MediaColor.FromRgb(122, 92, 255));
        SetBarsColor(MediaColor.FromRgb(122, 92, 255));
        RecordDot.Opacity = 0.6;
    }

    public void ShowDone(bool inserted, string text)
    {
        _recording = false;
        _tick.Stop();
        StatusText.Text = inserted ? "Вставлено" : "Скопировано";
        SubText.Text = Shorten(text, 72);
        TimerText.Text = FormatTime(_watch.Elapsed);
        SetBadge(Colors.White, MediaColor.FromRgb(47, 216, 164));
        SetBarsColor(MediaColor.FromRgb(47, 216, 164));
        SetBars(4);
        DismissAfter(1700);
    }

    public void ShowError(string message)
    {
        _recording = false;
        _tick.Stop();
        StatusText.Text = "Не удалось";
        SubText.Text = Shorten(message, 90);
        TimerText.Text = FormatTime(_watch.Elapsed);
        SetBadge(Colors.White, MediaColor.FromRgb(255, 107, 127));
        SetBarsColor(MediaColor.FromRgb(255, 107, 127));
        SetBars(4);
        DismissAfter(3200);
    }

    public void DismissAfter(int milliseconds)
    {
        _dismissTimer?.Stop();
        _dismissTimer = new DispatcherTimer { Interval = TimeSpan.FromMilliseconds(milliseconds) };
        _dismissTimer.Tick += (_, _) =>
        {
            _dismissTimer?.Stop();
            _dismissTimer = null;
            FadeOutAndClose();
        };
        _dismissTimer.Start();
    }

    private void FadeOutAndClose()
    {
        _tick.Stop();
        var fade = new DoubleAnimation(1, 0, TimeSpan.FromMilliseconds(180));
        fade.Completed += (_, _) =>
        {
            try { Close(); } catch { }
        };
        Root.BeginAnimation(OpacityProperty, fade);
    }

    private void OnTick(object? sender, EventArgs e)
    {
        if (_recording)
        {
            _level += (_targetLevel - _level) * 0.32;
            _targetLevel *= 0.86;
            _phase += 0.25;
            TimerText.Text = FormatTime(_watch.Elapsed);
            UpdateRecordingBars();
        }
        else
        {
            _phase += 0.25;
            UpdateAnalyzingBars();
        }
    }

    private void UpdateRecordingBars()
    {
        for (var i = 0; i < _bars.Length; i++)
        {
            var wave = 0.55 + 0.45 * Math.Sin(_phase + i * 0.9);
            var value = Math.Clamp(0.12 + _level * wave, 0, 1);
            _bars[i].Height = 4 + 28 * value;
            _bars[i].Opacity = 0.45 + 0.55 * value;
        }
    }

    private void UpdateAnalyzingBars()
    {
        for (var i = 0; i < _bars.Length; i++)
        {
            var value = 0.35 + 0.65 * Math.Abs(Math.Sin(_phase * 0.7 + i * 0.8));
            _bars[i].Height = 5 + 18 * value;
            _bars[i].Opacity = 0.45 + 0.55 * value;
        }
    }

    private void BuildBars()
    {
        for (var i = 0; i < _bars.Length; i++)
        {
            var bar = new Border
            {
                Width = 4,
                Height = 4,
                CornerRadius = new CornerRadius(2),
                Background = new SolidColorBrush(MediaColor.FromRgb(122, 92, 255)),
                Margin = new Thickness(2, 0, 2, 0),
                VerticalAlignment = VerticalAlignment.Center
            };
            _bars[i] = bar;
            Bars.Children.Add(bar);
        }
    }

    private void SetBarsColor(MediaColor color)
    {
        foreach (var bar in _bars)
        {
            bar.Background = new SolidColorBrush(color);
        }
    }

    private void SetBars(double height)
    {
        foreach (var bar in _bars)
        {
            bar.Height = height;
            bar.Opacity = 0.9;
        }
    }

    private void SetBadge(MediaColor dot, MediaColor badge)
    {
        RecordDot.Fill = new SolidColorBrush(dot);
        RecordBadge.Background = new SolidColorBrush(badge);
    }

    protected override void OnClosed(EventArgs e)
    {
        _tick.Stop();
        _dismissTimer?.Stop();
        _dismissTimer = null;
        base.OnClosed(e);
    }

    private static string FormatTime(TimeSpan value)
    {
        var total = (int)value.TotalSeconds;
        return total >= 3600
            ? $"{total / 3600}:{total / 60 % 60:00}:{total % 60:00}"
            : $"{total / 60}:{total % 60:00}";
    }

    private static string Shorten(string value, int max)
    {
        var text = value.Replace("\r", " ").Replace("\n", " ").Trim();
        return text.Length <= max ? text : text[..max] + "…";
    }
}
