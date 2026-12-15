using System.IO;
using System.Net.Http;
using NAudio.Wave;
using SherpaOnnx;

namespace Echoes.Desktop.Dictation;

/// <summary>Offline GigaAM-v3 transcription through the same sherpa-onnx runtime as the Android app.</summary>
internal sealed class LocalStt : IDisposable
{
    private const int SampleRate = 16000;
    private const int MinSegmentSeconds = 20;
    private const int MaxSegmentSeconds = 30;
    private const int FrameSamples = 320;
    private const int SilenceWindowFrames = 15;
    private const string ModelUrl = "https://huggingface.co/nocmt/GigaAM-v3-E2E-CTC-int8-ONNX/resolve/main/";
    private static readonly ModelFile[] Files =
    {
        new("model.int8.onnx", ModelUrl + "model.int8.onnx", 224_893_668L),
        new("tokens.txt", ModelUrl + "tokens.txt", 2_007L)
    };

    private static readonly HttpClient Http = new() { Timeout = Timeout.InfiniteTimeSpan };

    private readonly SemaphoreSlim _gate = new(1, 1);
    private readonly string _directory;
    private OfflineRecognizer? _recognizer;

    public LocalStt()
    {
        _directory = Path.Combine(
            Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData),
            "ECHOES",
            "models",
            "gigaam-v3");
        Http.DefaultRequestHeaders.UserAgent.ParseAdd("ECHOES/1.4");
    }

    public bool IsModelReady => Files.All(file =>
    {
        var info = new FileInfo(Path.Combine(_directory, file.Name));
        return info.Exists && info.Length == file.Bytes;
    });

    public async Task<string> TranscribeAsync(
        string wavPath,
        Action<string, string> status,
        Action<double> downloadProgress,
        CancellationToken cancellationToken)
    {
        await _gate.WaitAsync(cancellationToken);
        try
        {
            if (!IsModelReady)
            {
                status("Скачиваем модель", "GigaAM-v3 · 215 МБ, один раз");
                await DownloadModelAsync(downloadProgress, cancellationToken);
            }

            if (_recognizer == null)
            {
                status("Загружаем модель", "GigaAM-v3 · локально");
                _recognizer = await Task.Run(CreateRecognizer, cancellationToken);
                DesktopLog.Write("GigaAM loaded");
            }

            var samples = ReadSamples(wavPath);
            var segments = SplitIntoSegments(samples);
            if (segments.Count == 0) return "";

            var parts = new List<string>(segments.Count);
            for (var i = 0; i < segments.Count; i++)
            {
                cancellationToken.ThrowIfCancellationRequested();
                status(
                    "Распознаём…",
                    segments.Count > 1 ? $"GigaAM-v3 · локально · {i + 1}/{segments.Count}" : "GigaAM-v3 · локально");

                var recognizer = _recognizer;
                var segment = segments[i];
                var text = await Task.Run(() => Decode(recognizer, segment), cancellationToken);
                if (!string.IsNullOrWhiteSpace(text))
                {
                    parts.Add(text.Trim());
                }
            }

            return string.Join(" ", parts);
        }
        finally
        {
            _gate.Release();
        }
    }

    private OfflineRecognizer CreateRecognizer()
    {
        var config = new OfflineRecognizerConfig();
        config.FeatConfig.SampleRate = SampleRate;
        config.FeatConfig.FeatureDim = 64;
        config.ModelConfig.ModelType = "nemo_ctc";
        config.ModelConfig.NeMoCtc.Model = Path.Combine(_directory, "model.int8.onnx");
        config.ModelConfig.Tokens = Path.Combine(_directory, "tokens.txt");
        config.ModelConfig.NumThreads = Math.Clamp(Environment.ProcessorCount - 1, 2, 8);
        config.ModelConfig.Provider = "cpu";
        return new OfflineRecognizer(config);
    }

    private static string Decode(OfflineRecognizer recognizer, float[] samples)
    {
        using var stream = recognizer.CreateStream();
        stream.AcceptWaveform(SampleRate, samples);
        recognizer.Decode(stream);
        return stream.Result.Text?.Trim() ?? "";
    }

    private static List<float[]> SplitIntoSegments(float[] samples)
    {
        var segments = new List<float[]>();
        if (samples.Length == 0) return segments;

        var maxSamples = MaxSegmentSeconds * SampleRate;
        var minSamples = MinSegmentSeconds * SampleRate;
        if (samples.Length <= maxSamples)
        {
            segments.Add(samples);
            return segments;
        }

        var start = 0;
        while (samples.Length - start > maxSamples)
        {
            var limit = start + maxSamples;
            var cut = FindQuietCut(samples, start + minSamples, limit);
            if (cut <= start) cut = limit;
            segments.Add(samples.AsSpan(start, cut - start).ToArray());
            start = cut;
        }

        if (start < samples.Length)
        {
            var tail = samples.Length - start;
            if (tail >= SampleRate / 5)
            {
                segments.Add(samples.AsSpan(start, tail).ToArray());
            }
            else if (segments.Count > 0)
            {
                var last = segments[^1];
                if (last.Length + tail <= maxSamples)
                {
                    var merged = new float[last.Length + tail];
                    Array.Copy(last, merged, last.Length);
                    Array.Copy(samples, start, merged, last.Length, tail);
                    segments[^1] = merged;
                }
            }
        }

        return segments;
    }

    private static int FindQuietCut(float[] samples, int minCut, int limit)
    {
        if (limit - minCut < FrameSamples * 2) return limit;

        var frames = new double[SilenceWindowFrames];
        var frameIndex = 0;
        var frameCount = 0;
        var frameSum = 0.0;
        var bestRms = double.MaxValue;
        var bestStart = -1;

        for (var pos = minCut; pos + FrameSamples <= limit; pos += FrameSamples)
        {
            double energy = 0;
            for (var i = 0; i < FrameSamples; i++)
            {
                var value = samples[pos + i];
                energy += value * value;
            }

            var rms = Math.Sqrt(energy / FrameSamples);
            if (frameCount < SilenceWindowFrames)
            {
                frames[frameCount++] = rms;
                frameSum += rms;
            }
            else
            {
                frameSum += rms - frames[frameIndex];
                frames[frameIndex] = rms;
                frameIndex = (frameIndex + 1) % SilenceWindowFrames;
            }

            if (frameCount == SilenceWindowFrames)
            {
                var average = frameSum / SilenceWindowFrames;
                if (average < bestRms)
                {
                    bestRms = average;
                    bestStart = pos - (SilenceWindowFrames - 1) * FrameSamples;
                }
            }
        }

        if (bestStart < 0) return limit;
        return Math.Clamp(bestStart + SilenceWindowFrames / 2 * FrameSamples, minCut, limit);
    }

    private static float[] ReadSamples(string wavPath)
    {
        using var reader = new WaveFileReader(wavPath);
        var format = reader.WaveFormat;
        if (format.SampleRate != SampleRate || format.Channels != 1 || format.BitsPerSample != 16)
        {
            throw new InvalidOperationException($"Неожиданный формат записи: {format}");
        }

        using var buffer = new MemoryStream();
        reader.CopyTo(buffer);
        var bytes = buffer.ToArray();
        var samples = new float[bytes.Length / 2];
        for (var i = 0; i < samples.Length; i++)
        {
            samples[i] = BitConverter.ToInt16(bytes, i * 2) / 32768f;
        }

        return samples;
    }

    private async Task DownloadModelAsync(Action<double> progress, CancellationToken cancellationToken)
    {
        Directory.CreateDirectory(_directory);
        var total = Files.Sum(file => file.Bytes);
        long completed = 0;

        foreach (var file in Files)
        {
            var target = Path.Combine(_directory, file.Name);
            if (new FileInfo(target).Exists && new FileInfo(target).Length == file.Bytes)
            {
                completed += file.Bytes;
                progress((double)completed / total);
                continue;
            }

            var part = target + ".part";
            TryDelete(part);
            DesktopLog.Write($"Downloading {file.Name}");

            using var response = await Http.GetAsync(file.Url, HttpCompletionOption.ResponseHeadersRead, cancellationToken);
            response.EnsureSuccessStatusCode();
            await using (var source = await response.Content.ReadAsStreamAsync(cancellationToken))
            await using (var destination = File.Create(part))
            {
                var buffer = new byte[81920];
                long received = 0;
                int read;
                while ((read = await source.ReadAsync(buffer, cancellationToken)) > 0)
                {
                    await destination.WriteAsync(buffer.AsMemory(0, read), cancellationToken);
                    received += read;
                    progress(Math.Min(1.0, (double)(completed + received) / total));
                }
            }

            if (new FileInfo(part).Length != file.Bytes)
            {
                TryDelete(part);
                throw new InvalidOperationException($"Файл модели повреждён: {file.Name}");
            }

            File.Move(part, target, overwrite: true);
            completed += file.Bytes;
            progress((double)completed / total);
        }
    }

    private static void TryDelete(string path)
    {
        try
        {
            if (File.Exists(path)) File.Delete(path);
        }
        catch
        {
            // A stale partial download is harmless.
        }
    }

    public void Dispose()
    {
        _recognizer?.Dispose();
        _recognizer = null;
        _gate.Dispose();
    }

    private sealed record ModelFile(string Name, string Url, long Bytes);
}
