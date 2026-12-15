namespace Echoes.Desktop.Audio;

internal enum RecordingMode
{
    Microphone,
    Computer,
    Dialogue
}

/// <summary>Records microphone, computer sound or both (dialogue) into one 16 kHz mono WAV.</summary>
internal sealed class RecordingSession : IDisposable
{
    private readonly RecordingMode _mode;
    private MicrophoneCapture? _microphone;
    private SystemAudioSession? _system;
    private string? _finalPath;
    private bool _started;
    private bool _stopped;

    public RecordingSession(RecordingMode mode)
    {
        _mode = mode;
    }

    public event Action<double>? LevelChanged;

    public string DeviceName { get; private set; } = "Запись";
    public string Format { get; private set; } = "16 kHz mono";

    public void Start()
    {
        if (_started) return;

        if (_mode is RecordingMode.Microphone or RecordingMode.Dialogue)
        {
            _microphone = new MicrophoneCapture();
            _microphone.LevelChanged += OnLevel;
        }

        if (_mode is RecordingMode.Computer or RecordingMode.Dialogue)
        {
            _system = new SystemAudioSession();
            _system.LevelChanged += OnLevel;
        }

        try
        {
            _system?.Start();
            _microphone?.Start();
        }
        catch (Exception ex)
        {
            var mic = _microphone;
            var system = _system;
            _microphone = null;
            _system = null;
            if (mic != null)
            {
                mic.LevelChanged -= OnLevel;
                mic.Dispose();
            }
            if (system != null)
            {
                system.LevelChanged -= OnLevel;
                system.Dispose();
            }

            throw new InvalidOperationException(ex.Message, ex);
        }

        _started = true;
        DeviceName = _mode switch
        {
            RecordingMode.Microphone => "Микрофон",
            RecordingMode.Computer => _system?.DeviceName ?? "Звук с компьютера",
            _ => $"{_system?.DeviceName ?? "Звук с компьютера"} + микрофон"
        };
        Format = _mode switch
        {
            RecordingMode.Microphone => _microphone?.Format ?? "16 kHz mono",
            RecordingMode.Computer => _system?.Format ?? "16 kHz mono",
            _ => $"микрофон: {_microphone?.Format}; компьютер: {_system?.Format}"
        };
    }

    private void OnLevel(double level)
    {
        LevelChanged?.Invoke(level);
    }

    public void Pause()
    {
        _microphone?.Pause();
        _system?.Pause();
    }

    public void Resume()
    {
        _microphone?.Resume();
        _system?.Resume();
    }

    public string? Stop()
    {
        if (_stopped) return _finalPath;
        if (!_started) return null;
        _started = false;
        _stopped = true;

        string? micPath = null;
        string? systemPath = null;

        if (_microphone != null)
        {
            _microphone.LevelChanged -= OnLevel;
            try { micPath = _microphone.Stop(); }
            catch (Exception ex) { DesktopLog.Write("Microphone stop failed: " + ex.Message); }
        }

        if (_system != null)
        {
            _system.LevelChanged -= OnLevel;
            try { systemPath = _system.Stop(); }
            catch (Exception ex) { DesktopLog.Write("System audio stop failed: " + ex.Message); }
        }

        if (_mode == RecordingMode.Microphone)
        {
            _finalPath = micPath;
        }
        else if (_mode == RecordingMode.Computer)
        {
            _finalPath = systemPath;
        }
        else if (!string.IsNullOrWhiteSpace(micPath) && !string.IsNullOrWhiteSpace(systemPath))
        {
            var target = Path.Combine(
                Path.GetDirectoryName(systemPath) ?? Path.GetTempPath(),
                $"dialogue-{DateTime.Now:yyyyMMdd-HHmmss}-{Guid.NewGuid():N}.wav");
            var mixed = AudioFiles.Mix16kMono(micPath, systemPath, target);
            if (!string.IsNullOrWhiteSpace(mixed))
            {
                _finalPath = mixed;
                AudioFiles.TryDelete(micPath);
                AudioFiles.TryDelete(systemPath);
            }
            else
            {
                _finalPath = systemPath;
                AudioFiles.TryDelete(micPath);
            }
        }
        else
        {
            _finalPath = systemPath ?? micPath;
        }

        return _finalPath;
    }

    public void Dispose()
    {
        if (!_stopped)
        {
            if (_started) Stop();
            AudioFiles.TryDelete(_finalPath);
            _finalPath = null;
        }

        _microphone?.Dispose();
        _microphone = null;
        _system?.Dispose();
        _system = null;
    }
}
