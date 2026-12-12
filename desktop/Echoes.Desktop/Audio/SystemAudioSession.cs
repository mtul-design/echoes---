using NAudio.CoreAudioApi;
using NAudio.Wave;

namespace Echoes.Desktop.Audio;

internal sealed class SystemAudioSession : IDisposable
{
    private const int ChunkMinSeconds = 4;
    private const int ChunkMaxSeconds = 6;
    private const double SilenceThreshold = 0.006;

    private readonly object _gate = new();
    private WasapiRecorder? _capture;
    private MMDevice? _device;
    private WaveFileWriter? _writer;
    private MemoryStream? _chunk;
    private WaveFormat? _format;
    private string? _path;
    private long _chunkMinBytes;
    private long _chunkMaxBytes;
    private int _chunkIndex;
    private bool _started;
    private bool _stopped;

    public SystemAudioSession(bool chunked = false)
    {
        Chunked = chunked;
    }

    public event Action<double>? LevelChanged;
    public event Action<string>? ChunkReady;

    public bool Chunked { get; }
    public string Format => _format == null ? "unknown" : $"{_format.SampleRate} Hz, {_format.Channels} ch, {_format.BitsPerSample} bit";
    public string DeviceName { get; private set; } = "Системное устройство";

    public void Start()
    {
        if (_capture != null) return;

        var directory = Path.Combine(Path.GetTempPath(), "ECHOES");
        Directory.CreateDirectory(directory);
        _path = Path.Combine(directory, $"system-{DateTime.Now:yyyyMMdd-HHmmss}-{Guid.NewGuid():N}.wav");

        var builder = new WasapiRecorderBuilder()
            .WithLoopbackCapture()
            .WithBufferLength(50);
        _device = RenderAudioDevicePicker.Pick();
        if (_device != null)
        {
            builder = builder.WithDevice(_device);
            DeviceName = _device.FriendlyName;
        }

        var capture = builder.Build();

        _capture = capture;
        _format = capture.WaveFormat;
        if (Chunked)
        {
            _chunk = new MemoryStream();
            _chunkMinBytes = (long)_format.AverageBytesPerSecond * ChunkMinSeconds;
            _chunkMaxBytes = (long)_format.AverageBytesPerSecond * ChunkMaxSeconds;
        }
        else
        {
            _writer = new WaveFileWriter(_path, capture.WaveFormat);
        }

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
        string? chunkPath = null;
        lock (_gate)
        {
            if (_chunk != null)
            {
                _chunk.Write(buffer);
                if (_chunk.Length >= _chunkMinBytes)
                {
                    var silent = (flags & AudioClientBufferFlags.Silent) != 0;
                    var chunkLevel = CalculateRms(buffer, _format);
                    if (_chunk.Length >= _chunkMaxBytes ||
                        silent ||
                        (chunkLevel >= 0 && chunkLevel < SilenceThreshold))
                    {
                        chunkPath = EmitChunkLocked();
                    }
                }
            }
            else
            {
                _writer?.Write(buffer);
            }
        }

        if (chunkPath != null)
        {
            ChunkReady?.Invoke(chunkPath);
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
        if (_stopped) return Chunked ? null : _path;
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

        string? tailChunk = null;
        lock (_gate)
        {
            if (Chunked)
            {
                tailChunk = EmitChunkLocked();
            }
            else
            {
                try { _writer?.Flush(); } catch { }
                try { _writer?.Dispose(); } catch { }
                _writer = null;
            }
        }

        if (tailChunk != null)
        {
            ChunkReady?.Invoke(tailChunk);
        }

        if (Chunked)
        {
            TryDelete(_path);
            _path = null;
            return null;
        }

        var converted = ConvertTo16k(_path);
        if (!string.IsNullOrWhiteSpace(converted))
        {
            TryDelete(_path);
            _path = converted;
        }

        return _path;
    }

    private string? EmitChunkLocked()
    {
        if (_chunk == null || _format == null || _chunk.Length == 0) return null;

        var path = Path.Combine(
            Path.GetDirectoryName(_path) ?? "",
            Path.GetFileNameWithoutExtension(_path) + $"-part{_chunkIndex++}.wav");
        try
        {
            using (var writer = new WaveFileWriter(path, _format))
            {
                var data = _chunk.GetBuffer();
                writer.Write(data, 0, (int)_chunk.Length);
            }

            _chunk.SetLength(0);
            return path;
        }
        catch
        {
            _chunk.SetLength(0);
            TryDelete(path);
            return null;
        }
    }

    internal static string? ConvertTo16k(string? source)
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

    internal static void TryDelete(string? path)
    {
        if (string.IsNullOrWhiteSpace(path)) return;
        try { File.Delete(path); } catch { }
    }

    public void Dispose()
    {
        if (!_stopped)
        {
            TryDelete(_path);
            _path = null;
        }

        _capture?.Dispose();
        _capture = null;
        _device?.Dispose();
        _device = null;
        lock (_gate)
        {
            _writer?.Dispose();
            _writer = null;
            _chunk?.Dispose();
            _chunk = null;
        }
    }

    private sealed class FormatOverrideProvider(IWaveProvider inner, WaveFormat format) : IWaveProvider
    {
        public WaveFormat WaveFormat => format;
        public int Read(Span<byte> buffer) => inner.Read(buffer);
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
