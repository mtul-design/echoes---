using System.Diagnostics;
using System.Drawing;
using System.Drawing.Drawing2D;
using System.Drawing.Imaging;
using System.Drawing.Text;
using System.Runtime.InteropServices;

namespace Echoes.Desktop;

/// <summary>Tiny always-on-top pill with a blinking record dot and a live waveform.</summary>
internal sealed class DictationOverlay : IDisposable
{
    private const string ClassName = "ECHOES.DictationOverlay";
    private const int WmDestroy = 0x0002;
    private const int WmClose = 0x0010;
    private const int WmPaint = 0x000F;
    private const int WmTimer = 0x0113;
    private const int WmNcHitTest = 0x0084;
    private const int WmAppUpdate = 0x8001;
    private const int TimerId = 1;

    private const int SwHide = 0;
    private const int SwShowNoActivate = 4;
    private const uint SwpNoActivate = 0x0010;
    private const uint SwpShowWindow = 0x0040;
    private const uint WsPopup = 0x80000000;
    private const int WsExTopmost = 0x00000008;
    private const int WsExTransparent = 0x00000020;
    private const int WsExToolWindow = 0x00000080;
    private const int WsExLayered = 0x00080000;
    private const int WsExNoActivate = 0x08000000;
    private const int HtTransparent = -1;

    private const uint MonitorDefaultToNearest = 2;
    private const int MdtEffectiveDpi = 0;
    private const uint SpiGetWorkArea = 0x0030;

    private const float WidthDip = 176;
    private const float HeightDip = 46;
    private const float BottomMarginDip = 28;

    [DllImport("user32.dll", CharSet = CharSet.Unicode, SetLastError = true)]
    private static extern ushort RegisterClassEx(ref WndClassEx windowClass);

    [DllImport("user32.dll", CharSet = CharSet.Unicode, SetLastError = true)]
    private static extern IntPtr CreateWindowEx(
        uint exStyle, string className, string windowName, uint style,
        int x, int y, int width, int height,
        IntPtr parent, IntPtr menu, IntPtr instance, IntPtr param);

    [DllImport("user32.dll")]
    private static extern bool DestroyWindow(IntPtr hwnd);

    [DllImport("user32.dll")]
    private static extern IntPtr DefWindowProc(IntPtr hwnd, uint msg, IntPtr wParam, IntPtr lParam);

    [DllImport("user32.dll")]
    private static extern int GetMessage(out Msg msg, IntPtr hwnd, uint min, uint max);

    [DllImport("user32.dll")]
    private static extern bool TranslateMessage(ref Msg msg);

    [DllImport("user32.dll")]
    private static extern IntPtr DispatchMessage(ref Msg msg);

    [DllImport("user32.dll")]
    private static extern void PostQuitMessage(int code);

    [DllImport("user32.dll")]
    private static extern bool PostMessage(IntPtr hwnd, uint msg, IntPtr wParam, IntPtr lParam);

    [DllImport("user32.dll")]
    private static extern IntPtr SetTimer(IntPtr hwnd, IntPtr id, uint interval, IntPtr callback);

    [DllImport("user32.dll")]
    private static extern bool KillTimer(IntPtr hwnd, IntPtr id);

    [DllImport("user32.dll")]
    private static extern bool ShowWindow(IntPtr hwnd, int command);

    [DllImport("user32.dll", SetLastError = true)]
    private static extern bool SetWindowPos(
        IntPtr hwnd, IntPtr insertAfter, int x, int y, int width, int height, uint flags);

    [DllImport("user32.dll")]
    private static extern IntPtr GetForegroundWindow();

    [DllImport("user32.dll")]
    private static extern IntPtr MonitorFromWindow(IntPtr hwnd, uint flags);

    [DllImport("user32.dll", CharSet = CharSet.Unicode)]
    private static extern bool GetMonitorInfo(IntPtr monitor, ref MonitorInfo info);

    [DllImport("user32.dll")]
    private static extern bool SystemParametersInfo(uint action, uint param, out Rect rect, uint flags);

    [DllImport("user32.dll")]
    private static extern uint GetDpiForSystem();

    [DllImport("shcore.dll")]
    private static extern int GetDpiForMonitor(IntPtr monitor, int dpiType, out uint dpiX, out uint dpiY);

    [DllImport("kernel32.dll", CharSet = CharSet.Unicode)]
    private static extern IntPtr GetModuleHandle(string? name);

    [DllImport("user32.dll")]
    private static extern IntPtr GetDC(IntPtr hwnd);

    [DllImport("user32.dll")]
    private static extern int ReleaseDC(IntPtr hwnd, IntPtr dc);

    [DllImport("gdi32.dll")]
    private static extern IntPtr CreateCompatibleDC(IntPtr dc);

    [DllImport("gdi32.dll")]
    private static extern bool DeleteDC(IntPtr dc);

    [DllImport("gdi32.dll")]
    private static extern IntPtr SelectObject(IntPtr dc, IntPtr obj);

    [DllImport("gdi32.dll")]
    private static extern bool DeleteObject(IntPtr obj);

    [DllImport("user32.dll", SetLastError = true)]
    private static extern bool UpdateLayeredWindow(
        IntPtr hwnd, IntPtr dstDc, ref Point dst, ref Size size,
        IntPtr srcDc, ref Point src, uint colorKey, ref BlendFunction blend, uint flags);

    private delegate IntPtr WndProc(IntPtr hwnd, uint msg, IntPtr wParam, IntPtr lParam);

    [StructLayout(LayoutKind.Sequential, CharSet = CharSet.Unicode)]
    private struct WndClassEx
    {
        public uint Size;
        public uint Style;
        public IntPtr WndProc;
        public int ClsExtra;
        public int WndExtra;
        public IntPtr Instance;
        public IntPtr Icon;
        public IntPtr Cursor;
        public IntPtr Background;
        public string? MenuName;
        public string ClassName;
        public IntPtr SmallIcon;
    }

    [StructLayout(LayoutKind.Sequential)]
    private struct Msg
    {
        public IntPtr Hwnd;
        public uint Message;
        public IntPtr WParam;
        public IntPtr LParam;
        public uint Time;
        public Point Point;
    }

    [StructLayout(LayoutKind.Sequential)]
    private struct Rect
    {
        public int Left, Top, Right, Bottom;
    }

    [StructLayout(LayoutKind.Sequential)]
    private struct MonitorInfo
    {
        public int Size;
        public Rect Monitor;
        public Rect Work;
        public uint Flags;
    }

    [StructLayout(LayoutKind.Sequential)]
    private struct Point
    {
        public int X, Y;
        public Point(int x, int y) { X = x; Y = y; }
    }

    [StructLayout(LayoutKind.Sequential)]
    private struct Size
    {
        public int Width, Height;
        public Size(int width, int height) { Width = width; Height = height; }
    }

    [StructLayout(LayoutKind.Sequential, Pack = 1)]
    private struct BlendFunction
    {
        public byte BlendOp;
        public byte BlendFlags;
        public byte SourceConstantAlpha;
        public byte AlphaFormat;
    }

    private static readonly Color Red = Color.FromArgb(255, 255, 92, 108);
    private static readonly Color TitleColor = Color.FromArgb(255, 242, 244, 248);

    private enum VizStyle
    {
        Waves,
        Bars
    }

    private readonly record struct OverlayPalette(Color Accent, Color WaveA, Color WaveB, Color WaveC);

    private static readonly OverlayPalette Lavender = new(
        Color.FromArgb(255, 0x7A, 0x5C, 0xFF),
        Color.FromArgb(255, 0x59, 0x36, 0xFF),
        Color.FromArgb(255, 0xC9, 0xA7, 0xFF),
        Color.FromArgb(255, 0xFF, 0x6F, 0xB5));
    private static readonly OverlayPalette Mint = new(
        Color.FromArgb(255, 0x0F, 0xBF, 0xA0),
        Color.FromArgb(255, 0x0B, 0x9C, 0x86),
        Color.FromArgb(255, 0x35, 0xD6, 0xFF),
        Color.FromArgb(255, 0xA4, 0x6B, 0xFF));
    private static readonly OverlayPalette Sunset = new(
        Color.FromArgb(255, 0xFF, 0x6B, 0x4F),
        Color.FromArgb(255, 0xFF, 0x5A, 0x3C),
        Color.FromArgb(255, 0xFF, 0x9F, 0x1C),
        Color.FromArgb(255, 0xFF, 0xD8, 0x4D));
    private static readonly OverlayPalette Graphite = new(
        Color.FromArgb(255, 0x6E, 0x6A, 0x8A),
        Color.FromArgb(255, 0x4B, 0x47, 0x60),
        Color.FromArgb(255, 0xB9, 0xB4, 0xCC),
        Color.FromArgb(255, 0x7E, 0x78, 0x99));

    private readonly object _gate = new();
    private readonly ManualResetEventSlim _ready = new();
    private readonly WndProc _wndProc;
    private readonly Thread _thread;
    private readonly Stopwatch _watch = new();

    private double _pendingLevel;
    private bool _listening;
    private VizStyle _viz = VizStyle.Waves;
    private OverlayPalette _palette = Lavender;
    private IntPtr _hwnd;
    private volatile bool _disposed;

    private double _level;
    private double _targetLevel;
    private double _phase;
    private double _blink;
    private int _x;
    private int _y;
    private int _width;
    private int _height;
    private float _scale = 1;
    private float _fontScale = -1;
    private Font? _timerFont;
    private VizStyle _renderViz = VizStyle.Waves;
    private OverlayPalette _renderPalette = Lavender;

    public DictationOverlay()
    {
        _wndProc = WindowProc;
        _thread = new Thread(ThreadMain)
        {
            IsBackground = true,
            Name = "ECHOES dictation overlay"
        };
        _thread.SetApartmentState(ApartmentState.STA);
        _thread.Start();
        _ready.Wait(3000);
    }

    public void BeginListening()
    {
        if (_disposed) return;
        lock (_gate)
        {
            _listening = true;
            _pendingLevel = 0;
        }
        Post(WmAppUpdate);
    }

    public void SetLevel(double level)
    {
        lock (_gate)
        {
            _pendingLevel = Math.Clamp(level, 0, 1);
        }
    }

    public void SetStyle(string? viz, string? palette)
    {
        var style = string.Equals(viz, "bars", StringComparison.OrdinalIgnoreCase)
            ? VizStyle.Bars
            : VizStyle.Waves;
        var colors = (palette ?? "").ToLowerInvariant() switch
        {
            "mint" => Mint,
            "sunset" => Sunset,
            "graphite" => Graphite,
            _ => Lavender
        };

        lock (_gate)
        {
            _viz = style;
            _palette = colors;
        }
    }

    public void Dismiss()
    {
        lock (_gate)
        {
            _listening = false;
        }
        Post(WmAppUpdate);
    }

    private void Post(uint message)
    {
        var hwnd = _hwnd;
        if (hwnd != IntPtr.Zero) PostMessage(hwnd, message, IntPtr.Zero, IntPtr.Zero);
    }

    private void ThreadMain()
    {
        try
        {
            var instance = GetModuleHandle(null);
            var windowClass = new WndClassEx
            {
                Size = (uint)Marshal.SizeOf<WndClassEx>(),
                WndProc = Marshal.GetFunctionPointerForDelegate(_wndProc),
                Instance = instance,
                ClassName = ClassName
            };

            if (RegisterClassEx(ref windowClass) == 0)
            {
                DesktopLog.Write("Overlay RegisterClassEx failed: " + Marshal.GetLastWin32Error());
                return;
            }

            _hwnd = CreateWindowEx(
                WsExTopmost | WsExTransparent | WsExToolWindow | WsExLayered | WsExNoActivate,
                ClassName,
                "ECHOES",
                WsPopup,
                0, 0, (int)WidthDip, (int)HeightDip,
                IntPtr.Zero, IntPtr.Zero, instance, IntPtr.Zero);

            if (_hwnd == IntPtr.Zero)
            {
                DesktopLog.Write("Overlay CreateWindowEx failed: " + Marshal.GetLastWin32Error());
                return;
            }

            DesktopLog.Write("Overlay window created");
            _ready.Set();

            while (GetMessage(out var message, IntPtr.Zero, 0, 0) > 0)
            {
                TranslateMessage(ref message);
                DispatchMessage(ref message);
            }
        }
        catch (Exception ex)
        {
            DesktopLog.Write("Overlay thread failed: " + ex);
        }
        finally
        {
            _ready.Set();
        }
    }

    private IntPtr WindowProc(IntPtr hwnd, uint message, IntPtr wParam, IntPtr lParam)
    {
        switch (message)
        {
            case WmAppUpdate:
                ApplyState();
                return IntPtr.Zero;
            case WmTimer:
                OnTick();
                return IntPtr.Zero;
            case WmPaint:
                Render();
                return IntPtr.Zero;
            case WmNcHitTest:
                return new IntPtr(HtTransparent);
            case WmClose:
                DestroyWindow(hwnd);
                return IntPtr.Zero;
            case WmDestroy:
                KillTimer(hwnd, new IntPtr(TimerId));
                PostQuitMessage(0);
                return IntPtr.Zero;
        }

        return DefWindowProc(hwnd, message, wParam, lParam);
    }

    private void ApplyState()
    {
        bool listening;
        VizStyle viz;
        OverlayPalette palette;
        lock (_gate)
        {
            listening = _listening;
            viz = _viz;
            palette = _palette;
        }

        if (!listening)
        {
            _watch.Stop();
            KillTimer(_hwnd, new IntPtr(TimerId));
            ShowWindow(_hwnd, SwHide);
            return;
        }

        _renderViz = viz;
        _renderPalette = palette;
        _level = 0;
        _targetLevel = 0;
        _phase = 0;
        _blink = 0;
        _watch.Restart();

        PositionWindow();
        ShowWindow(_hwnd, SwShowNoActivate);
        SetWindowPos(_hwnd, new IntPtr(-1), _x, _y, _width, _height, SwpNoActivate | SwpShowWindow);
        SetTimer(_hwnd, new IntPtr(TimerId), 33, IntPtr.Zero);
        Render();
    }

    private void PositionWindow()
    {
        var foreground = GetForegroundWindow();
        var monitor = MonitorFromWindow(foreground, MonitorDefaultToNearest);
        var info = new MonitorInfo { Size = Marshal.SizeOf<MonitorInfo>() };
        var dpi = GetDpiForSystem();

        if (monitor != IntPtr.Zero && GetMonitorInfo(monitor, ref info))
        {
            if (GetDpiForMonitor(monitor, MdtEffectiveDpi, out var dpiX, out _) == 0 && dpiX > 0)
            {
                dpi = dpiX;
            }
        }
        else if (!SystemParametersInfo(SpiGetWorkArea, 0, out var work, 0))
        {
            info.Work = new Rect { Right = 1920, Bottom = 1080 };
        }
        else
        {
            info.Work = work;
        }

        _scale = Math.Max(1f, dpi / 96f);
        _width = (int)(WidthDip * _scale);
        _height = (int)(HeightDip * _scale);
        var margin = (int)(BottomMarginDip * _scale);
        _x = info.Work.Left + (info.Work.Right - info.Work.Left - _width) / 2;
        _y = info.Work.Bottom - _height - margin;
    }

    private void OnTick()
    {
        lock (_gate)
        {
            _targetLevel = _pendingLevel;
            _pendingLevel *= 0.86;
        }

        _level += (_targetLevel - _level) * 0.32;
        _phase += 0.24;
        _blink += 0.16;
        Render();
    }

    private void Render()
    {
        if (_width <= 0 || _height <= 0) return;

        using var bitmap = new Bitmap(_width, _height, PixelFormat.Format32bppPArgb);
        using (var graphics = Graphics.FromImage(bitmap))
        {
            graphics.SmoothingMode = SmoothingMode.AntiAlias;
            graphics.TextRenderingHint = TextRenderingHint.AntiAliasGridFit;
            graphics.Clear(Color.Transparent);

            var s = _scale;
            var width = WidthDip * s;
            var height = HeightDip * s;

            using (var path = RoundedRect(new RectangleF(0.5f, 0.5f, width - 1, height - 1), height / 2))
            using (var fill = new SolidBrush(Color.FromArgb(246, 17, 19, 26)))
            using (var border = new Pen(Color.FromArgb(43, 255, 255, 255), Math.Max(1, s)))
            {
                graphics.FillPath(fill, path);
                graphics.DrawPath(border, path);
            }
            var pill = RoundedRect(new RectangleF(0.5f, 0.5f, width - 1, height - 1), height / 2);

            var blink = 0.3 + 0.7 * (0.5 + 0.5 * Math.Sin(_blink * 1.6));
            var dotSize = 9 * s;
            var dotX = 20 * s;
            var dotY = (height - dotSize) / 2;
            using (var glow = new SolidBrush(Color.FromArgb((int)(45 * blink), Red)))
            {
                var glowSize = 18 * s;
                graphics.FillEllipse(glow, dotX + (dotSize - glowSize) / 2, dotY + (dotSize - glowSize) / 2, glowSize, glowSize);
            }
            using (var dot = new SolidBrush(Color.FromArgb((int)(blink * 255), Red)))
            {
                graphics.FillEllipse(dot, dotX, dotY, dotSize, dotSize);
            }

            EnsureFonts(s);
            using (var format = new StringFormat { LineAlignment = StringAlignment.Center })
            using (var brush = new SolidBrush(TitleColor))
            {
                graphics.DrawString(FormatTime(_watch.Elapsed), _timerFont!, brush,
                    new RectangleF(34 * s, 0, 52 * s, height), format);
            }

            DrawViz(graphics, s, height);
            DrawRadialFade(graphics, s, height, pill);
            pill.Dispose();
        }

        PushBitmap(bitmap);
    }

    private void DrawViz(Graphics graphics, float s, float height)
    {
        if (_renderViz == VizStyle.Bars) DrawSpectrum(graphics, s, height);
        else DrawWaves(graphics, s, height);
    }

    private void DrawRadialFade(Graphics graphics, float s, float height, GraphicsPath clip)
    {
        var centerX = 126 * s;
        var centerY = height / 2;
        var radiusX = 44 * s;
        var radiusY = 22 * s;

        graphics.SetClip(clip);
        using var path = new GraphicsPath();
        path.AddEllipse(centerX - radiusX, centerY - radiusY, radiusX * 2, radiusY * 2);
        using var brush = new PathGradientBrush(path)
        {
            CenterColor = Color.FromArgb(0, 17, 19, 26),
            SurroundColors = new[] { Color.FromArgb(246, 17, 19, 26) }
        };
        graphics.FillPath(brush, path);
        graphics.ResetClip();
    }

    private void DrawWaves(Graphics graphics, float s, float height)
    {
        var left = 92 * s;
        var right = 160 * s;
        var width = right - left;
        var center = height / 2;
        var energy = Math.Clamp(0.15 + _level * 3.0, 0.15, 1.0);
        var spread = 7.5f * s;
        var amplitude = (2f + 6.2f * (float)energy) * s;
        const int lines = 6;
        const int points = 40;

        for (var line = 0; line < lines; line++)
        {
            var off = -1f + 2f * line / (lines - 1);
            var edge = Math.Abs(off);
            var ampF = 0.3f + 0.7f * (float)Math.Pow(1 - edge, 1.6);
            var amp = amplitude * ampF;
            var path = new PointF[points];

            for (var i = 0; i < points; i++)
            {
                var u = i / (float)(points - 1);
                var env = (float)Math.Pow(Math.Sin(Math.PI * u), 1.15);
                var y = center +
                    off * spread * env +
                    amp * env * (float)Math.Sin(u * Math.PI * 2 * (1.3 + line * 0.02) + _phase * (0.85 + line * 0.02) + line * 0.14) +
                    amp * 0.32f * env * (float)Math.Sin(u * Math.PI * 2 * (2.7 + line * 0.04) - _phase * 1.1 + line * 0.2);
                path[i] = new PointF(left + width * u, y);
            }

            var color = line % 2 == 0 ? _renderPalette.Accent : _renderPalette.WaveB;
            var alpha = (int)((0.45 + 0.45 * energy) * (1 - 0.35 * edge) * 255);
            using var pen = new Pen(Color.FromArgb(alpha, color), Math.Max(1f, (1.5f - 0.35f * (float)edge) * s))
            {
                StartCap = LineCap.Round,
                EndCap = LineCap.Round,
                LineJoin = LineJoin.Round
            };
            graphics.DrawLines(pen, path);
        }

        var dotSize = 2.4f * s;
        using var endpoint = new SolidBrush(Color.FromArgb(210, _renderPalette.WaveB));
        graphics.FillEllipse(endpoint, left - dotSize / 2, center - dotSize / 2, dotSize, dotSize);
        graphics.FillEllipse(endpoint, right - dotSize / 2, center - dotSize / 2, dotSize, dotSize);
    }

    private void DrawSpectrum(Graphics graphics, float s, float height)
    {
        var left = 92 * s;
        var right = 168 * s;
        var width = right - left;
        var center = height / 2;
        var energy = Math.Clamp(0.15 + _level * 3.0, 0.15, 1.0);
        const int count = 22;
        var gap = width / (count - 1);

        using var pen = new Pen(Color.FromArgb(235, _renderPalette.Accent), Math.Max(1f, 1.7f * s))
        {
            StartCap = LineCap.Round,
            EndCap = LineCap.Round
        };

        for (var i = 0; i < count; i++)
        {
            var u = i / (float)(count - 1);
            var edge = Math.Pow(Math.Sin(Math.PI * u), 0.6);
            var hump = Math.Exp(-Math.Pow((u - 0.5) / 0.13, 2)) * 1.15 +
                       Math.Exp(-Math.Pow((u - 0.25) / 0.085, 2)) * 0.46 +
                       Math.Exp(-Math.Pow((u - 0.75) / 0.085, 2)) * 0.42 + 0.05;
            var wob = 0.58 + 0.42 * Math.Sin(i * 0.6 + _phase * 1.7) * Math.Sin(i * 0.19 - _phase * 0.6);
            var barHeight = (float)(1.4 + 19 * energy * hump * edge * wob) * s;
            var x = left + i * gap;
            graphics.DrawLine(pen, x, center - barHeight, x, center + barHeight);
        }
    }

    private void EnsureFonts(float scale)
    {
        if (_timerFont != null && Math.Abs(_fontScale - scale) < 0.01f) return;

        _timerFont?.Dispose();
        _fontScale = scale;
        _timerFont = new Font("Consolas", 12.5f * scale, FontStyle.Bold, GraphicsUnit.Pixel);
    }

    private void DisposeFonts()
    {
        _timerFont?.Dispose();
        _timerFont = null;
    }

    private static string FormatTime(TimeSpan value)
    {
        var total = (int)value.TotalSeconds;
        return total >= 3600
            ? $"{total / 3600}:{total / 60 % 60:00}:{total % 60:00}"
            : $"{total / 60}:{total % 60:00}";
    }

    private void PushBitmap(Bitmap bitmap)
    {
        var screenDc = GetDC(IntPtr.Zero);
        var memoryDc = CreateCompatibleDC(screenDc);
        var hBitmap = bitmap.GetHbitmap(Color.FromArgb(0));
        var oldBitmap = SelectObject(memoryDc, hBitmap);

        try
        {
            var destination = new Point(_x, _y);
            var source = new Point(0, 0);
            var size = new Size(_width, _height);
            var blend = new BlendFunction
            {
                BlendOp = 0,
                BlendFlags = 0,
                SourceConstantAlpha = 255,
                AlphaFormat = 1
            };

            UpdateLayeredWindow(_hwnd, screenDc, ref destination, ref size, memoryDc, ref source, 0, ref blend, 2);
        }
        finally
        {
            SelectObject(memoryDc, oldBitmap);
            DeleteObject(hBitmap);
            DeleteDC(memoryDc);
            ReleaseDC(IntPtr.Zero, screenDc);
        }
    }

    private static GraphicsPath RoundedRect(RectangleF bounds, float radius)
    {
        var path = new GraphicsPath();
        var diameter = radius * 2;
        path.AddArc(bounds.Left, bounds.Top, diameter, diameter, 180, 90);
        path.AddArc(bounds.Right - diameter, bounds.Top, diameter, diameter, 270, 90);
        path.AddArc(bounds.Right - diameter, bounds.Bottom - diameter, diameter, diameter, 0, 90);
        path.AddArc(bounds.Left, bounds.Bottom - diameter, diameter, diameter, 90, 90);
        path.CloseFigure();
        return path;
    }

    public void Dispose()
    {
        if (_disposed) return;
        _disposed = true;

        var hwnd = _hwnd;
        if (hwnd != IntPtr.Zero) PostMessage(hwnd, WmClose, IntPtr.Zero, IntPtr.Zero);
        _thread.Join(1500);
        DisposeFonts();
        _ready.Dispose();
    }
}
