using NAudio.Wave;

namespace Echoes.Desktop.Audio;

internal static class AudioFiles
{
    public const int TargetSampleRate = 16000;

    public static WaveFormat TargetFormat => new(TargetSampleRate, 16, 1);

    public static bool Is16kMonoPcm(WaveFormat? format) =>
        format is { SampleRate: TargetSampleRate, Channels: 1, BitsPerSample: 16, Encoding: WaveFormatEncoding.Pcm };

    public static string? ConvertTo16kMono(string? source)
    {
        if (string.IsNullOrWhiteSpace(source) || !File.Exists(source)) return null;

        try
        {
            using (var probe = new WaveFileReader(source))
            {
                if (Is16kMonoPcm(probe.WaveFormat)) return source;
            }

            var target = Path.Combine(
                Path.GetDirectoryName(source) ?? "",
                Path.GetFileNameWithoutExtension(source) + "-16k.wav");

            using var reader = new WaveFileReader(source);
            var sourceFormat = reader.WaveFormat;
            var floatFormat = sourceFormat.Encoding == WaveFormatEncoding.Extensible && sourceFormat.BitsPerSample == 32
                ? WaveFormat.CreateIeeeFloatWaveFormat(sourceFormat.SampleRate, sourceFormat.Channels)
                : sourceFormat;

            var provider = new FormatOverrideProvider(reader, floatFormat);
            using var resampler = new MediaFoundationResampler(provider, TargetFormat);
            WaveFileWriter.CreateWaveFile(target, resampler);
            return File.Exists(target) ? target : null;
        }
        catch
        {
            return null;
        }
    }

    public static string? Mix16kMono(string? firstPath, string? secondPath, string targetPath)
    {
        var firstOk = !string.IsNullOrWhiteSpace(firstPath) && File.Exists(firstPath);
        var secondOk = !string.IsNullOrWhiteSpace(secondPath) && File.Exists(secondPath);
        if (!firstOk) return secondOk ? secondPath : null;
        if (!secondOk) return firstPath;

        try
        {
            using var first = new WaveFileReader(firstPath!);
            using var second = new WaveFileReader(secondPath!);
            if (!Is16kMonoPcm(first.WaveFormat) || !Is16kMonoPcm(second.WaveFormat))
            {
                return secondPath;
            }

            using var writer = new WaveFileWriter(targetPath, TargetFormat);
            var firstBuffer = new byte[8192];
            var secondBuffer = new byte[8192];
            var mixed = new byte[8192];

            while (true)
            {
                var firstRead = ReadUpTo(first, firstBuffer);
                var secondRead = ReadUpTo(second, secondBuffer);
                if (firstRead == 0 && secondRead == 0) break;

                var samples = Math.Max(firstRead, secondRead) / 2;
                for (var i = 0; i < samples; i++)
                {
                    var offset = i * 2;
                    var a = offset + 1 < firstRead ? BitConverter.ToInt16(firstBuffer, offset) : 0;
                    var b = offset + 1 < secondRead ? BitConverter.ToInt16(secondBuffer, offset) : 0;
                    var value = (int)Math.Round((a + b) * 0.9);
                    if (value > short.MaxValue) value = short.MaxValue;
                    else if (value < short.MinValue) value = short.MinValue;
                    mixed[offset] = (byte)(value & 0xFF);
                    mixed[offset + 1] = (byte)((value >> 8) & 0xFF);
                }

                writer.Write(mixed, 0, samples * 2);
            }

            return File.Exists(targetPath) ? targetPath : null;
        }
        catch
        {
            TryDelete(targetPath);
            return null;
        }
    }

    private static int ReadUpTo(WaveFileReader reader, byte[] buffer)
    {
        var offset = 0;
        while (offset < buffer.Length)
        {
            var read = reader.Read(buffer, offset, buffer.Length - offset);
            if (read <= 0) break;
            offset += read;
        }
        return offset;
    }

    public static void TryDelete(string? path)
    {
        if (string.IsNullOrWhiteSpace(path)) return;
        try { File.Delete(path); } catch { }
    }

    private sealed class FormatOverrideProvider(IWaveProvider inner, WaveFormat format) : IWaveProvider
    {
        public WaveFormat WaveFormat => format;
        public int Read(Span<byte> buffer) => inner.Read(buffer);
    }
}
