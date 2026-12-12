using System.Runtime.InteropServices;

namespace Echoes.Desktop;

internal sealed class GlobalHotkeys : IDisposable
{
    public const int MainHotkeyId = 0xEC40;

    private const uint ModAlt = 0x0001;
    private const uint ModControl = 0x0002;
    private const uint ModShift = 0x0004;
    private const uint ModNoRepeat = 0x4000;
    private const uint VkSpace = 0x20;
    private const int WmHotkey = 0x0312;
    private const int GwlWndProc = -4;
    private static readonly IntPtr HwndMessage = new(-3);

    [DllImport("user32.dll", SetLastError = true, CharSet = CharSet.Unicode)]
    private static extern IntPtr CreateWindowEx(
        uint exStyle, string className, string? windowName, uint style,
        int x, int y, int width, int height,
        IntPtr parent, IntPtr menu, IntPtr instance, IntPtr param);

    [DllImport("user32.dll")]
    private static extern bool DestroyWindow(IntPtr hWnd);

    [DllImport("user32.dll", SetLastError = true)]
    private static extern bool RegisterHotKey(IntPtr hWnd, int id, uint modifiers, uint virtualKey);

    [DllImport("user32.dll")]
    private static extern bool UnregisterHotKey(IntPtr hWnd, int id);

    [DllImport("user32.dll", SetLastError = true)]
    private static extern IntPtr SetWindowLongPtr(IntPtr hWnd, int index, IntPtr newLong);

    [DllImport("user32.dll", CharSet = CharSet.Unicode)]
    private static extern IntPtr DefWindowProc(IntPtr hWnd, uint msg, IntPtr wParam, IntPtr lParam);

    private delegate IntPtr WndProcDelegate(IntPtr hWnd, uint msg, IntPtr wParam, IntPtr lParam);

    private IntPtr _hwnd;
    private WndProcDelegate? _wndProc;
    private bool _registered;

    public event Action<int>? HotkeyPressed;

    public bool Register(IntPtr ownerHwnd) => Register(ownerHwnd, ModControl | ModAlt, VkSpace);

    public void Suspend()
    {
        if (_hwnd == IntPtr.Zero || !_registered) return;
        UnregisterHotKey(_hwnd, MainHotkeyId);
        _registered = false;
    }

    public bool Register(IntPtr ownerHwnd, uint modifiers, uint virtualKey)
    {
        if (_hwnd == IntPtr.Zero)
        {
            _hwnd = CreateWindowEx(0, "STATIC", "", 0, 0, 0, 0, 0, HwndMessage, IntPtr.Zero, IntPtr.Zero, IntPtr.Zero);
            if (_hwnd == IntPtr.Zero)
            {
                DesktopLog.Write($"Hotkey window failed: {Marshal.GetLastWin32Error()}");
                return false;
            }

            _wndProc = WndProc;
            SetWindowLongPtr(_hwnd, GwlWndProc, Marshal.GetFunctionPointerForDelegate(_wndProc));
        }

        if (_registered)
        {
            UnregisterHotKey(_hwnd, MainHotkeyId);
            _registered = false;
        }

        _registered = RegisterHotKey(_hwnd, MainHotkeyId, modifiers | ModNoRepeat, virtualKey);
        if (!_registered)
        {
            DesktopLog.Write($"RegisterHotKey failed: {Marshal.GetLastWin32Error()}");
        }

        return _registered;
    }

    private IntPtr WndProc(IntPtr hWnd, uint msg, IntPtr wParam, IntPtr lParam)
    {
        if (msg == WmHotkey)
        {
            HotkeyPressed?.Invoke(wParam.ToInt32());
            return IntPtr.Zero;
        }

        return DefWindowProc(hWnd, msg, wParam, lParam);
    }

    public void Dispose()
    {
        if (_hwnd == IntPtr.Zero) return;
        if (_registered) UnregisterHotKey(_hwnd, MainHotkeyId);
        DestroyWindow(_hwnd);
        _hwnd = IntPtr.Zero;
        _wndProc = null;
    }
}
