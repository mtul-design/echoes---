using NAudio.CoreAudioApi;
using NAudio.Wave;

namespace Echoes.Desktop.Audio;

internal sealed class SystemAudioSession : IDisposable
{
    private readonly object _gate = new();
    private WasapiRecorder? _capture;
    private MMDevice? _device;
    private WaveFileWriter? _writer;
    private WaveFormat? _format;
    private string? _path;
    private bool _started;
    private bool _stopped;
    private volatile bool _paused;

    public event Action<double>? LevelChanged;

    public string Format => _format == null ? "unknown" : $"{_format.SampleRate} Hz, {_format.Channels} ch, {_format.BitsPerSample} bit";
    public string DeviceName { get; private set; } = "Звук с компьютера";

    public void Start()
    {
        if (_capture != null) return;

        var directory = Path.Combine(Path.GetTempPath(), "ECHOES");
        Directory.CreateDirectory(directory);
        _path = Path.Combine(directory, $"system-{DateTime.Now:yyyyMMdd-HHmmss}-{Guid.NewGuid():N}.wav");

        try
        {
            var builder = new WasapiRecorderBuilder()
                .WithLoopbackCapture()
                .WithBufferLength(50);
            _device = RenderAudioDevicePicker.Pick();
            if (_device != null)
            {
                builder = builder.WithDevice(_device);
                DeviceName = _device.FriendlyName;
            }

            _capture = builder.Build();
            _format = _capture.WaveFormat;
            _writer = new WaveFileWriter(_path, _capture.WaveFormat);
            _capture.DataAvailable += OnDataAvailable;
            _capture.StartRecording();
            _started = true;
        }
        catch (Exception ex)
        {
            Cleanup();
            _device?.Dispose();
            _device = null;
            AudioFiles.TryDelete(_path);
            _path = null;
            throw new InvalidOperationException("Не удалось открыть звук с компьютера. Проверьте устройство воспроизведения.", ex);
        }
    }

    private void OnDataAvailable(
        ReadOnlySpan<byte> buffer,
        AudioClientBufferFlags flags,
        long devicePosition,
        long qpcPosition)
    {
        if (_paused) return;

        lock (_gate)
        {
            _writer?.Write(buffer);
        }

        var level = CalculateRms(buffer, _format);
        if (level >= 0)
        {
            LevelChanged?.Invoke(Math.Clamp(level * 4.0, 0, 1));
        }
    }

    public void Pause() => _paused = true;

    public void Resume() => _paused = false;

    public string? Stop()
    {
        if (_stopped) return _path;
        if (!_started) return null;
        _started = false;
        _stopped = true;

        var capture = _capture;
        _capture = null;
        if (capture != null)
        {
            capture.DataAvailable -= OnDataAvailable;
            try { capture.StopRecording(); } catch { }
            try { capture.Dispose(); } catch { }
        }

        lock (_gate)
        {
            try { _writer?.Flush(); } catch { }
            try { _writer?.Dispose(); } catch { }
            _writer = null;
        }

        var converted = AudioFiles.ConvertTo16kMono(_path);
        if (!string.IsNullOrWhiteSpace(converted))
        {
            if (!string.Equals(converted, _path, StringComparison.OrdinalIgnoreCase))
            {
                AudioFiles.TryDelete(_path);
            }
            _path = converted;
        }

        return _path;
    }

    private void Cleanup()
    {
        var capture = _capture;
        _capture = null;
        if (capture != null)
        {
            capture.DataAvailable -= OnDataAvailable;
            try { capture.Dispose(); } catch { }
        }

        lock (_gate)
        {
            try { _writer?.Dispose(); } catch { }
            _writer = null;
        }
    }

    private static double CalculateRms(ReadOnlySpan<byte> buffer, WaveFormat? format)
    {
        if (format == null || buffer.Length == 0) return -1;

        var bytesPerSample = format.BitsPerSample / 8;
        if (bytesPerSample <= 0) return -1;

        double sum = 0;
        var samples = 0;

        var isFloat = format.Encoding == WaveFormatEncoding.IeeeFloat ||
                      (format.Encoding == WaveFormatEncoding.Extensible && format.BitsPerSample == 32);
        if (isFloat && bytesPerSample == 4)
        {
            for (var i = 0; i + 3 < buffer.Length; i += 4)
            {
                var sample = BitConverter.ToSingle(buffer.Slice(i, 4));
                sum += sample * sample;
                samples++;
            }
        }
        else if (format.Encoding == WaveFormatEncoding.Pcm && bytesPerSample == 2)
        {
            for (var i = 0; i + 1 < buffer.Length; i += 2)
            {
                var sample = BitConverter.ToInt16(buffer.Slice(i, 2)) / 32768.0;
                sum += sample * sample;
                samples++;
            }
        }
        else
        {
            return -1;
        }

        return samples == 0 ? -1 : Math.Sqrt(sum / samples);
    }

    public void Dispose()
    {
        if (!_stopped)
        {
            if (_started) Stop();
            AudioFiles.TryDelete(_path);
            _path = null;
        }

        Cleanup();
        _device?.Dispose();
        _device = null;
    }
}

/// <summary>Picks the render endpoint that is actually playing; the default device wins when all are silent.</summary>
internal static class RenderAudioDevicePicker
{
    public static MMDevice? Pick()
    {
        try
        {
            using var enumerator = new MMDeviceEnumerator();
            var best = enumerator.GetDefaultAudioEndpoint(DataFlow.Render, Role.Multimedia);
            var bestPeak = Peak(best);

            foreach (var device in enumerator.EnumerateAudioEndPoints(DataFlow.Render, DeviceState.Active))
            {
                if (device.ID == best.ID)
                {
                    device.Dispose();
                    continue;
                }

                var peak = Peak(device);
                if (peak <= bestPeak + 0.0001f)
                {
                    device.Dispose();
                    continue;
                }

                best.Dispose();
                best = device;
                bestPeak = peak;
            }

            return best;
        }
        catch
        {
            return null;
        }
    }

    private static float Peak(MMDevice device)
    {
        try { return device.AudioMeterInformation.MasterPeakValue; }
        catch { return 0; }
    }
}
