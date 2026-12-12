using System.Threading;
using System.Windows;

namespace Echoes.Desktop;

public partial class App : System.Windows.Application
{
    private Mutex? _singleInstance;

    protected override void OnStartup(StartupEventArgs e)
    {
        DesktopLog.Write("App.OnStartup");
        DispatcherUnhandledException += (_, args) =>
        {
            DesktopLog.Write("UNHANDLED: " + args.Exception);
        };
        AppDomain.CurrentDomain.UnhandledException += (_, args) =>
        {
            DesktopLog.Write("DOMAIN UNHANDLED: " + args.ExceptionObject);
        };
        TaskScheduler.UnobservedTaskException += (_, args) =>
        {
            DesktopLog.Write("TASK UNHANDLED: " + args.Exception);
        };

        _singleInstance = new Mutex(true, "ECHOES.Desktop.SingleInstance", out var created);
        if (!created)
        {
            DesktopLog.Write("Second instance; exiting");
            Shutdown();
            return;
        }

        base.OnStartup(e);
    }

    protected override void OnExit(ExitEventArgs e)
    {
        DesktopLog.Write("App.OnExit");
        _singleInstance?.Dispose();
        base.OnExit(e);
    }
}
