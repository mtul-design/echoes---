using System.Runtime.InteropServices;

namespace Echoes.Desktop.Dictation;

/// <summary>Global push-to-talk on a bare key. RegisterHotKey cannot register modifiers alone.</summary>
internal sealed class PushToTalk : IDisposable
{
    private const int WhKeyboardLl = 13;
    private const int WmKeyDown = 0x0100;
    private const int WmKeyUp = 0x0101;
    private const int WmSysKeyDown = 0x0104;
    private const int WmSysKeyUp = 0x0105;
    private const uint VkRControl = 0xA3;

    [DllImport("user32.dll", SetLastError = true)]
    private static extern IntPtr SetWindowsHookEx(int idHook, HookProc lpfn, IntPtr hMod, uint dwThreadId);

    [DllImport("user32.dll", SetLastError = true)]
    private static extern bool UnhookWindowsHookEx(IntPtr hhk);

    [DllImport("user32.dll")]
    private static extern IntPtr CallNextHookEx(IntPtr hhk, int nCode, IntPtr wParam, IntPtr lParam);

    [DllImport("kernel32.dll", CharSet = CharSet.Unicode)]
    private static extern IntPtr GetModuleHandle(string? lpModuleName);

    private delegate IntPtr HookProc(int nCode, IntPtr wParam, IntPtr lParam);

    [StructLayout(LayoutKind.Sequential)]
    private struct KbdLlHookStruct
    {
        public uint VkCode;
        public uint ScanCode;
        public uint Flags;
        public uint Time;
        public UIntPtr ExtraInfo;
    }

    private IntPtr _hook;
    private HookProc? _proc;
    private bool _down;
    private bool _usedAsModifier;

    public event Action? Pressed;
    public event Action? Released;
    public event Action? Cancelled;

    public bool Start()
    {
        if (_hook != IntPtr.Zero) return true;

        _proc = HookCallback;
        _hook = SetWindowsHookEx(WhKeyboardLl, _proc, GetModuleHandle(null), 0);
        if (_hook == IntPtr.Zero)
        {
            DesktopLog.Write($"PushToTalk hook failed: {Marshal.GetLastWin32Error()}");
            _proc = null;
            return false;
        }

        return true;
    }

    private IntPtr HookCallback(int nCode, IntPtr wParam, IntPtr lParam)
    {
        if (nCode >= 0)
        {
            try
            {
                var data = Marshal.PtrToStructure<KbdLlHookStruct>(lParam);
                var message = wParam.ToInt32();

                if (data.VkCode == VkRControl)
                {
                    if (message is WmKeyDown or WmSysKeyDown)
                    {
                        if (!_down)
                        {
                            _down = true;
                            _usedAsModifier = false;
                            Pressed?.Invoke();
                        }
                    }
                    else if (message is WmKeyUp or WmSysKeyUp && _down)
                    {
                        _down = false;
                        if (_usedAsModifier) _usedAsModifier = false;
                        else Released?.Invoke();
                    }
                }
                else if (_down && !_usedAsModifier && message is WmKeyDown or WmSysKeyDown)
                {
                    // Right Ctrl + another key stays a normal shortcut, not a dictation.
                    _usedAsModifier = true;
                    Cancelled?.Invoke();
                }
            }
            catch (Exception ex)
            {
                DesktopLog.Write("PushToTalk callback error: " + ex.Message);
            }
        }

        return CallNextHookEx(_hook, nCode, wParam, lParam);
    }

    public void Dispose()
    {
        if (_hook == IntPtr.Zero) return;
        UnhookWindowsHookEx(_hook);
        _hook = IntPtr.Zero;
        _proc = null;
        _down = false;
    }
}
