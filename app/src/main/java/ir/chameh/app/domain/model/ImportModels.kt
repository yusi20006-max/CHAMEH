package ir.chameh.app.domain.model

/**
 * Lightweight, dataset-agnostic import contracts prepared for upcoming offline import stages
 * (e.g., selective Ganjoor poet downloads). All writes through these bundles execute inside
 * a single atomic database transaction with rollback on error.
 */
data class PoetImportBundle(
  val slug: String,
  val name: String,
  val sourceType: String? = null,
  val sourceId: String? = null,
  val description: String? = null,
  val birthYear: Int? = null,
  val deathYear: Int? = null,
  val imageUrl: String? = null,
  val sortOrder: Int = 0,
  val collections: List<CollectionImportBundle> = emptyList(),
)

data class CollectionImportBundle(
  val slug: String,
  val title: String,
  val sourceType: String? = null,
  val sourceId: String? = null,
  val description: String? = null,
  val sortOrder: Int = 0,
  val poems: List<PoemImportBundle> = emptyList(),
)

data class PoemImportBundle(
  val slug: String,
  val title: String,
  val sourceType: String? = null,
  val sourceId: String? = null,
  val poemType: String? = null,
  val excerpt: String? = null,
  val sortOrder: Int = 0,
  val verses: List<VerseImportInput> = emptyList(),
)

data class VerseImportInput(
  val position: Int,
  val text: String,
  val firstHemistich: String? = null,
  val secondHemistich: String? = null,
)

data class ImportProgress(
  val processedCollections: Int,
  val totalCollections: Int,
  val processedPoems: Int,
  val totalPoems: Int,
)

data class ImportResult(
  val poetId: Long,
  val collectionsImported: Int,
  val poemsImported: Int,
  val versesImported: Int,
)
