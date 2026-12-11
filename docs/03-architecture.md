# ECHOES — архитектура Android

## 1. Платформа и стек

- `minSdk 31` (Android 12, Realme 7 Pro), `targetSdk 36`, `compileSdk 36`.
- JDK 17, Gradle 8.13, AGP 8.13.2.
- Kotlin 2.2.21, KSP 2.2.21-2.0.5.
- Jetpack Compose (BOM 2025.11.01), Material 3, Navigation Compose 2.9.8.
- Room 2.8.2, DataStore 1.1.7, WorkManager 2.10.5, Media3 1.8.0.
- Haze 1.6.10 для стеклянных поверхностей; при проблемах с производительностью —
  полупрозрачный fallback без blur.
- Ручной DI (`AppContainer`), без Hilt: компонентов немного, тестируемость сохраняется.
- Один модуль `:app` с пакетами по ответственности; выделение Gradle-модулей — только
  если появятся реальные границы сборки.

Версии фиксируются в `gradle/libs.versions.toml` и проверяются первым сборочным
spike-ом. Если пара Kotlin/KSP/Compose не сходится, патч-версии меняются в рамках
этого же stack-а, без смены архитектуры.

## 2. Слои

```
app/
  EchoesApplication.kt        AppContainer, миграции, каналы
  MainActivity.kt             edge-to-edge, тема, NavHost
  di/AppContainer.kt          репозитории, движки, воркеры

core/model/                   доменные модели, enum-ы, ошибки
core/data/                    Room, DAO, репозитории, DataStore
core/audio/                   AudioRecord, AAC-энкодер, VAD, файлы
core/transcription/           интерфейсы и реализации ASR
core/ai/                      саммари, главное
core/export/                  TXT/MD/DOCX, SAF, FileProvider
core/ui/                      тема, компоненты, форматтеры

feature/home/                 главный экран и запись
feature/history/              список и поиск
feature/detail/               запись, плеер, ИИ, экспорт
feature/settings/             настройки

service/RecordingService.kt   foreground service
worker/RefineSessionWorker.kt финальный проход
```

Правило зависимостей: `feature → core`, `core → core/model`; `core/model` не знает
ни о Room, ни о Compose. `service`/`worker` зависят от `core`, не от `feature`.

## 3. Модель данных

### Room

`recording_sessions`

| Поле | Тип | Примечание |
|---|---|---|
| id | String PK | UUID |
| title | String | автоназвание или ручное |
| createdAt | Long | epoch ms |
| durationMs | Long | |
| audioPath | String? | приватный файл `.wav` |
| status | String | DRAFT, REFINING, FINAL, DRAFT_ONLY |
| language | String | auto/ru/en |
| engine | String | «Черновик · локально», «GigaAM · локально», «Облако · …» |
| revision | Int | растёт при финале |
| deletedAt | Long? | корзина, TTL 14 дней |
| aiHash | String? | хэш текста для staleness |

`transcripts`

| Поле | Тип |
|---|---|
| id | String PK |
| sessionId | String FK → sessions |
| revision | Int |
| engineId | String |
| modelId | String |
| language | String |
| createdAt | Long |
| status | String |

`segments`

| Поле | Тип |
|---|---|
| id | String PK |
| transcriptId | String FK → transcripts |
| startMs / endMs | Long |
| text | String |
| confidence | Float? |

`ai_insights`

| Поле | Тип |
|---|---|
| id | String PK |
| sessionId | String FK |
| kind | String (SUMMARY / HIGHLIGHTS) |
| contentJson | String |
| sourceHash | String |
| createdAt | Long |

`session_takes` (v2) — части одной записи («Продолжить»), у каждой свой WAV и текст.

| Поле | Тип |
|---|---|
| id | String PK |
| sessionId | String FK → sessions, CASCADE |
| takeIndex | Int |
| audioPath | String? |
| durationMs | Long |
| text | String |
| createdAt | Long |

Индексы: `sessionId`, `deletedAt`, `createdAt`, `transcriptId`. Удаление сессии — soft
delete; purge после 14 дней, аудио удаляется вместе с записью. Схема — версия 2 с
`AutoMigration(1, 2)`; схемы лежат в `app/schemas/...`.

Текст сессии = склейка текстов её частей; `audioPath` сессии — аудио первой части с файлом.
Финальный текст «Продолжить» расшифровывается только для новой части, старые не трогаются.

Правки пользователя и ИИ не меняют FINAL-ревизию: они живут в отдельных таблицах/полях.

### DataStore

`echoes_settings`: theme, palette, language, liveText, saveAudio, autoTitle, viz,
audioAsked, transcriptionMode, sttModelId, summaryPrompt, highlightsPrompt,
normalizePrompt. Все чтения — Flow, запись — suspend.

## 4. Интерфейсы

```kotlin
interface StreamingTranscriber {
    val events: Flow<TranscriptionEvent>
    suspend fun start(language: String)
    fun accept(samples: ShortArray)
    suspend fun finish()
}

sealed interface TranscriptionEvent {
    data class Partial(val text: String) : TranscriptionEvent
    data class Final(val startMs: Long, val endMs: Long, val text: String) : TranscriptionEvent
}

interface FinalTranscriber {
    suspend fun transcribe(audio: File, language: String): FinalTranscript
}

interface InsightGenerator {
    suspend fun summary(text: String): String
    suspend fun highlights(text: String): Highlights
}

interface SessionRepository { /* Flow<List<Session>>, get, save, rename, trash, restore */ }
interface SettingsRepository { /* Flow<Settings>, update */ }
interface TranscriptExporter { fun export(session: Session, format: Format): ExportedFile }
```

Фабрики движков возвращают реальный движок, если модель скачана, иначе
`NoopStreamingTranscriber` + статус «текст после остановки». Замена движка — только
через DI, UI не знает о sherpa/локальных моделях или облачном Whisper.

## 5. Запись

- `RecordingEngine` — app-scoped состояние: `Idle`, `Recording`, `Paused`, `Stopping`,
  `Finished`, `Error`. Единый источник истины для UI и сервиса.
- `RecordingService` — foreground service с `foregroundServiceType="microphone"`,
  постоянное уведомление с паузой/стопом, `START_NOT_STICKY`.
- `AudioRecord` 48 кГц, mono, PCM16; WAV пишется в 48 кГц, для GigaAM поток
  усредняется до 16 кГц; один поток раздаёт данные:
  1) WAV-синку (`WavPcmSink`) в `.wav`;
  2) потоковому ASR, если модель доступна.
- Аудиофайл части — `filesDir/recordings/<takeId>.wav`; черновик текста — в Room/сессии
  каждые 2.5 с и при каждом Final-сегменте.
- Переключатель «Сохранять аудио» на экране записи (и в настройках): при выключении
  запись всё равно пишется для расшифровки, но файл удаляется при сохранении.
- «Продолжить» из карточки открывает запись с `appendTo = sessionId`: создаётся новая
  часть (`session_takes`), уже сохранённые части не перерасшифровываются.
- Пауза останавливает чтение микрофона, таймер замораживается; продолжение —
  новый отрезок, таймкоды сквозные.
- Закрытие приложения/процесса: сервис сохраняет уже полученный текст и черновик;
  при следующем запуске — баннер «Незавершённая запись» с восстановлением.
- Проверка свободного места (`StatFs`) и предупреждение до старта.
- Аудиофокус: при звонке — пауза и уведомление.

## 6. Финальный проход

- «Завершить» на экране записи ставит движок на паузу и показывает шторку;
  свайп шторки возвращает к записи. Окончательная остановка — Save/Discard/уведомление.
- `RecordingController.saveFinished()` финализирует WAV и сессию, затем сохраняет.
- Локальные модели — реестр `LocalModels` (GigaAM-v3 NEMO_CTC 64 mel, Whisper tiny/base
  int8 80 mel): скачивание с прогрессом, проверка размера файлов, удаление, выбор в
  настройках (`sttModelId`). GigaAM даёт живой текст; Whisper — только финальный
  (`livePreview = false`), без стриминга.
- GigaAM-модель (или Whisper) скачивается по кнопке в настройках; на старте приложения
  не грузится. Если начать запись без модели, скачивание запускается с прогрессом на
  экране записи.
- Локальный финал: `LocalFileTranscriber` перерасшифровывает весь 16 кГц WAV кусками
  до 30 с (подбирая паузу), прогресс — в шторке сохранения; текст чанков склеивается.
- Облачный финал: `WavChunker` режет 16 кГц WAV по тишине на куски до 6 мин/11.5 МБ;
  повтор чанка при сетевой ошибке; при окончательной ошибке сохраняется локальный текст.
- Ошибка: сохраняется локальный текст, статус `DRAFT_ONLY` с «Уточнить текст».
- Успех: транзакция — новый transcript `FINAL`, старый остаётся ревизией.
- Замена в UI: по сегментам, без прыжка; если пользователь скроллит/выделяет —
  отложить на 2–3 с.

## 7. ИИ

- `AiClient`: OpenAI-compatible `/chat/completions` и Anthropic `/messages`;
- `SttClient`: `/audio/transcriptions` (multipart WAV); при «авто» — `language=ru` + русский prompt.
- `Wav16kExporter`: временная 16 кГц копия для STT; `WavChunker` режет её на части
  до 6 мин / 11.5 МБ по самой тихой 300-мс паузе после 5 мин. Части уходят
  последовательно в `/audio/transcriptions`, результаты склеиваются по порядку.
- `AiSettingsStore`: список `AiConnection(id, name, baseUrl, apiKey, model)` в одном
  JSON, зашифрованном AES-GCM через Android Keystore; в DataStore/Room/логах ключа нет.
  Отдельный store для текстовых и STT-подключений.
- UI: компактный список подключений, «Добавить API текстовой модели» и «Добавить API
  модели транскрибации», раскрытие/сворачивание, выбор активного, редактирование, удаление;
  кнопка «Загрузить модели» внутри окна настройки, поиск и выбор одной модели.
- Пресеты провайдеров: текст — Polza AI, OpenAI, Anthropic; STT — Polza AI, OpenAI, Groq.
- С подключением «Саммари»/«Главное»/«Нормализовать» выполняются в приложении;
  без подключения — handoff в установленное AI-приложение или системный chooser.
- Промпты редактируются в настройках (`summaryPrompt`, `highlightsPrompt`,
  `normalizePrompt`, `{transcript}` — подстановка текста); пустое значение — дефолт.
- «Саммари» и «Главное» сохраняются в `ai_insights` и показываются в карточке;
  повторный запрос перезаписывает запись с тем же id (`<sessionId>-summary|highlights`).
- «Нормализовать» не сохраняется как insight: результат либо копируется, либо
  применяется к тексту записи («Применить»).
- Обновления: `UpdateChecker` тихо читает `releases/latest` GitHub (60 запросов/час без
  токена), сравнивает версии, баннер на главной и строка в настройках; APK открывается
  в браузере, без новых разрешений.
- Ошибки: 401/403 — ключ, 402 — баланс, 429 — лимит, 5xx — сервис; без технических
  кодов на экране. При ошибке доступен повтор и handoff.
- Ключи не логировать; удаление подключения удаляет его ключ.

## 8. Экспорт

- `SessionExporter` создаёт файл в `cacheDir/exports`.
- TXT — UTF-8 текст.
- MD — заголовок, дата, длительность, текст.
- DOCX — минимальный OOXML zip: `[Content_Types].xml`, `_rels/.rels`,
  `word/document.xml`; заголовок, дата, абзацы. Без Apache POI.
- Шаринг: FileProvider + `ACTION_SEND`; системный chooser открывается сразу после экспорта.
- Саммари/главное — отдельный MD из карточки (следующий этап).

## 9. Разрешения и фон

Manifest:

- `RECORD_AUDIO` (runtime).
- `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MICROPHONE` (34+), `POST_NOTIFICATIONS` (33+).
- `WAKE_LOCK` — только если нужно удержание CPU при записи.
- `service android:foregroundServiceType="microphone"`, `exported=false`.
- FileProvider `exported=false`, `grantUriPermissions=true`.

Поведение:

- Старт записи — только из foreground-активити.
- Нет разрешения — шит с объяснением и переходом в настройки.
- Уведомления запрещены (33+) — запись всё равно работает, но показываем подсказку.
- Realme UI: экран «Разрешить работу в фоне» (battery optimization) + постоянное
  уведомление. Не блокировать запись, но объяснить.
- Android 12+: microphone indicator; не пытаться обойти.
- Android 14+: `FOREGROUND_SERVICE_MICROPHONE` в manifest; проверка версии.

## 10. Ошибки и восстановление

- Доменные ошибки: `NoPermission`, `NoSpace`, `NoNetwork`, `ModelMissing`,
  `AsrFailed`, `AiFailed`, `ExportFailed`; UI переводит в человеческий текст.
- Никаких `Exception 403` на экране.
- Запись и уже распознанный текст сохраняются при любой ошибке.
- ASR-ошибка не останавливает запись; кнопка «Повторить» перезапускает движок.
- Работа в фоне: сервис + WorkManager; процесс death не теряет черновик.
- Логи — только debug; в release без PII/текста записей.

## 11. Тестирование

- JVM unit: state machine записи, репозитории с fake DAO, auto-title, text hash,
  VAD chunker, extractive summary/highlights, TXT/MD/DOCX (ZipInputStream + XML).
- Room instrumented: DAO, миграции, soft delete/purge.
- Compose UI tests: главный, запись, завершение, история, деталь, настройки
  (по возможности; нужен эмулятор/устройство).
- Скриншот-тесты — после стабилизации; не блокируют MVP.
- CI: `./gradlew testDebugUnitTest lintDebug assembleDebug` на JDK 17 + Android SDK 36.
- Ручная проверка на Realme 7 Pro (Android 12) перед релизом.

## 12. Риски

| Риск | План |
|---|---|
| sherpa-onnx AAR не грузит `.so` | использовать static-link AAR 2.0.3 (onnxruntime и C++ вшиты); обычный AAR падает на `libc++_shared.so` |
| GigaAM медленный на слабом телефоне | INT8, 4 потока, куски 4–6 с для live и 30 с для финала; финальный проход можно вынести в WorkManager |
| Haze blur просаживает fps | профилировать; fallback на полупрозрачные слои |
| Realme UI убивает сервис | battery optimization prompt + постоянное уведомление + сохранение каждые 2.5 с |
| Долгая запись и память | WAV, проверка StatFs, предупреждение, удаление аудио по настройке |
| Модель 215 МБ | скачивание с прогрессом, проверка размера `tokens.txt`, возможность отменить |
