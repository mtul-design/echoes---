using System.Runtime.InteropServices;

namespace Echoes.Desktop.Dictation;

/// <summary>Global hold-to-record binding. Works with bare modifiers and arbitrary modifier + key combos.</summary>
internal sealed class PushToTalk : IDisposable
{
    private const int WhKeyboardLl = 13;
    private const int WmKeyDown = 0x0100;
    private const int WmKeyUp = 0x0101;
    private const int WmSysKeyDown = 0x0104;
    private const int WmSysKeyUp = 0x0105;

    public const uint ModCtrl = 0x1;
    public const uint ModAlt = 0x2;
    public const uint ModShift = 0x4;
    public const uint ModWin = 0x8;

    [DllImport("user32.dll", SetLastError = true)]
    private static extern IntPtr SetWindowsHookEx(int idHook, HookProc lpfn, IntPtr hMod, uint dwThreadId);

    [DllImport("user32.dll", SetLastError = true)]
    private static extern bool UnhookWindowsHookEx(IntPtr hhk);

    [DllImport("user32.dll")]
    private static extern IntPtr CallNextHookEx(IntPtr hhk, int nCode, IntPtr wParam, IntPtr lParam);

    [DllImport("kernel32.dll", CharSet = CharSet.Unicode)]
    private static extern IntPtr GetModuleHandle(string? lpModuleName);

    [DllImport("user32.dll")]
    private static extern short GetAsyncKeyState(int virtualKey);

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
    private uint _modifiers;
    private uint _key = 0xA3; // right Ctrl
    private bool _down;
    private bool _usedAsModifier;
    private bool _paused;

    public event Action? Pressed;
    public event Action? Released;
    public event Action? Cancelled;

    public void SetHotkey(uint modifiers, uint key)
    {
        _modifiers = modifiers;
        _key = key;
        _down = false;
        _usedAsModifier = false;
    }

    public void Pause()
    {
        _paused = true;
        _down = false;
        _usedAsModifier = false;
    }

    public void Resume()
    {
        _paused = false;
        _down = false;
        _usedAsModifier = false;
    }

    public static bool IsModifierKey(uint key) =>
        key is >= 0xA0 and <= 0xA5 or 0x5B or 0x5C;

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

    private static bool Held(int virtualKey) => (GetAsyncKeyState(virtualKey) & 0x8000) != 0;

    private static uint CurrentModifiers()
    {
        uint value = 0;
        if (Held(0x11)) value |= ModCtrl;
        if (Held(0x12)) value |= ModAlt;
        if (Held(0x10)) value |= ModShift;
        if (Held(0x5B) || Held(0x5C)) value |= ModWin;
        return value;
    }

    private static bool IsRequiredModifier(uint vk, uint modifiers)
    {
        if ((modifiers & ModCtrl) != 0 && (vk == 0x11 || vk is 0xA2 or 0xA3)) return true;
        if ((modifiers & ModAlt) != 0 && (vk == 0x12 || vk is 0xA4 or 0xA5)) return true;
        if ((modifiers & ModShift) != 0 && (vk == 0x10 || vk is 0xA0 or 0xA1)) return true;
        if ((modifiers & ModWin) != 0 && vk is 0x5B or 0x5C) return true;
        return false;
    }

    private IntPtr HookCallback(int nCode, IntPtr wParam, IntPtr lParam)
    {
        var suppress = false;

        if (nCode >= 0 && !_paused)
        {
            try
            {
                var data = Marshal.PtrToStructure<KbdLlHookStruct>(lParam);
                var message = wParam.ToInt32();
                var trigger = data.VkCode == _key;
                var down = message is WmKeyDown or WmSysKeyDown;
                var up = message is WmKeyUp or WmSysKeyUp;
                var currentModifiers = CurrentModifiers();
                var modifiersMatch = (currentModifiers & _modifiers) == _modifiers &&
                                     (IsModifierKey(_key) || (currentModifiers & ~_modifiers) == 0);

                if (!_down && trigger && down && modifiersMatch)
                {
                    _down = true;
                    _usedAsModifier = false;
                    suppress = !IsModifierKey(_key);
                    Pressed?.Invoke();
                }
                else if (_down && (up && (trigger || IsRequiredModifier(data.VkCode, _modifiers))))
                {
                    _down = false;
                    if (_usedAsModifier)
                    {
                        _usedAsModifier = false;
                    }
                    else
                    {
                        suppress = !IsModifierKey(_key);
                        Released?.Invoke();
                    }
                }
                else if (_down && !_usedAsModifier && down && !trigger)
                {
                    // The binding + another key stays a normal shortcut, not a dictation.
                    _usedAsModifier = true;
                    Cancelled?.Invoke();
                }
            }
            catch (Exception ex)
            {
                DesktopLog.Write("PushToTalk callback error: " + ex.Message);
            }
        }

        return suppress ? new IntPtr(1) : CallNextHookEx(_hook, nCode, wParam, lParam);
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
