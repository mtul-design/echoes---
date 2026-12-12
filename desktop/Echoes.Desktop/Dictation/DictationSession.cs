using System.IO;
using NAudio.Wave;

namespace Echoes.Desktop.Dictation;

internal sealed class DictationSession : IDisposable
{
    private readonly object _gate = new();
    private WaveIn? _waveIn;
    private WaveFileWriter? _writer;
    private string? _filePath;
    private bool _started;

    public event Action<double>? LevelChanged;

    public void Start()
    {
        var directory = Path.Combine(Path.GetTempPath(), "ECHOES");
        Directory.CreateDirectory(directory);
        _filePath = Path.Combine(directory, $"dictation-{DateTime.Now:yyyyMMdd-HHmmss}-{Guid.NewGuid():N}.wav");

        Exception? lastError = null;
        foreach (var sampleRate in new[] { 16000, 44100 })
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

        DeleteFile();
        throw new InvalidOperationException("Не удалось открыть микрофон.", lastError);
    }

    private void StartWith(int sampleRate)
    {
        if (WaveIn.DeviceCount <= 0)
        {
            throw new InvalidOperationException("Микрофон не найден.");
        }

        var format = new WaveFormat(sampleRate, 16, 1);
        _writer = new WaveFileWriter(_filePath!, format);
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
        lock (_gate)
        {
            _writer?.Write(e.Buffer, 0, e.BytesRecorded);
        }

        double sum = 0;
        var samples = e.BytesRecorded / 2;
        if (samples > 0)
        {
            for (var i = 0; i < e.BytesRecorded - 1; i += 2)
            {
                var sample = BitConverter.ToInt16(e.Buffer, i);
                sum += sample * (double)sample;
            }

            var rms = Math.Sqrt(sum / samples) / 32768.0;
            LevelChanged?.Invoke(Math.Clamp(rms * 5.5, 0, 1));
        }
    }

    public string? Stop()
    {
        if (!_started) return null;
        _started = false;

        var device = _waveIn;
        _waveIn = null;
        if (device != null)
        {
            try { device.StopRecording(); } catch { }
            try { device.Dispose(); } catch { }
        }

        lock (_gate)
        {
            try { _writer?.Flush(); } catch { }
            try { _writer?.Dispose(); } catch { }
            _writer = null;
        }

        return _filePath;
    }

    public void DeleteFile()
    {
        var path = _filePath;
        _filePath = null;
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
        if (_started) Stop();
        CleanupDevice();
        DeleteFile();
    }
}
