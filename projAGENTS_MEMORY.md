# Project agent memory

## Project overview

- ECHOES — Android-диктофон с живой транскрибацией, историей, саммари и экспортом.
- HTML-прототип утверждён 08.12.2026; текущий этап — Android MVP.
- Приватный репозиторий: https://github.com/mtul-design/echoes.
- PR не открывать: только коммиты в ветки.
- Рабочая ветка: `feat/android-mvp`; `main` — база.

## Stack

- `minSdk 31`, `targetSdk/compileSdk 36`, JDK 17.
- Kotlin 2.2.21, AGP 8.13.2, Gradle 8.13, KSP 2.2.21-2.0.5.
- Compose BOM 2025.11.01, Material 3, Navigation 2.9.8.
- Room 2.8.2, DataStore 1.1.7, WorkManager 2.10.5, Media3 1.8.0, Haze 1.6.10.
- Vosk 0.3.75 + `vosk-model-small-ru-0.22` (46 MB zip) вшита в APK.

## Commands

- Сборка: `.\gradlew.bat :app:assembleDebug`
- Тесты: `.\gradlew.bat :app:testDebugUnitTest`
- Lint: `.\gradlew.bat :app:lintDebug`
- JDK: `C:\Program Files\Eclipse Adoptium\jdk-17.0.16.8-hotspot`
- SDK: `%LOCALAPPDATA%\Android\Sdk`
- Устройство: adb over Wi-Fi; искать через `adb mdns services`, подключать `adb connect <ip>:<port>`.

## Architecture decisions

- Один модуль `:app`; пакеты `core/*`, `feature/*`, `service`, `worker`; ручной DI `AppContainer`.
- Room: `recording_sessions`, `transcripts`, `segments`, `ai_insights`; версия 1.
- Для родительских строк использовать `@Upsert`, не `@Insert(REPLACE)` — REPLACE каскадно удаляет детей.
- Движки за интерфейсами `StreamingTranscriber`, `FinalTranscriber`, `InsightGenerator`.
- Vosk-модель распаковывается из `assets/models` в `filesDir` при первом использовании; сеть не нужна.
- Live-черновик = Vosk small; при сохранении можно отправить WAV в облачный
  `/audio/transcriptions` (Whisper-совместимый), иначе сохраняется локальный текст.
- «Завершить» = пауза + шторка сохранения; свайп шторки возвращает к записи, а не
  финализирует сессию. Окончательная остановка — только Save/Discard/уведомление.
- Vosk-модель прогревается в фоне при старте `AppContainer`, чтобы запись начиналась быстрее.
- Из облачной STT при языке «авто» всегда отправляется `language=ru` + русский prompt,
  чтобы Whisper не уходил в испанский/другой язык.
- Корзина: отдельный экран, восстановление, удаление навсегда с аудио; «Очистить историю»
  переносит всё в корзину; просроченное чистится при старте приложения.
- Аудио: локальный WAV пишется в 48 кГц mono PCM16; для Vosk поток усредняется
  до 16 кГц, для облачной STT создаётся временная 16 кГц копия (лимит 15 МБ).
  48 кГц WAV ~5.8 МБ/мин — при долгих записях следить за местом.
- STT-чанки: `WavChunker` режет 16 кГц WAV на куски до 6 минут (11.5 МБ), выбирая
  самую тихую 300-мс паузу после 5 минут; куски уходят последовательно, прогресс
  показывается в шторке сохранения. Теоретический лимит 15 МБ — ~7 мин 49 с.
- Чувствительность микрофона: gain 0.5–1.5 в DataStore, применяется к PCM до записи и Vosk.
- AI: отдельные списки подключений для текста и STT; ключи и JSON шифруются Android Keystore;
  модели грузятся из `/models` внутри окна настройки; пресеты Polza/OpenAI/Anthropic (текст)
  и Polza/OpenAI/Groq (STT). Без текстового подключения — handoff в AI-приложение.
- Polza STT-модели имеют тип `stt` (не `audio`); список капнут до 30 строк + поиск;
  ключ и адрес можно скопировать из текстового API кнопкой «Использовать API текстовой модели».
- Экспорт TXT/MD/DOCX через FileProvider + системный «Поделиться» сразу после выбора формата.
- UI-кнопки — pill (CircleShape); волны/спектр повторяют формулы прототипа.
- Чувствительность микрофона читается через `settings.first()` перед стартом, чтобы не
  использовать дефолтный gain; экран записи показывает живое превью с автоскроллом,
  тап — полный текст. При тишине волны схлопываются в линию (noise gate).
- Если подключена облачная STT-модель, на экране записи показывается
  «Текст примерный. После сохранения расшифруем облачной моделью».
- Лаунчер: adaptive icon с 5-полосным waveform, статическая (смена палитры меняет
  только акценты в приложении). Динамические `activity-alias` убраны: отключение
  запущенного alias убивало задачу при смене палитры.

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
- Модель: `app/src/main/assets/models/vosk-model-small-ru-0.22.zip`
- Room schema: `app/schemas/com.echoes.app.core.data.db.EchoesDatabase/1.json`
- Third-party: `docs/third-party.md`

## Recurring mistakes

- Compose BOM 2025.12+/Haze 1.7+ требуют compileSdk 37 и AGP 9.1 — не обновлять без миграции.
- `@Insert(REPLACE)` на сессии каскадно удаляет транскрипты — использовать `@Upsert`.
- `alphacephei.com` недоступен с телефона — модель брать из APK или через adb.
- Debug-экран ASR spike не является финальным UI; заменить реальным экраном записи.
