using System.IO;
using NAudio.Wave;

namespace Echoes.Desktop.Dictation;

internal sealed class DictationSession : IDisposable
{
    private readonly object _gate = new();
    private WaveIn? _waveIn;
    private WaveFileWriter? _writer;
    private string? _path;
    private bool _started;

    public event Action<double>? LevelChanged;

    public void Start()
    {
        if (WaveIn.DeviceCount <= 0)
        {
            throw new InvalidOperationException("Микрофон не найден.");
        }

        var directory = Path.Combine(Path.GetTempPath(), "ECHOES");
        Directory.CreateDirectory(directory);
        _path = Path.Combine(directory, $"dictation-{DateTime.Now:yyyyMMdd-HHmmss}-{Guid.NewGuid():N}.wav");

        var format = new WaveFormat(16000, 16, 1);
        _writer = new WaveFileWriter(_path, format);
        _waveIn = new WaveIn
        {
            DeviceNumber = 0,
            WaveFormat = format,
            BufferMilliseconds = 50,
            NumberOfBuffers = 3
        };
        _waveIn.DataAvailable += OnDataAvailable;
        _waveIn.StartRecording();
        _started = true;
    }

    private void OnDataAvailable(object? sender, WaveInEventArgs e)
    {
        lock (_gate)
        {
            _writer?.Write(e.Buffer, 0, e.BytesRecorded);
        }

        var samples = e.BytesRecorded / 2;
        if (samples <= 0) return;

        double sum = 0;
        for (var i = 0; i < e.BytesRecorded - 1; i += 2)
        {
            var sample = BitConverter.ToInt16(e.Buffer, i);
            sum += sample * (double)sample;
        }

        var rms = Math.Sqrt(sum / samples) / 32768.0;
        LevelChanged?.Invoke(Math.Clamp(rms * 5.5, 0, 1));
    }

    public string? Stop()
    {
        if (!_started) return _path;
        _started = false;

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

        return _path;
    }

    public void DeleteFile()
    {
        var path = _path;
        _path = null;
        if (string.IsNullOrWhiteSpace(path)) return;

        try
        {
            if (File.Exists(path)) File.Delete(path);
        }
        catch
        {
            // A leftover temp file is harmless.
        }
    }

    public void Dispose()
    {
        if (_started) Stop();
        DeleteFile();
    }
}
