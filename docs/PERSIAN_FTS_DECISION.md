# Persian Offline Search: FTS Architecture Decision (Stage 5A.1)

**Status:** Accepted for implementation in Stage 5A.2  
**Decision:** Room FTS4 with SQLite's `unicode61` tokenizer  
**Compatibility floor:** Android `minSdk = 26`, Room `2.7.0`  
**Database:** Current production schema remains version `2`; this discovery issue does not change it.

## 1. Decision and compatibility evidence

Use Room's `@Fts4` entity backed by SQLite FTS4 and the `unicode61` tokenizer.

- Room documents `@Fts4` as a supported FTS entity (available since Room 2.1.0) and explicitly lists `unicode61` among its built-in FTS4 tokenizers: [Room Fts4 API](https://developer.android.com/reference/androidx/room/Fts4).
- Android documents SQLite `3.18` for API 26: [Android SQLite version table](https://developer.android.com/reference/android/database/sqlite/package-summary).
- SQLite documents FTS5 as a separately enabled compile-time feature (`SQLITE_ENABLE_FTS5`), rather than something guaranteed merely by the SQLite version: [SQLite compile-time options](https://www.sqlite.org/compile.html). Therefore, the platform SQLite version alone is insufficient evidence to require FTS5 across all API 26+ vendor builds.
- FTS4's `unicode61` tokenizer classifies Unicode letters and numbers as token characters and whitespace/punctuation as separators: [SQLite FTS3/4 tokenizer documentation](https://www.sqlite.org/fts3.html).

FTS4 is the conservative platform-backed choice. Do not bundle a second SQLite implementation solely to obtain FTS5.

A reproducible Robolectric test pinned to SDK 26 creates an actual FTS4 virtual table using `unicode61`, inserts normalized Persian data, and executes MATCH queries. It is a compatibility prototype, not a substitute for later physical-device validation on vendor SQLite builds (Stage 6D).

## 2. Index shape

Use one FTS row per verse in a contentful FTS4 table named `verse_search`.

| FTS field | Source | Indexed | Purpose |
|---|---|---:|---|
| `rowid` | `verses.id` | No | Stable link to the source verse |
| `verse_text` | `verses.normalized_text` | Yes | Main full-text body |
| `poem_title` | `poems.normalized_title` | Yes | Find poems by title |

The FTS table's `rowid` is the verse's existing primary key. Result metadata and filters are resolved through ordinary joins:

`verse_search.rowid -> verses.id -> poems.id -> collections.id -> poets.id`

Poet and collection IDs are relational filter keys, not searchable text; do not tokenize numeric IDs. Poet and collection names can be added to the indexed document only if a measured product requirement justifies the extra duplication and synchronization complexity.

Do not index `poems.excerpt` in the first iteration. It is optional and often overlaps the opening verse; indexing it would duplicate terms and distort ranking. Reconsider only with representative search-quality and storage measurements.

A title is repeated for each verse belonging to that poem. This keeps each match anchored to an exact verse and allows the reader to open the matching location. A title-only match may therefore produce multiple verse rows; Stage 5A.3 must collapse/rank those rows deterministically at poem level.

## 3. Persian normalization contract

Keep `PersianTextNormalizer` as the single source of truth for both indexed text and user queries. Index only its output; never replace display/source text.

Existing normalization behavior already covers:

- Unicode NFC.
- Arabic/Persian Yeh and Kaf variants.
- Arabic diacritics and Tatweel removal.
- ZWNJ (half-space) mapped to a regular space and whitespace collapsed.
- ZWJ and directional/format controls stripped.
- Persian and Arabic-Indic digits mapped to ASCII digits.
- Case folding for Latin text.

The FTS tokenizer then handles token boundaries: Unicode letters/numbers remain tokens, while punctuation and whitespace delimit tokens. Normalize query text before building a MATCH expression. Stage 5A.3 must quote/escape user terms safely; never concatenate raw user input into an FTS expression.

Do not promise arbitrary substring search. FTS token and prefix semantics are different from substring matching; prefix-index sizes and minimum query length belong to Stage 5A.3 and must be selected with tests and measurements.

## 4. Synchronization strategy

Use SQLite triggers so the index stays consistent regardless of whether a write originates from the repository, a DAO, or a foreign-key cascade.

Required triggers:

1. Verse insert: insert a FTS row with `rowid = NEW.id`, `verse_text = NEW.normalized_text`, and the parent poem's `normalized_title`.
2. Verse delete: delete the FTS row with `rowid = OLD.id`.
3. Verse update of `normalized_text` or `poem_id`: remove the old row and insert the updated row.
4. Poem update of `normalized_title`: replace all FTS rows belonging to its verses with the new title and existing normalized verse text.

The current repository updates an existing poem's title and then deletes/reinserts all of its verses in the same transaction during Ganjoor re-import. The triggers above cover both that path and direct DAO writes. Existing poet/collection/poem foreign keys use `ON DELETE CASCADE`; verse-delete triggers must consequently clean the index when a parent is deleted.

The FTS table and triggers must be changed in the same SQLite transaction as the source rows. Do not maintain the index only from `LibraryRepositoryImpl`, because that leaves alternate DAO and cascade paths vulnerable to stale rows.

## 5. Room 2 -> 3 migration plan (implementation is Issue #4)

The next issue will:

1. Add a Room FTS4 entity with `rowid` mapped to the verse ID, `verse_text`, and `poem_title`.
2. Add non-destructive `MIGRATION_2_3`: create the FTS4 table, backfill it by joining existing `verses` and `poems`, then install synchronization triggers.
3. Preserve all existing source tables, IDs, text, download tasks, and foreign keys.
4. Export and commit schema `3.json`.
5. Add MigrationTestHelper coverage proving v2 poetry and download data survive, existing verses are searchable immediately after migration, and insert/update/delete/re-import/cascade operations keep the index consistent.
6. Add a transactional repair/rebuild operation that clears and repopulates the contentful FTS table from the authoritative `verses` and `poems` tables.

No `fallbackToDestructiveMigration`; no production schema or database version change in this decision issue.

## 6. Prototype and validation

Run:

```bash
./gradlew :app:testDebugUnitTest --tests '*PersianFts4CompatibilityTest'
```

The test runs with Robolectric SDK 26 and verifies:

- FTS4 virtual table creation with `unicode61`.
- Persian word matching after normalization.
- ZWNJ equivalence to ordinary whitespace.
- Arabic Yeh/Kaf variants, diacritics, punctuation, ZWJ and Persian digits through the existing normalizer.
- Phrase matching across normalized token boundaries.

The full PR gate remains the repository's CI: Debug build, all unit/Robolectric tests, Android Lint, and the configured emulator instrumentation job.

## 7. Explicitly deferred

- Production Room entity, database version bump, migration, triggers and schema JSON: Issue #4.
- Search API, safe MATCH expression construction, prefix policy, ranking, snippets, filters and pagination: Issue #5.
- Search screen and navigation: Issue #6.
- Physical-device/vendor SQLite matrix: Issue #13.
