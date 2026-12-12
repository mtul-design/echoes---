using System.IO;
using System.Net.Http;
using System.Net.Http.Headers;
using System.Text.Json;

namespace Echoes.Desktop.Dictation;

internal static class SttClient
{
    private static readonly HttpClient Http = new()
    {
        Timeout = TimeSpan.FromSeconds(120)
    };

    public static async Task<string> TranscribeAsync(string wavPath, SttConfig config, CancellationToken cancellationToken)
    {
        var baseUrl = config.BaseUrl.TrimEnd('/');
        var endpoint = baseUrl.EndsWith("/audio/transcriptions", StringComparison.OrdinalIgnoreCase)
            ? baseUrl
            : baseUrl + "/audio/transcriptions";

        await using var stream = File.OpenRead(wavPath);
        using var form = new MultipartFormDataContent();
        var file = new StreamContent(stream);
        file.Headers.ContentType = new MediaTypeHeaderValue("audio/wav");
        form.Add(file, "file", "dictation.wav");
        form.Add(new StringContent(config.Model), "model");
        if (!string.IsNullOrWhiteSpace(config.Language))
        {
            form.Add(new StringContent(config.Language!), "language");
        }

        using var request = new HttpRequestMessage(HttpMethod.Post, endpoint) { Content = form };
        request.Headers.Authorization = new AuthenticationHeaderValue("Bearer", config.Key);

        using var response = await Http.SendAsync(request, cancellationToken);
        var body = await response.Content.ReadAsStringAsync(cancellationToken);
        if (!response.IsSuccessStatusCode)
        {
            throw new SttException(ParseError(body) ?? $"API вернул HTTP {(int)response.StatusCode}.");
        }

        if (string.IsNullOrWhiteSpace(body))
        {
            throw new SttException("API вернул пустой ответ.");
        }

        try
        {
            using var document = JsonDocument.Parse(body);
            if (document.RootElement.TryGetProperty("text", out var textElement))
            {
                var text = textElement.GetString()?.Trim();
                if (!string.IsNullOrWhiteSpace(text)) return text;
                throw new SttException("Речь не распознана.");
            }

            if (document.RootElement.TryGetProperty("error", out var errorElement))
            {
                throw new SttException(ParseError(body) ?? "Ошибка распознавания.");
            }
        }
        catch (JsonException)
        {
            var plain = body.Trim();
            if (plain.Length > 0) return plain;
        }

        throw new SttException("API вернул неожиданный ответ.");
    }

    private static string? ParseError(string body)
    {
        try
        {
            using var document = JsonDocument.Parse(body);
            if (!document.RootElement.TryGetProperty("error", out var error)) return null;
            if (error.ValueKind == JsonValueKind.String) return error.GetString();
            if (error.ValueKind == JsonValueKind.Object &&
                error.TryGetProperty("message", out var message))
            {
                return message.GetString();
            }
        }
        catch
        {
            // Ignore malformed error bodies.
        }

        return null;
    }
}
