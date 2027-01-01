# Changelog

All notable changes to **Chameh (چامه)** will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

### Added
- Stage 7 phase 1 (issue #79): versioned `chameh-data` bundle downloads behind the
  `CHAMEH_BUNDLE_DATA_ENABLED` build flag, **disabled by default** because the data release is
  not published yet (`approvedSourceNames` is empty). When enabled, a poet present in the
  HTTPS manifest is downloaded as `<slug>.ndjson.gz`, verified by exact size, SHA-256, record
  structure and counts, filtered by the selected catIds into the existing staging format, and
  imported through the same transactional path with `sourceType = "ganjoor"`, so bookmarks and
  existing rows update in place. A missing manifest or a poet outside it falls back to the
  Ganjoor API; integrity failures are permanent and import nothing. The catalog stays on the
  API in this phase (the manifest has no collection list), the imported bundle version is
  recorded in private storage, and the app version remains `1.0.1` / `versionCode 7` until the
  data release, bookmark proof against real data, and owner approval (see
  `docs/RELEASE_PROCESS.md`).

## [1.0.1] - Ganjoor credit

Small patch release. The About screen now credits Ganjoor, states the data license (CC BY-NC-SA 4.0) and that the app is non-commercial, and links to the data repository `github.com/ganjoor/ganjoor-data`, following Ganjoor's written reply, which said one mention is enough to follow the license (summary in `docs/GANJOOR_PERMISSION.md`, PR #70). Version metadata `1.0.1` / `versionCode 7`. No other functional change.

## [1.0.0] - First stable release

Version metadata `1.0.0` / `versionCode 6`. Contains everything listed under 0.5.0 below plus the Stage 6 work: text contrast fixes in the Cheerful, Dark Lapis and Dark Green themes, heading semantics for screen readers, R8-minified release build (built in CI), app backup disabled, signing key files ignored by Git, weekly Dependabot updates, WorkManager 2.12.0, a query-plan guard test, emulator tests (launch, database persistence, Persian search, Room migrations), and a fix for multi-word Persian search on Android (FTS4 terms were joined with the AND keyword, which Android's SQLite treats as a literal word).

Known limitations: content is downloaded from the public Ganjoor API, so new downloads depend on it; the legal review of content rights and a privacy policy text are not done; performance numbers, TalkBack and tablet checks were not measured; flaky pagination tests are tracked in #23.

### Added (Stage 5, included in 1.0.0)
- Stage 5B (Issue #7, PR #22): poem bookmarks. Room schema version 4 with `bookmarks` table (`MIGRATION_3_4`, exported `4.json`), idempotent add/remove repository operations, bookmark toggle in the poem reader, and a saved-poems screen (poet and collection context, empty and error states) reachable from the home screen. Bookmarks are removed together with their poem when a downloaded poet or collection is deleted. Covered by repository, migration 3 to 4, and screen UI tests.
- Stage 5B follow-ups (Issue #7, PRs #24 and #25): a Persian snackbar when adding or removing a bookmark fails, and an app-level navigation test (home, saved poems, reader, back).
- Stage 5C (Issue #8, PRs #26 to #29): reading preferences persisted in DataStore Preferences (`LineSpacing`: compact/normal/relaxed, `VerseSpacing`: tight/normal/wide, optional verse numbers in Persian digits) with controls in the poem reader below the existing font-size selector, applied to the reader layout. Defaults equal the previous layout; unknown stored values fall back to defaults. The verse number column grows with large system fonts. Covered by persistence, UI and theme/large-font tests (all four themes at font scale 1.0 and 2.0).

### Fixed
- Complete Stage 4.1 stabilization in merged PR #1 (`3c434003c1e4bc99465cd82bbbcf14750deaac51`); this is not a published `0.4.1` release and the app version metadata remains `0.4.0` / versionCode `4`.
- Generate an ephemeral debug keystore in GitHub Actions so Debug builds do not depend on a developer-local signing file.
- Reject late download progress updates after cancellation and make cancellation a conditional database transition before stopping WorkManager, preventing completed tasks from being relabeled as cancelled.
- Persist the collision-resolved poem slug during source-isolated imports.
- Add regression tests for cancelled progress updates, completed-task cancellation races, and manual/Ganjoor poem slug collisions.
- Add Ganjoor attribution and clarify that the GPL-3.0 license of service software does not automatically license poem texts.

### Documentation
- Align README with implemented v0.4.0 functionality and correct the documented download/import safety limits.

### Planned
- Stage 6: performance, accessibility, security/privacy review, real-device testing and the signed `v1.0.0` release.

## [0.5.0] - Search, Bookmarks & Reading Settings

Version metadata only (`versionName = 0.5.0`, `versionCode = 5`); no GitHub Release or tag has been published yet. The entries above under "Unreleased" for Stage 5B and 5C belong to this version, together with offline Persian full-text search (Stage 5A, FTS4, migration `2 -> 3`) and its search screen.

## [0.4.0] - Ganjoor Content Import & Offline Downloads

### Added
- **Ganjoor Remote Data Layer (`data/remote`, `domain/model/GanjoorCatalogModels.kt`)**: HTTPS-only Retrofit + OkHttp + Moshi client for `https://api.ganjoor.net/` (`api/ganjoor/poets`, `poet/{id}`, `cat/{id}`, `poem/{id}`) with connectivity checks, timeouts, typed `RemoteError` mapping, verse-couplet vs free-form mapping, relative image resolution, and source attribution metadata.
- **Ganjoor Catalog & Poet Download Detail UI (`features/catalog`)**: Searchable, paginated catalog (`GanjoorCatalogScreen` using `PersianTextNormalizer.normalizePoetName`) showing live local download badges (`not downloaded`, `downloading`, `partial`, `complete`), and `DownloadPoetDetailScreen` supporting selective/bulk collection download with active progress, cancel, retry, and reader jump actions.
- **Persistent Download Manager & Room v2 Migration (`data/local`, `data/download`)**: Upgraded `ChamehDatabase` to schema version `2` with `DownloadTaskEntity`, `DownloadTaskDao`, exported `2.json` schema, and verified `MIGRATION_1_2` (no destructive fallback). Added `WorkManagerDownloadScheduler`, `GanjoorDownloadWorker` (connected-network constraint, exponential backoff, max retry threshold), duplicate active job prevention, and startup recovery (`recoverInterruptedTasks`) in `ChamehApplication`.
- **Staged Validation & Atomic Import Pipeline (`GanjoorImportPipeline`)**: Cycle-safe BFS sub-category traversal, streaming UTF-8 NDJSON staging under `cacheDir/ganjoor_staging`, re-read structural/count/uniqueness verification before database writes, atomic transactional commit via `LibraryRepository.importPoetBundle`, idempotent `(sourceType, sourceId)` upserts, and guaranteed temp file cleanup in `finally`.
- **Downloads Manager UI & Navigation (`features/downloads`, `navigation/AppNavigation.kt`, `HomeScreen.kt`)**: Active task queue with real progress metrics (`realProgressFraction` / real `payloadBytes`) or indeterminate state before poem totals resolve, cancel/retry controls, offline downloaded poets/collections list, confirmation dialogs, and source-isolated deletions (`sourceType = "ganjoor"` only).
- **Documentation & Verification**: Added `docs/GANJOOR_SOURCE.md`, `docs/DOWNLOAD_ARCHITECTURE.md`, and `docs/IMPORT_PIPELINE.md`, updated `docs/DATA_ARCHITECTURE.md`, `docs/UI_ARCHITECTURE.md`, and `ROADMAP.md`, and verified 86/86 unit, Room migration, pipeline, MockWebServer, WorkManager, and Robolectric Compose E2E tests alongside debug APK compilation and Android Lint (0 errors).

## [0.3.0] - Poetry Library & Reader

### Added
- **Poets Screen (`features/poets`)**: Paginated poet browsing backed by Room (`observePoetSummariesPage`), ordered by `sortOrder`, displaying real collection/poem counts and lifespan years in Persian digits without N+1 queries, plus Loading, Empty, and Error recovery states.
- **Poet Detail Screen (`features/poetdetail`)**: Real poet profile displaying valid-URL-only portraits via Coil (hidden cleanly when absent/invalid/offline), optional lifespan years and biography, real total work counts, ordered collections with per-collection poem counts, empty collections state, and missing-poet not-found handling.
- **Collection Poems Screen (`features/collectionpoems`)**: Paginated poem listing (`observePoemsPageByCollection`) displaying poet name, collection title, real poem count, ordered poems, duplicate-load guards, empty collection state, and missing-collection handling.
- **Poem Reader Screen (`features/poemreader`)**: Distraction-free Persian poetry reader supporting adaptive classical two-hemistich couplets (staggered RTL on compact screens, two-column RTL on wide screens) and free-form / Nimaic verses (`Verse.text` without forced splitting), plus an unobtrusive collapsible 4-level poetry font-size control (`PoetryFontSize`) persisted in DataStore Preferences.
- **Navigation & Home Integration**: Extended `AppNavigation` with stable `Long` ID routes (`poets`, `poet/{poetId}`, `collection/{collectionId}`, `poem/{poemId}`) preserving full back-stack semantics alongside `Home`, `Settings`, and `About`, and wired `HomeScreen` to live `LibraryStats` while preserving authentic empty states.
- **Non-breaking Repository Projections**: Added `PoetSummary`, `CollectionSummary`, `observePoetSummariesPage`, `observeCollectionSummariesByPoet`, and `observePoemCountByCollection` without altering Room schema version 1.
- **UI Architecture Documentation**: Added `docs/UI_ARCHITECTURE.md` documenting screens, ViewModels, navigation routes, pagination, and Persian reader typography.
- **Comprehensive Stage 3 Test Suite**: Added 21 new real Room + Robolectric tests (`PoetsFeatureTest`, `PoetDetailFeatureTest`, `CollectionPoemsFeatureTest`, `PoemReaderFeatureTest`, `Stage3NavigationAndThemeTest`) with all 42 Stage 1 & Stage 2 tests preserved (63/63 passing).

## [0.2.0] - Offline Data Foundation

### Added
- Domain models for offline Persian poetry storage: `Poet`, `Collection`, `Poem`, `Verse` (supporting both classical couplets and free-form Persian verse structures), `LibraryStats`, and dataset-agnostic `ImportModels`.
- Pure-Kotlin `PersianTextNormalizer` with documented, non-destructive Persian normalization rules (`ي/ی`, `ك/ک`, diacritics, kashida, Unicode NFC, digits, and space-consistent ZWNJ policy).
- Room local database (`ChamehDatabase`, schema version 1, `exportSchema = true`, exported JSON schema at `app/schemas/.../1.json`) with four relational entities (`PoetEntity`, `CollectionEntity`, `PoemEntity`, `VerseEntity`), `CASCADE` foreign keys, unique slug/source constraints, and ordering/search indexes.
- Four Room DAOs (`PoetDao`, `CollectionDao`, `PoemDao`, `VerseDao`) with predictable ordering, reactive `Flow` queries, pagination (`LIMIT/OFFSET`), and safe `ABORT` conflict handling.
- `LibraryRepository` interface and `LibraryRepositoryImpl` with batched verse inserts (`500` per batch) and atomic transactional `importPoetBundle` with progress reporting and rollback on failure.
- Lightweight singleton lifecycle wiring via `DatabaseModule` and lazy properties on `ChamehApplication` without adding Hilt overhead.
- Architecture documentation in `docs/DATA_ARCHITECTURE.md` and `ROADMAP.md` tracking the staged GitHub development plan.
- 25 new verified tests: `PersianTextNormalizerTest` (13), `ChamehDatabaseTest` (6 real in-memory Room tests), and `LibraryRepositoryTest` (6 real Room-backed repository tests), alongside all 17 preserved `v0.1.0` tests (42/42 passing).

### Fixed (Targeted Quality Gate)
- Source-aware idempotent upserts in `LibraryRepositoryImpl.importPoetBundle`: matches existing poets, collections, and poems by `(sourceType, sourceId)` before falling back to `slug`, and coerces blank `sourceType`/`sourceId` values to `null`.
- Scoped `CollectionEntity` and `PoemEntity` source uniqueness to `(poet_id, source_type, source_id)` and `(collection_id, source_type, source_id)` for safe multi-source dataset ingestion.
- Removed redundant B-Tree index on `verses.normalized_text` to keep Ganjoor-scale bulk inserts fast and storage lean ahead of Stage 5 FTS indexing.
- Stripped `ZWJ` (`U+200D`) in `PersianTextNormalizer` instead of converting it to a space, preventing intra-word splitting while preserving `ZWNJ` (`U+200C`) space equivalence.

## [0.1.0] - Initial Foundation

### Added
- Android application foundation under `ir.chameh.app` (`minSdk = 26`, Kotlin, Jetpack Compose, Material 3).
- Global Persian-first RTL layout support and Bidi-safe LTR helpers for version and technical strings.
- Centralized typography system with `Display`, `Headline`, `Title`, `BodyLarge`, `Body`, `BodySmall`, `Label`, and `PoetryText` tokens.
- Exactly four fixed themes with centralized semantic color tokens:
  - Minimal White (`minimal_white`, default)
  - Dark Lapis (`dark_lapis`)
  - Dark Green (`dark_green`)
  - Cheerful Soft Colors (`cheerful_soft`)
- Persistent theme selection powered by AndroidX DataStore Preferences (`SettingsRepository` + `ChamehViewModel`), applying immediately without restarting the app.
- Reusable `ThemeSelector` and `AppTopBar` components.
- Initial `HomeScreen` (with Library, Poets, and Downloads empty states and initial search UI), `SettingsScreen`, and `AboutScreen` connected via Navigation Compose.
- Unit tests (`ThemeModeTest`, `SettingsRepositoryTest`, `ChamehViewModelTest`) and Robolectric Compose UI tests (`ChamehUiTest`).
- Official Gradle Wrapper and GitHub Actions CI workflow (`.github/workflows/android.yml`).
