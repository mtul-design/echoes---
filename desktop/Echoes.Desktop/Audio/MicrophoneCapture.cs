using NAudio.Wave;

namespace Echoes.Desktop.Audio;

internal sealed class MicrophoneCapture : IDisposable
{
    private readonly object _gate = new();
    private WaveIn? _waveIn;
    private WaveFileWriter? _writer;
    private WaveFormat? _format;
    private string? _path;
    private bool _started;
    private bool _stopped;
    private volatile bool _paused;

    public event Action<double>? LevelChanged;

    public string Format => _format == null ? "unknown" : $"{_format.SampleRate} Hz, {_format.Channels} ch, {_format.BitsPerSample} bit";

    public void Start()
    {
        if (_waveIn != null) return;
        if (WaveIn.DeviceCount <= 0)
        {
            throw new InvalidOperationException("Микрофон не найден.");
        }

        var directory = Path.Combine(Path.GetTempPath(), "ECHOES");
        Directory.CreateDirectory(directory);
        _path = Path.Combine(directory, $"mic-{DateTime.Now:yyyyMMdd-HHmmss}-{Guid.NewGuid():N}.wav");

        Exception? lastError = null;
        foreach (var sampleRate in new[] { 16000, 48000, 44100 })
        {
            try
            {
                StartWith(sampleRate);
                _started = true;
                return;
            }
            catch (Exception ex)
            {
                lastError = ex;
                CleanupDevice();
            }
        }

        AudioFiles.TryDelete(_path);
        _path = null;
        throw new InvalidOperationException("Не удалось открыть микрофон.", lastError);
    }

    private void StartWith(int sampleRate)
    {
        var format = new WaveFormat(sampleRate, 16, 1);
        _format = format;
        _writer = new WaveFileWriter(_path!, format);
        _waveIn = new WaveIn
        {
            DeviceNumber = 0,
            WaveFormat = format,
            BufferMilliseconds = 50,
            NumberOfBuffers = 3
        };
        _waveIn.DataAvailable += OnDataAvailable;
        _waveIn.StartRecording();
    }

    private void OnDataAvailable(object? sender, WaveInEventArgs e)
    {
        if (_paused) return;

        lock (_gate)
        {
            _writer?.Write(e.Buffer, 0, e.BytesRecorded);
        }

        var samples = e.BytesRecorded / 2;
        if (samples <= 254) return;

        double sum = 0;
        for (var i = 0; i + 1 < e.BytesRecorded; i += 2)
        {
            var sample = BitConverter.ToInt16(e.Buffer, i);
            sum += sample * (double)sample;
        }

        var rms = Math.Sqrt(sum / samples) / 32768.0;
        LevelChanged?.Invoke(Math.Clamp(rms * 5.5, 0, 1));
    }

    public void Pause() => _paused = true;

    public void Resume() => _paused = false;

    public string? Stop()
    {
        if (_stopped) return _path;
        if (!_started) return null;
        _started = false;
        _stopped = true;

        var device = _waveIn;
        _waveIn = null;
        if (device != null)
        {
            device.DataAvailable -= OnDataAvailable;
            try { device.StopRecording(); } catch { }
            try { device.Dispose(); } catch { }
        }

        lock (_gate)
        {
            try { _writer?.Flush(); } catch { }
            try { _writer?.Dispose(); } catch { }
            _writer = null;
        }

        if (_format != null && !AudioFiles.Is16kMonoPcm(_format))
        {
            var converted = AudioFiles.ConvertTo16kMono(_path);
            if (!string.IsNullOrWhiteSpace(converted))
            {
                if (!string.Equals(converted, _path, StringComparison.OrdinalIgnoreCase))
                {
                    AudioFiles.TryDelete(_path);
                }
                _path = converted;
            }
        }

        return _path;
    }

    public void DeleteFile()
    {
        var path = _path;
        _path = null;
        AudioFiles.TryDelete(path);
    }

    private void CleanupDevice()
    {
        if (_waveIn != null)
        {
            _waveIn.DataAvailable -= OnDataAvailable;
            try { _waveIn.Dispose(); } catch { }
            _waveIn = null;
        }

        lock (_gate)
        {
            try { _writer?.Dispose(); } catch { }
            _writer = null;
        }
    }

    public void Dispose()
    {
        if (!_stopped)
        {
            if (_started) Stop();
            AudioFiles.TryDelete(_path);
            _path = null;
        }

        CleanupDevice();
    }
}
