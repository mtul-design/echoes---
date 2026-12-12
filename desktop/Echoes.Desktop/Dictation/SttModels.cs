using System.Text.Json;
using System.Text.Json.Serialization;

namespace Echoes.Desktop.Dictation;

internal sealed class ApiConnection
{
    public string? Name { get; set; }
    public string? Base { get; set; }
    public string? Key { get; set; }
    public string? Model { get; set; }
}

internal sealed class SttSettings
{
    public string? Mode { get; set; }
    public string? Lang { get; set; }
    public string? Model { get; set; }
    public List<ApiConnection>? Stt { get; set; }
    public List<ApiConnection>? Text { get; set; }
}

internal sealed class SttConfig
{
    public required string BaseUrl { get; init; }
    public required string Key { get; init; }
    public required string Model { get; init; }
    public string? Language { get; init; }
}

internal sealed class SttException : Exception
{
    public SttException(string message) : base(message) { }
}

internal static class SttConfigResolver
{
    private static readonly JsonSerializerOptions JsonOptions = new()
    {
        PropertyNameCaseInsensitive = true
    };

    public static SttSettings? Parse(JsonElement element)
    {
        try
        {
            return element.Deserialize<SttSettings>(JsonOptions);
        }
        catch
        {
            return null;
        }
    }

    public static SttConfig? Resolve(SttSettings? settings)
    {
        if (settings == null) return null;

        var stt = settings.Stt?.FirstOrDefault(HasKey);
        if (stt != null)
        {
            return CreateConfig(stt, settings.Lang);
        }

        var text = settings.Text?.FirstOrDefault(c => HasKey(c) && IsAudioCapable(c.Base));
        return text != null ? CreateConfig(text, settings.Lang) : null;
    }

    private static bool HasKey(ApiConnection connection) =>
        !string.IsNullOrWhiteSpace(connection.Key) && !string.IsNullOrWhiteSpace(connection.Base);

    private static SttConfig CreateConfig(ApiConnection connection, string? language)
    {
        var model = string.IsNullOrWhiteSpace(connection.Model) || !LooksLikeSttModel(connection.Model)
            ? DefaultModel(connection.Base)
            : connection.Model!;

        return new SttConfig
        {
            BaseUrl = connection.Base!.Trim(),
            Key = connection.Key!.Trim(),
            Model = model,
            Language = language is "ru" or "en" ? language : null
        };
    }

    private static bool LooksLikeSttModel(string model)
    {
        var m = model.ToLowerInvariant();
        return m.Contains("whisper") || m.Contains("gigaam") || m.Contains("parakeet") ||
               m.Contains("voxtral") || m.Contains("chirp") || m.Contains("transcribe");
    }

    private static bool IsAudioCapable(string? baseUrl)
    {
        var value = baseUrl?.ToLowerInvariant() ?? "";
        return value.Contains("openai.com") || value.Contains("polza.ai") || value.Contains("groq.com") ||
               value.Contains("127.0.0.1") || value.Contains("localhost");
    }

    private static string DefaultModel(string? baseUrl)
    {
        var value = baseUrl?.ToLowerInvariant() ?? "";
        if (value.Contains("groq.com")) return "whisper-large-v3-turbo";
        if (value.Contains("openai.com")) return "whisper-1";
        if (value.Contains("polza.ai")) return "ai-sage/gigaam-v3";
        return "whisper-1";
    }
}
