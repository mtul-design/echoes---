using System.IO;
using System.Net.Http;
using NAudio.Wave;
using SherpaOnnx;

namespace Echoes.Desktop.Dictation;

/// <summary>Offline GigaAM-v3 transcription through the same sherpa-onnx runtime as the Android app.</summary>
internal sealed class LocalStt : IDisposable
{
    private const int SampleRate = 16000;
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

    public bool IsModelReady =>
        Files.All(file => new FileInfo(Path.Combine(_directory, file.Name)).Length == file.Bytes);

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

            status("Распознаём…", "GigaAM-v3 · локально");
            var samples = ReadSamples(wavPath);
            var recognizer = _recognizer;
            return await Task.Run(() => Decode(recognizer, samples), cancellationToken);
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
