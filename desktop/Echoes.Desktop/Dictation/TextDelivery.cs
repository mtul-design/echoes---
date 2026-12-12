using System.Runtime.InteropServices;
using System.Text;
using System.Windows.Automation;
using System.Windows.Threading;

namespace Echoes.Desktop.Dictation;

internal static class TextDelivery
{
    private const byte VkControl = 0x11;
    private const byte VkV = 0x56;
    private const uint KeyEventKeyUp = 0x0002;

    [DllImport("user32.dll")]
    private static extern void keybd_event(byte virtualKey, byte scanCode, uint flags, UIntPtr extraInfo);

    [DllImport("user32.dll")]
    private static extern IntPtr GetForegroundWindow();

    [DllImport("user32.dll")]
    private static extern uint GetWindowThreadProcessId(IntPtr hWnd, out uint processId);

    [DllImport("user32.dll")]
    private static extern bool GetGUIThreadInfo(uint idThread, ref GuiThreadInfo info);

    [DllImport("user32.dll", CharSet = CharSet.Unicode)]
    private static extern int GetClassName(IntPtr hWnd, StringBuilder className, int maxCount);

    private struct Rect
    {
        public int Left, Top, Right, Bottom;
    }

    private struct GuiThreadInfo
    {
        public int Size;
        public uint Flags;
        public IntPtr ActiveWindow;
        public IntPtr FocusWindow;
        public IntPtr CaptureWindow;
        public IntPtr MenuOwnerWindow;
        public IntPtr MoveSizeWindow;
        public IntPtr CaretWindow;
        public Rect CaretRect;
    }

    public static bool Copy(string text)
    {
        for (var attempt = 0; attempt < 4; attempt++)
        {
            try
            {
                Clipboard.SetText(text);
                return true;
            }
            catch
            {
                Thread.Sleep(40);
            }
        }

        return false;
    }

    public static async Task<bool> IsFocusedInputAsync()
    {
        try
        {
            return await Task.Run(() =>
            {
                var focused = AutomationElement.FocusedElement;
                if (focused == null) return false;

                var controlType = focused.Current.ControlType;
                if (controlType != ControlType.Edit && controlType != ControlType.Document) return false;
                if (!focused.Current.IsEnabled || !focused.Current.IsKeyboardFocusable) return false;

                if (focused.TryGetCurrentPattern(ValuePattern.Pattern, out var valuePattern))
                {
                    return !((ValuePattern)valuePattern).Current.IsReadOnly;
                }

                return true;
            }).WaitAsync(TimeSpan.FromSeconds(2));
        }
        catch
        {
            return false;
        }
    }

    public static void PasteWithCtrlV()
    {
        keybd_event(VkControl, 0, 0, UIntPtr.Zero);
        keybd_event(VkV, 0, 0, UIntPtr.Zero);
        keybd_event(VkV, 0, KeyEventKeyUp, UIntPtr.Zero);
        keybd_event(VkControl, 0, KeyEventKeyUp, UIntPtr.Zero);
    }

    public static bool HasEditableFocus()
    {
        try
        {
            var foreground = GetForegroundWindow();
            if (foreground == IntPtr.Zero) return false;

            var threadId = GetWindowThreadProcessId(foreground, out _);
            var info = new GuiThreadInfo { Size = Marshal.SizeOf<GuiThreadInfo>() };
            if (!GetGUIThreadInfo(threadId, ref info)) return false;

            if (info.CaretWindow != IntPtr.Zero) return true;
            if (info.FocusWindow == IntPtr.Zero) return false;

            var className = new StringBuilder(256);
            GetClassName(info.FocusWindow, className, className.Capacity);
            var value = className.ToString();
            return value.Contains("edit", StringComparison.OrdinalIgnoreCase) ||
                   value.Contains("rich", StringComparison.OrdinalIgnoreCase) ||
                   value.Contains("scintilla", StringComparison.OrdinalIgnoreCase);
        }
        catch
        {
            return false;
        }
    }
}
