using System.Threading;
using Microsoft.UI.Xaml;

namespace Echoes.Desktop;

public partial class App : Application
{
    private Mutex? _singleInstance;

    public static MainWindow? MainWindow { get; private set; }

    public App()
    {
        DesktopLog.Write("App ctor");
        InitializeComponent();
        RequestedTheme = ApplicationTheme.Dark;

        AppDomain.CurrentDomain.UnhandledException += (_, args) =>
        {
            DesktopLog.Write("DOMAIN UNHANDLED: " + args.ExceptionObject);
        };
        TaskScheduler.UnobservedTaskException += (_, args) =>
        {
            DesktopLog.Write("TASK UNHANDLED: " + args.Exception);
        };
        UnhandledException += (_, args) =>
        {
            DesktopLog.Write("UNHANDLED: " + args.Exception);
        };

        _singleInstance = new Mutex(true, "ECHOES.Desktop.SingleInstance", out var created);
        if (!created)
        {
            DesktopLog.Write("Second instance; exiting");
            Environment.Exit(0);
        }
    }

    protected override void OnLaunched(LaunchActivatedEventArgs args)
    {
        DesktopLog.Write("App.OnLaunched");
        MainWindow = new MainWindow();
        MainWindow.Activate();
    }
}
