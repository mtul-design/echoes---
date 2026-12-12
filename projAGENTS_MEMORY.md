# Project agent memory

## Project overview

- ECHOES — Android-диктофон с живой транскрибацией, историей, саммари и экспортом.
- HTML-прототип утверждён 08.12.2026; текущий этап — Android MVP.
- Репозиторий: https://github.com/mtul-design/echoes--- (переименован из `echoes`,
  старый URL редиректит). Сейчас публичный — если нужен приватный, вернуть в настройках GitHub.
- PR не открывать: только коммиты в ветки.
- Рабочая ветка: `feat/android-mvp`; `main` — база.

## Stack

- `minSdk 31`, `targetSdk/compileSdk 36`, JDK 17.
- Kotlin 2.2.21, AGP 8.13.2, Gradle 8.13, KSP 2.2.21-2.0.5.
- Compose BOM 2025.11.01, Material 3, Navigation 2.9.8.
- Room 2.8.2, DataStore 1.1.7, WorkManager 2.10.5, Media3 1.8.0, Haze 1.6.10.
- sherpa-onnx 2.0.3, `sherpa-onnx-static-link-onnxruntime-2.0.3.aar` в `app/libs`;
  локальные модели скачиваются в `filesDir/models/<id>`: GigaAM-v3 (~215 МБ),
  Whisper tiny int8 (~104 МБ), Whisper base int8 (~161 МБ). APK моделей не содержит.

## Commands

- Сборка: `.\gradlew.bat :app:assembleDebug`
- Тесты: `.\gradlew.bat :app:testDebugUnitTest`
- Lint: `.\gradlew.bat :app:lintDebug`
- JDK: `C:\Program Files\Eclipse Adoptium\jdk-17.0.16.8-hotspot`
- SDK: `%LOCALAPPDATA%\Android\Sdk`
- Устройство: adb over Wi-Fi; искать через `adb mdns services`, подключать `adb connect <ip>:<port>`.

## Architecture decisions

- Один модуль `:app`; пакеты `core/*`, `feature/*`, `service`, `worker`; ручной DI `AppContainer`.
- Room: `recording_sessions`, `transcripts`, `segments`, `ai_insights`, `session_takes`;
  версия 2, `AutoMigration(1, 2)`, схемы в `app/schemas/...`.
- `session_takes` — части записи («Продолжить»): свой WAV, длительность и текст; текст
  сессии = склейка частей, `audioPath` сессии = первая часть с файлом. Дозапись
  расшифровывает только новую часть; в детали части показываются отдельными блоками.
- `ai_insights` используется: саммари/«главное» сохраняются автоматически после
  первого расчёта (`<sessionId>-summary|highlights`); повторное нажатие кнопки
  открывает сохранённый ответ, «Переделать» перезаписывает его. Нормализация в
  insights не пишется, её можно применить к тексту.
- AI-клиент: `max_tokens = 8192`, `readTimeout = 120 s`; для Polza DeepSeek
  отправляется `reasoning_effort = none`, иначе reasoning съедает лимит и
  `content` приходит пустым. Ответ парсится и как строка, и как массив частей.
- Промпты саммари/главного/нормализации редактируются в DataStore
  (`summaryPrompt`, `highlightsPrompt`, `normalizePrompt`), `{transcript}` — подстановка.
- `saveAudio` выключается и на экране записи; аудио всё равно пишется для расшифровки
  и удаляется при сохранении (только аудио текущей части при дозаписи).
- Для родительских строк использовать `@Upsert`, не `@Insert(REPLACE)` — REPLACE каскадно удаляет детей.
- Движки за интерфейсами `StreamingTranscriber`, `FinalTranscriber`, `InsightGenerator`.
- Транскрибация: режим `BUILT_IN` (локально, офлайн) или `API` (Whisper-совместимый
  `/audio/transcriptions`). Локальные модели — реестр `LocalModels`:
  GigaAM-v3 (NEMO_CTC, `featureDim = 64`, живой текст), Whisper tiny/base int8
  (WHISPER, `featureDim = 80`, `language = ru`, только финальный текст). Выбор —
  `sttModelId` в настройках, скачивание/удаление с прогрессом в `SttModelManager`.
  Если модель не скачана, старт записи запускает скачивание (прогресс на экране записи).
- Live-превью: локальные модели не streaming, поэтому живой текст выдаётся кусками 4–6 с
  по тишине; после остановки весь WAV перерасшифровывается кусками 30 с
  (`LocalFileTranscriber`) и сохраняется как FINAL. Живые куски — только превью.
- Обновления: `UpdateChecker` тихо читает `releases/latest` GitHub при старте, баннер на
  главной + строка в настройках; ссылка на APK открывается в браузере.
- «Завершить» = пауза + шторка сохранения; свайп шторки возвращает к записи, а не
  финализирует сессию. Окончательная остановка — только Save/Discard/уведомление.
- Модель не прогревается при старте приложения: загрузка начинается по кнопке в настройках,
  чтобы не качать 215 МБ без запроса.
- Из облачной STT при языке «авто» всегда отправляется `language=ru` + русский prompt,
  чтобы Whisper не уходил в испанский/другой язык.
- Корзина: отдельный экран, восстановление, удаление навсегда с аудио; «Очистить историю»
  переносит всё в корзину; просроченное чистится при старте приложения.
- Аудио: локальный WAV пишется в 48 кГц mono PCM16; для локальной GigaAM поток
  усредняется до 16 кГц, для облачной STT создаётся временная 16 кГц копия (лимит 15 МБ).
  48 кГц WAV ~5.8 МБ/мин — при долгих записях следить за местом.
- STT-чанки: `WavChunker` режет 16 кГц WAV на куски до 6 минут (11.5 МБ), выбирая
  самую тихую 300-мс паузу после 5 минут; куски уходят последовательно, прогресс
  показывается в шторке сохранения. Теоретический лимит 15 МБ — ~7 мин 49 с.
- Чувствительность микрофона: gain 0.5–1.5 в DataStore, применяется к PCM до записи и GigaAM.
- AI: отдельные списки подключений для текста и STT; ключи и JSON шифруются Android Keystore;
  модели грузятся из `/models` внутри окна настройки; пресеты Polza/OpenAI/Anthropic (текст)
  и Polza/OpenAI/Groq (STT). Без текстового подключения — handoff в AI-приложение.
- Polza STT-модели имеют тип `stt` (не `audio`); список капнут до 30 строк + поиск;
  ключ и адрес можно скопировать из текстового API кнопкой «Использовать API текстовой модели».
- Экспорт TXT/MD/DOCX через FileProvider + системный «Поделиться» сразу после выбора формата.
- UI-кнопки — pill (CircleShape); волны/спектр повторяют формулы прототипа.
- Палитры: дополнительный `accent3/waveA/B/C` — Lavender розовый, Mint киберпанк
  (cyan/violet/neon pink), Sunset жёлтый, Graphite без изменений. Градиент волн
  симметричный A→B→C→A, чтобы края не обрывались; фон — анимированное «пламя»
  из размытых сфер accent/accent2/accent3 у нижнего края (`EchoesBackground`),
  верхняя подсветка едва заметна (~1%).
- Настройки разделены на вкладки «Вид», «Запись», «ИИ», «Данные» (`SettingsTab`);
  переключаются тапом и свайпом со slide-анимацией; в «Вид» есть живое превью
  волн/спектра. Модели STT и режим распознавания — во «Записи», промпты и
  текстовые API — в «ИИ».
- Чувствительность микрофона читается через `settings.first()` перед стартом, чтобы не
  использовать дефолтный gain; экран записи показывает живое превью с автоскроллом,
  тап — полный текст. При тишине волны схлопываются в линию (noise gate).
- В режиме `API` на экране записи показывается облачная подсказка; при ошибке облака
  сохраняется локальный текст. В режиме `BUILT_IN` — статус «Черновик · локально».
- Пока GigaAM декодирует очередной кусок, в конце текста (и вместо пустого превью)
  показываются шиммер-«кирпичики» (`ShimmerBricks`), чтобы экран не выглядел зависшим.
- Лаунчер: adaptive icon с 5-полосным waveform, статическая (смена палитры меняет
  только акценты в приложении). Динамические `activity-alias` убраны: отключение
  запущенного alias убивало задачу при смене палитры.
- v1.2.0 выпущена без анимаций (п. 9–10): пользователь отложил их, референсы не пришли;
  настраиваемая анимация текста и новые волны/спектр — следующее обновление.
- «Продолжить» не переименовывает существующую запись (автоназвание только для новых).
- Нормализацию нельзя «применить» к записи из нескольких частей — только скопировать.

## Code style and rules

- TDD для логики; перед коммитом — тесты, сборка, lint.
- Conventional Commits; коммиты в ветку, PR не открывать.
- Русские строки в `res/values/strings.xml`.
- Без dynamic color; 4 палитры; минимум 48 dp для целей.
- Не коммитить секреты, ключи, `local.properties`.

## Key paths and services

- План: `docs/superpowers/plans/2026-12-08-echoes-android.md`
- Спека/дизайн/архитектура: `docs/01-product-spec.md`, `docs/02-design.md`, `docs/03-architecture.md`
- Прототип: `prototype/index.html`
- Прототип десктопа: `prototype/desktop.html` (переиспользует `data.js`, `viz.js`, `theme.css`)
- Ledger: `.superpowers/sdd/2026-12-08-echoes-android/progress.md` (git-ignored)
- APK: `app/build/outputs/apk/debug/app-debug.apk`
- GigaAM-модель на устройстве: `filesDir/models/gigaam-v3/model.int8.onnx` + `tokens.txt`
- sherpa-onnx: `app/libs/sherpa-onnx-static-link-onnxruntime-2.0.3.aar`
- Release: https://github.com/mtul-design/echoes---/releases/tag/v1.2.0
  (asset `ECHOES-1.2.0-debug.apk`, 98 590 404 Б,
  SHA-256 `D35E68B11D45F59B538C3B5ED406389315405A70F973C66F18FD934C737DD38E`;
  предыдущий — v1.1.0)
- Room schema: `app/schemas/com.echoes.app.core.data.db.EchoesDatabase/1.json`, `2.json`
- Third-party: `docs/third-party.md`

## Recurring mistakes

- Compose BOM 2025.12+/Haze 1.7+ требуют compileSdk 37 и AGP 9.1 — не обновлять без миграции.
- `@Insert(REPLACE)` на сессии каскадно удаляет транскрипты — использовать `@Upsert`.
- Обычный sherpa AAR требует `libc++_shared.so` и падает с `dlopen failed` — использовать
  `sherpa-onnx-static-link-onnxruntime-2.0.3.aar` (в нём onnxruntime и C++ вшиты).
- GigaAM: куски 25–30 с дают лучший текст; live-куски короче ~4 с теряют слова,
  поэтому финал всегда перерасшифровывается по всему файлу.
- Whisper в sherpa: обязателен `featureDim = 80` и `OfflineWhisperModelConfig` с
  encoder/decoder; GigaAM — `nemo` и `featureDim = 64`. Ошибка featureDim = падение/мусор.
- `saveAudio = false` при дозаписи должен чистить только аудио новой части, не прошлых.
- Debug-подпись релиза и отсутствие `FLAG_SECURE` — известные ограничения MVP.

## Aura UI concept (2026-12-12)

- `prototype/aura.html` — самостоятельный концепт-лист пяти экранов ECHOES в стиле
  тёмного data-driven UI: aura-градиенты, бенто, dot-matrix цифры (SVG), сигнальный
  жёлтый, приборные шкалы; офлайн, без внешних шрифтов.
- Главный — консоль пуска записи; «Запись» — минимальный live-экран (время, анимация,
  сокращённый текст, пауза/стоп), полный текст открывается по тапу в шторке.
- Настройки — 4 рабочие вкладки «Вид / Запись / ИИ / Данные» с функциями текущего
  приложения (режим и модель STT, микрофон, промпты, хранилище, экспорт, корзина,
  обновления). Переключение вкладок, тумблеры и шторка текста — интерактивны.
- Утверждённый функциональный прототип `prototype/index.html` не изменялся.

## Desktop prototype (2026-12-12)

- Обновлён `prototype/ECHOES — десктоп.html`: самостоятельный Windows 11-прототип, паритет с мобильным прототипом по функциям.
- Один HTML-файл (CSS/JS inline), работает офлайн; localStorage-ключи `echoes.desktop.v2.*`.
- Windows-приложение: WPF + WebView2; UI остаётся HTML из этого файла и копируется в Assets при сборке.
- Сборка: `dotnet build desktop/Echoes.Desktop.sln -c Debug`; публикация: `desktop/publish.ps1` -> `desktop/dist/win-x64/ECHOES.exe` (self-contained, single-file).
- Ветка desktop-приложения: `feat/windows-desktop`.
- Захват системного звука, трей, глобальная горячая клавиша и папка записей в прототипе — демо-заглушки.
- Дизайн desktop-прототипа: компактный масштаб, pill-кнопки, крупные радиусы карточек, без градиентов (один акцентный цвет).
