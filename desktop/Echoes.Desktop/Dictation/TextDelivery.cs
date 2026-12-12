using Windows.ApplicationModel.DataTransfer;

namespace Echoes.Desktop.Dictation;

internal static class TextDelivery
{
    public static bool TryCopy(string text)
    {
        for (var attempt = 0; attempt < 4; attempt++)
        {
            try
            {
                var package = new DataPackage();
                package.SetText(text);
                Clipboard.SetContent(package);
                Clipboard.Flush();
                return true;
            }
            catch
            {
                Thread.Sleep(40);
            }
        }

        return false;
    }
}
