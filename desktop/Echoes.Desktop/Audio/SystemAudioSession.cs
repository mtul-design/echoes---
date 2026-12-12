using NAudio.CoreAudioApi;
using NAudio.Wave;

namespace Echoes.Desktop.Audio;

internal sealed class SystemAudioSession : IDisposable
{
    private readonly object _gate = new();
    private WasapiRecorder? _capture;
    private WaveFileWriter? _writer;
    private WaveFormat? _format;
    private string? _path;
    private bool _started;
    private bool _stopped;

    public event Action<double>? LevelChanged;

    public string Format => _format == null ? "unknown" : $"{_format.SampleRate} Hz, {_format.Channels} ch, {_format.BitsPerSample} bit";

    public void Start()
    {
        if (_capture != null) return;

        var directory = Path.Combine(Path.GetTempPath(), "ECHOES");
        Directory.CreateDirectory(directory);
        _path = Path.Combine(directory, $"system-{DateTime.Now:yyyyMMdd-HHmmss}-{Guid.NewGuid():N}.wav");

        var capture = new WasapiRecorderBuilder()
            .WithLoopbackCapture()
            .WithBufferLength(50)
            .Build();

        _capture = capture;
        _format = capture.WaveFormat;
        _writer = new WaveFileWriter(_path, capture.WaveFormat);
        capture.DataAvailable += OnDataAvailable;
        capture.StartRecording();
        _started = true;
    }

    private void OnDataAvailable(
        ReadOnlySpan<byte> buffer,
        AudioClientBufferFlags flags,
        long devicePosition,
        long qpcPosition)
    {
        lock (_gate)
        {
            _writer?.Write(buffer);
        }

        if (!_started) return;
        var level = CalculateRms(buffer, _format);
        if (level >= 0)
        {
            LevelChanged?.Invoke(Math.Clamp(level * 4.0, 0, 1));
        }
    }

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
            try { capture.StopRecording(); } catch { }
            try { capture.Dispose(); } catch { }
        }

        lock (_gate)
        {
            try { _writer?.Flush(); } catch { }
            try { _writer?.Dispose(); } catch { }
            _writer = null;
        }

        var converted = ConvertTo16k(_path);
        if (!string.IsNullOrWhiteSpace(converted))
        {
            TryDelete(_path);
            _path = converted;
        }

        return _path;
    }

    private static string? ConvertTo16k(string? source)
    {
        if (string.IsNullOrWhiteSpace(source) || !File.Exists(source)) return null;

        var target = Path.Combine(
            Path.GetDirectoryName(source) ?? "",
            Path.GetFileNameWithoutExtension(source) + "-16k.wav");
        try
        {
            using var reader = new WaveFileReader(source);
            var sourceFormat = reader.WaveFormat;
            var floatFormat = sourceFormat.Encoding == WaveFormatEncoding.Extensible && sourceFormat.BitsPerSample == 32
                ? WaveFormat.CreateIeeeFloatWaveFormat(sourceFormat.SampleRate, sourceFormat.Channels)
                : sourceFormat;

            var provider = new FormatOverrideProvider(reader, floatFormat);
            using var resampler = new MediaFoundationResampler(provider, new WaveFormat(16000, 16, 1));
            WaveFileWriter.CreateWaveFile(target, resampler);
            return File.Exists(target) ? target : null;
        }
        catch
        {
            TryDelete(target);
            return null;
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

    private static void TryDelete(string? path)
    {
        if (string.IsNullOrWhiteSpace(path)) return;
        try { File.Delete(path); } catch { }
    }

    public void Dispose()
    {
        if (!_stopped)
        {
            if (_started) Stop();
            TryDelete(_path);
            _path = null;
        }

        _capture?.Dispose();
        _capture = null;
        lock (_gate)
        {
            _writer?.Dispose();
            _writer = null;
        }
    }

    private sealed class FormatOverrideProvider(IWaveProvider inner, WaveFormat format) : IWaveProvider
    {
        public WaveFormat WaveFormat => format;
        public int Read(Span<byte> buffer) => inner.Read(buffer);
    }
}
