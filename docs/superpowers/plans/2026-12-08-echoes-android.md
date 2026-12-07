# ECHOES Android MVP Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use subagent-driven-development (recommended) or executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Собрать Android-приложение ECHOES: запись, живой черновик, финальный проход, история, деталь, экспорт, офлайн-саммари и настройки — по утверждённому прототипу.

**Architecture:** Один модуль `:app`, пакеты по ответственности (`core/*`, `feature/*`, `service`, `worker`), ручной DI через `AppContainer`. `RecordingEngine` — единый state machine записи; foreground service держит процесс, Room хранит сессии/транскрипты/сегменты, WorkManager делает финальный проход. Движки ASR и ИИ скрыты за интерфейсами; MVP работает офлайн.

**Tech Stack:** Kotlin 2.2.21, Compose BOM 2025.12.01, Material 3, Navigation 2.9.8, Room 2.8.2, DataStore 1.1.7, WorkManager 2.10.5, Media3 1.8.0, Haze 1.7.3, AGP 8.13.2, Gradle 8.13, JDK 17.

**Spec:** `docs/01-product-spec.md`, `docs/02-design.md`, `docs/03-architecture.md`, `docs/superpowers/specs/2026-12-08-echoes-design.md`.

## Global Constraints

- `minSdk 31`, `targetSdk 36`, `compileSdk 36`, JDK 17.
- Пакет `com.echoes.app`; RU-only интерфейс, строки в `res/values/strings.xml`.
- Material 3 + собственная схема; **не использовать dynamic color**.
- Все данные локальны; никакой аналитики, аккаунтов и сетевых вызовов в MVP.
- Ошибки — человеческим текстом; никаких кодов исключений на экране.
- Каждая задача заканчивается зелёными `testDebugUnitTest` + `assembleDebug` и коммитом.
- Секреты и ключи не коммитить; `local.properties` в `.gitignore`.
- Conventional Commits, ветка `main`, задачи — отдельными коммитами.
- Версии: AGP 8.13.2, Gradle 8.13, Kotlin 2.2.21, KSP 2.2.21-2.0.5,
  Compose BOM 2025.11.01, Room 2.8.2, DataStore 1.1.7, Work 2.10.5,
  Navigation 2.9.8, Lifecycle 2.9.4, Activity 1.12.4, Media3 1.8.0, Haze 1.6.10.
  Compose 1.12/Haze 1.7.3 требуют compileSdk 37 и AGP 9.1; откат на BOM 2025.11.01
  сохраняет AGP 8.13.2 и SDK 36.

## Review Focus

1. **Долгая запись с выключенным экраном** — сервис не убит, файл играется, черновик цел.
   Тест: `RecordingEngineTest.longSession_keepsStateAcrossScreenOff`.
2. **Пользователь скроллит во время замены черновика финалом** — нет прыжка и потери
   позиции. Тест: `RecordViewModelTest.replaceWhileUserScrolling_isDeferred`.
3. **Process death посреди записи** — черновик восстанавливается без дублей сегментов.
   Тест: `DraftRestoreTest.processDeath_noDuplicateSegments`.
4. **Кончилось место / отозвали микрофон** — спокойная ошибка, данные сохранены.
   Тест: `RecordViewModelTest.storageFull_keepsDraftAndStopsSafely`.
5. **Экспорт с кавычками, эмодзи, переносами и длинным названием** — валидные
   TXT/MD/DOCX и безопасное имя файла. Тест: `ExportersTest.escapesAndClampsName`.

---

### Task 1: Toolchain, skeleton, CI

**Files:**
- Create: `settings.gradle.kts`, `build.gradle.kts`, `gradle.properties`,
  `gradle/libs.versions.toml`, `app/build.gradle.kts`, `app/proguard-rules.pro`
- Create: `app/src/main/AndroidManifest.xml`,
  `app/src/main/java/com/echoes/app/EchoesApplication.kt`,
  `app/src/main/java/com/echoes/app/MainActivity.kt`,
  `app/src/main/java/com/echoes/app/ui/theme/{Color,Theme,Type}.kt`
- Create: `.github/workflows/android.yml`
- Test: `app/src/test/java/com/echoes/app/SmokeTest.kt`

**Interfaces:**
- Produces: `EchoesTheme(theme: EchoesThemeMode, palette: EchoesPalette, content: @Composable () -> Unit)`,
  `EchoesPalette` enum (LAVENDER, MINT, SUNSET, GRAPHITE), `EchoesThemeMode` (LIGHT, DARK, SYSTEM).
- Produces: `AppContainer` — создаётся в `EchoesApplication`, доступен через
  `LocalAppContainer` (CompositionLocal).

- [ ] **Step 1: Install SDK/toolchain.** Установить command-line tools, принять лицензии,
  поставить `platforms;android-36`, `build-tools;36.0.0`, `platform-tools`; создать
  `local.properties` с `sdk.dir`. Проверить `sdkmanager --list_installed`.
- [ ] **Step 2: Version catalog + Gradle.** Записать версии из Global Constraints.
  Включить `buildFeatures { compose = true }`, KSP, Room schema dir.
- [ ] **Step 3: Minimal app.** Manifest без разрешений, `MainActivity` с edge-to-edge,
  `EchoesTheme` с 4 палитрами и 2 темами, экран «ECHOES» с микрофоном-заглушкой.
- [ ] **Step 4: Build.** Run: `./gradlew :app:assembleDebug`. Expected: BUILD SUCCESSFUL.
- [ ] **Step 5: Smoke test.** `SmokeTest` проверяет, что `EchoesPalette.entries.size == 4`
  и `EchoesThemeMode.entries.size == 3`. Run: `./gradlew :app:testDebugUnitTest`.
- [ ] **Step 6: CI.** Workflow: JDK 17, `android-actions/setup-android@v3`,
  `./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug`.
- [ ] **Step 7: Commit.** `chore: scaffold Android app and CI`.

---

### Task 2: Domain model, Room, repositories

**Files:**
- Create: `core/model/{Session,Transcript,Segment,Insight,SessionStatus,SortOrder}.kt`
- Create: `core/data/db/{EchoesDatabase,Entities,Daos}.kt`
- Create: `core/data/{SessionRepository,SettingsRepository}.kt`
- Create: `core/data/settings/SettingsDataStore.kt`
- Test: `app/src/test/java/com/echoes/app/data/SessionRepositoryTest.kt`,
  `SettingsRepositoryTest.kt`

**Interfaces:**
- `SessionRepository`:
  `observeSessions(query: String, sort: SortOrder): Flow<List<SessionSummary>>`,
  `observeSession(id: String): Flow<Session?>`,
  `suspend createDraft(session: Session, transcript: Transcript, segments: List<Segment>)`,
  `suspend saveFinal(sessionId: String, transcript: Transcript, segments: List<Segment>)`,
  `suspend rename(id: String, title: String)`,
  `suspend trash(id: String)`, `suspend restore(id: String)`, `suspend purgeExpired(now: Long)`.
- `SettingsRepository`: `val settings: Flow<Settings>`, `suspend update(transform: (Settings) -> Settings)`.
- `Settings(theme, palette, language, liveText, saveAudio, autoTitle, viz, audioAsked)`.

- [ ] **Step 1: Failing DAO tests.** In-memory Room (Robolectric): insert session + segments,
  observe, soft delete hides it, purge removes it. Run and see fail.
- [ ] **Step 2: Entities/DAO.** Таблицы из `docs/03-architecture.md` §3; FK, индексы,
  `deletedAt`; `@Transaction` для сессии с транскриптом.
- [ ] **Step 3: Repository.** Маппинг entity↔domain, поиск `LIKE` по title/text,
  сортировка, TTL purge, сохранение финала в транзакции (старый transcript остаётся).
- [ ] **Step 4: DataStore tests.** Временный файл + `PreferenceDataStoreFactory`;
  дефолты, обновление, сохранение между экземплярами.
- [ ] **Step 5: Run tests.** `./gradlew :app:testDebugUnitTest`. Expected: PASS.
- [ ] **Step 6: Commit.** `feat(data): add Room schema, repositories and settings store`.

---

### Task 3: Design system, navigation, home and settings shell

**Files:**
- Create: `core/ui/components/{GlassSurface,EchoButton,MicButton,Spectrum,StatusBadge,EmptyState}.kt`
- Create: `core/ui/{Formatters.kt}`, `navigation/EchoesNavHost.kt`
- Create: `feature/home/{HomeScreen,HomeViewModel}.kt`
- Create: `feature/settings/{SettingsScreen,SettingsViewModel}.kt`
- Modify: `MainActivity.kt`
- Test: `app/src/test/java/com/echoes/app/feature/settings/SettingsViewModelTest.kt`,
  `app/src/test/java/com/echoes/app/theme/ThemeMappingTest.kt`

**Interfaces:**
- Routes: `home`, `history`, `detail/{sessionId}`, `settings`.
- `HomeViewModel` exposes `HomeUiState(lastSession: SessionSummary?, isRecording: Boolean, modeLabel: String)`.
- `SettingsViewModel` exposes `SettingsUiState(theme, palette, language, liveText, saveAudio, autoTitle, viz, audioAsked)` и `setTheme/palette/...`.

- [ ] **Step 1: Theme mapping test.** SYSTEM + dark system → DARK; palette maps accent
  values exactly (Lavender #7A5CFF, Mint #0FBFA0, Sunset #FF6B4F, Graphite #6E6A8A).
- [ ] **Step 2: Components.** Mic 112 dp, rings, GlassSurface, primary/ghost buttons,
  status chips, empty state, spectrum/waves с `Canvas` и `rememberInfiniteTransition`.
- [ ] **Step 3: NavHost + screens.** Home (mic, copy, chips, last-session row), Settings
  (theme, palettes with preview, recording switches, viz, data), History placeholder.
- [ ] **Step 4: Settings VM tests.** Toggle live text persists; palette change updates
  state; audioAsked default false.
- [ ] **Step 5: Build + visual smoke.** `assembleDebug`; на устройстве/эмуляторе проверить
  переходы home↔settings, смену темы/палитры, отсутствие обрезания на 360/412 dp.
- [ ] **Step 6: Commit.** `feat(ui): add design system, navigation shell and settings`.

---

### Task 4: Recording engine, foreground service, permissions, fake ASR

**Files:**
- Create: `core/audio/{AudioRecordSource,AacEncoder,RecordingEngine,RecordingState,VadChunker}.kt`
- Create: `core/transcription/{StreamingTranscriber,TranscriptionEvent,FakeStreamingTranscriber}.kt`
- Create: `service/RecordingService.kt`, `service/RecordingNotifications.kt`
- Create: `feature/record/RecordViewModel.kt`, `feature/record/MicPermission.kt`
- Modify: `AndroidManifest.xml`, `AppContainer.kt`
- Test: `app/src/test/java/com/echoes/app/audio/RecordingEngineTest.kt`,
  `VadChunkerTest.kt`

**Interfaces:**
- `RecordingEngine.start(language): Unit`, `pause()`, `resume()`, `stop(): RecordingResult`,
  `state: StateFlow<RecordingState>`, `partial: StateFlow<String>`,
  `segments: StateFlow<List<Segment>>`, `elapsedMs: StateFlow<Long>`.
- `RecordingResult(sessionId, audioFile: File?, durationMs, segments, stoppedByUser: Boolean)`.
- `StreamingTranscriber` per `docs/03-architecture.md` §4.
- Permission: `RECORD_AUDIO`, `POST_NOTIFICATIONS` (33+), `FOREGROUND_SERVICE`,
  `FOREGROUND_SERVICE_MICROPHONE` (34+).

- [ ] **Step 1: State machine test.** Fake source + fake clock: start→recording,
  pause freezes elapsed, resume, stop produces result; screen-off/long session keeps
  state (Review Focus 1). Run and see fail.
- [ ] **Step 2: Audio pipeline.** AudioRecord 16 kHz mono PCM16; AAC encoder to
  `filesDir/recordings/<id>.m4a`; fan-out to transcriber; `VadChunker` с перекрытием.
- [ ] **Step 3: Service + notification.** FGS type microphone, pause/stop actions,
  start only from foreground, `START_NOT_STICKY`, save draft every 2.5 s.
- [ ] **Step 4: Permission flow + первый вопрос.** Compose permission launcher + шит
  объяснения; отказ не роняет приложение; 33+/34+ ветки. После разрешения — одноразовый
  выбор «Текст + аудио / Только текст», `audioAsked=true` в DataStore; при повторном
  старте вопрос не показывается.
- [ ] **Step 5: Fake transcriber.** Эмитит русские partial/final по таймеру; позволяет
  проверить UI без модели.
- [ ] **Step 6: Tests + build.** `testDebugUnitTest` + `assembleDebug`.
- [ ] **Step 7: Commit.** `feat(recording): add audio engine, foreground service and permissions`.

---

### Task 5: Record screen, live transcript, finish sheet, save, history

**Files:**
- Create: `feature/record/{RecordScreen,TranscriptPane,RecordDock,FinishSheet}.kt`
- Create: `feature/history/{HistoryScreen,HistoryViewModel}.kt`
- Modify: `RecordViewModel.kt`, `EchoesNavHost.kt`, `HomeScreen.kt`
- Test: `RecordViewModelTest.kt`, `HistoryViewModelTest.kt`

**Interfaces:**
- `RecordUiState(status, elapsedMs, partial, segments, badge, error, scrollLocked)`.
- `RecordAction`: Start, Pause, Resume, Stop, Save, Discard, Overwrite, Continue.
- `HistoryUiState(items, query, sort, empty)`.

- [ ] **Step 1: RecordViewModel tests.** Partial/final styling state, pause/resume/stop,
  save creates session, discard moves to trash, deferred replacement while scrolling
  (Review Focus 2).
- [ ] **Step 2: Record UI.** Compact top, spectrum, transcript (final vs partial,
  auto-scroll, jump-to-last), dock. No text until first partial.
- [ ] **Step 3: Finish sheet.** Metrics, preview, Save/Continue/Overwrite/Delete;
  no X; destructive confirmations after 20 s; 33-word preview scroll.
- [ ] **Step 4: Save flow.** Immediate `DRAFT` + navigation home; автоназвание по первым
  словам (если включено) или «Запись <дата>»; toast; last-session row.
- [ ] **Step 5: History list.** Search, sort, rows, empty state, badges.
- [ ] **Step 6: Tests + manual.** Build; на устройстве записать 30 с, сохранить, открыть
  историю; проверить поворот/сворачивание.
- [ ] **Step 7: Commit.** `feat(record): add live transcript, finish sheet and history list`.

---

### Task 6: Final pass, detail screen, player, search/sort/trash

**Files:**
- Create: `worker/RefineSessionWorker.kt`,
  `core/transcription/{FinalTranscriber,FinalTranscript,FakeFinalTranscriber}.kt`
- Create: `feature/detail/{DetailScreen,DetailViewModel,AudioPlayer}.kt`
- Modify: `SessionRepository.kt`, `HistoryScreen.kt`, `EchoesNavHost.kt`
- Test: `RefineSessionWorkerTest.kt`, `DetailViewModelTest.kt`,
  `DraftRestoreTest.kt`

**Interfaces:**
- `FinalTranscriber.transcribe(audio: File, language: String): FinalTranscript`.
- Worker input: `sessionId`; output: success/failure; unique work `refine-<id>`.
- `DetailUiState(session, transcript, summary, highlights, aiState, playerState)`.
- Trash: `trash`, `restore`, `purgeExpired`.

- [ ] **Step 1: Worker tests.** Success → FINAL + new revision; failure → DRAFT_ONLY;
  retry; draft kept. Use WorkManager test harness + fake transcriber.
- [ ] **Step 2: Refine flow.** On save enqueue worker; status REFINING in UI; old draft
  remains revision 1; AI disabled until FINAL.
- [ ] **Step 3: Detail UI.** Title/rename, meta, status chip, player only if audio,
  copy/share/export, transcript, AI buttons; smooth replacement/scroll lock.
- [ ] **Step 4: Search/sort/trash UI.** Search by title/text, newest/oldest, trash bin
  14 days, restore/purge, empty states.
- [ ] **Step 5: Draft restore test.** Process death: restore draft without duplicate
  segments (Review Focus 3).
- [ ] **Step 6: Tests + device smoke.** Record → save → wait FINAL; open detail; play audio.
- [ ] **Step 7: Commit.** `feat(refine): add final pass, detail screen and trash`.

---

### Task 7: AI and export

> **AI approach changed 2026-12-08:** вместо экстрактивного генератора — ключ Polza AI
> для in-app запроса + handoff в Claude/ChatGPT/Qwen без ключа. См.
> `docs/01-product-spec.md` §7. Экспорт TXT/MD/DOCX остаётся.

**Files:**
- Create: `core/ai/{InsightGenerator,ExtractiveInsightGenerator,Highlights}.kt`
- Create: `core/export/{TranscriptExporter,TxtExporter,MdExporter,DocxWriter,ExportManager}.kt`
- Create: `app/src/main/res/xml/file_paths.xml`
- Modify: `DetailScreen.kt`, `DetailViewModel.kt`, `AndroidManifest.xml`
- Test: `ExtractiveInsightGeneratorTest.kt`, `ExportersTest.kt`

**Interfaces:**
- `InsightGenerator.summary(text): String`, `highlights(text): Highlights(points, tasks)`.
- `TranscriptExporter.export(session, format): ExportedFile(name, mime, bytes)`.
- `ExportManager.save(activity, file)` через `CreateDocument`; `share(file)` через FileProvider.

- [ ] **Step 1: AI tests.** Summary 3–5 предложений без новых фактов; highlights
  дедуплицированы; задачи отделены; пустой/короткий текст; `DRAFT_ONLY` warning.
- [ ] **Step 2: AI UI.** Two tonal buttons, pending skeleton, error retry, stale hash,
  copy/export, original text unchanged.
- [ ] **Step 3: Export tests.** TXT/MD content; DOCX unzip + XML parse; escaping
  `& < > "`, emoji, newlines; filename clamps to 50 chars (Review Focus 5).
- [ ] **Step 4: Export UI.** Format sheet, «Готовим файл…», SAF save, share, toasts.
- [ ] **Step 5: Build + manual.** Сохранить каждый формат, открыть DOCX в Word/Google Docs.
- [ ] **Step 6: Commit.** `feat(ai-export): add extractive insights and TXT/MD/DOCX export`.

---

### Task 8: Real ASR spike — sherpa-onnx streaming + whisper final

> **Spike.** Ветка `spike/real-asr`; не мержить в `main` до отчёта с замерами.

**Files:**
- Create: `core/transcription/sherpa/*`, `core/transcription/whisper/*`,
  `core/transcription/ModelStore.kt`, `feature/settings/ModelScreen.kt`
- Test: `ModelStoreTest.kt`, `AudioChunkerTest.kt`

**Interfaces:**
- `ModelStore.ensureStreamingModel(): Flow<DownloadProgress>`, `ensureFinalModel()`.
- `SherpaStreamingTranscriber : StreamingTranscriber`.
- `WhisperFinalTranscriber : FinalTranscriber`.
- Fallback: `NoopStreamingTranscriber` + `FakeFinalTranscriber` if model missing.

- [ ] **Step 1: Find artifacts.** Проверить наличие AAR/нативных libs sherpa-onnx и
  русской streaming-модели; зафиксировать размер/лицензию. Если AAR нет — собрать
  из исходников или использовать Vosk (AAR + русская модель) / whisper.cpp, решение
  записать. Vosk — основной fallback: офлайн, streaming, Android 12.
- [ ] **Step 2: Model download.** Прогресс, SHA-256, отмена, хранение в `filesDir`.
- [ ] **Step 3: Streaming integration.** 16 kHz PCM → partial/final; latency замер.
- [ ] **Step 4: Final integration.** VAD-чанки → whisper.cpp; таймкоды, склейка,
  дедупликация стыков.
- [ ] **Step 5: Device measurements.** Realme 7 Pro: 10 мин русской речи; partial
  latency, final chunk time, RSS, нагрев. Acceptance: partial < 1.5 s, 1 мин финала
  < 30 s, RSS < 300 MB, без крэшей.
- [ ] **Step 6: Report + decision.** Если acceptance не выполнены — оставить fake +
  DRAFT_ONLY и вынести облачный провайдер в отдельный план. Не ломать UI.
- [ ] **Step 7: Commit (spike branch).** `spike(asr): integrate sherpa-onnx and whisper.cpp`.

---

### Task 9: Motion, edge-to-edge, accessibility, release

**Files:**
- Modify: `core/ui/components/*`, `MainActivity.kt`, `AndroidManifest.xml`,
  `app/build.gradle.kts`, CI workflow
- Create: `docs/release-checklist.md`, `app/src/main/res/values/themes.xml`

**Interfaces:** none.

- [ ] **Step 1: Edge-to-edge.** Прозрачные системные бары, `WindowInsets`, ime insets
  для поиска, проверка 360/412/420 dp.
- [ ] **Step 2: Motion.** AnimatedContent/Visibility, Haze glass, reduced motion,
  длительности из design doc; профилировать на 720G.
- [ ] **Step 3: Accessibility.** 48 dp targets, content descriptions, font scale 200%,
  контраст, TalkBack статуса записи.
- [ ] **Step 4: Storage/permission edge.** Storage full, mic revoked, battery
  optimization screen (Review Focus 4).
- [ ] **Step 5: Release build.** `assembleRelease` с minify; проверить APK на Realme 7 Pro;
  пройти чек-лист 12 критериев из product spec.
- [ ] **Step 6: CI artifact.** Загружать debug APK; тег `v0.1.0`.
- [ ] **Step 7: Commit.** `chore(release): polish motion, accessibility and ship v0.1.0`.

---

## Execution Notes

- **Порядок для снижения риска:** Task 1 → Task 8 (ASR spike) → Tasks 2–7 → Task 9.
  Если ASR не сходится, меняем движок (Vosk/облако) до UI-полировки.
- Tasks 1–7 дают полностью рабочее приложение с fake-транскрибацией и офлайн-ИИ.
- Task 8 — отдельный риск; при провале приложение остаётся рабочим (DRAFT_ONLY).
- Реальные модели не коммитить; качать по SHA и хранить в `filesDir`.
- После каждой задачи — `git status`, тесты, сборка, коммит; PR не обязателен для соло,
  но ветка задачи и зелёный CI — обязательны.
