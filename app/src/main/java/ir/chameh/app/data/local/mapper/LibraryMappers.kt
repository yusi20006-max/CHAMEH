package ir.chameh.app.data.local.mapper

import ir.chameh.app.data.local.entity.CollectionEntity
import ir.chameh.app.data.local.entity.PoemEntity
import ir.chameh.app.data.local.entity.PoetEntity
import ir.chameh.app.data.local.entity.VerseEntity
import ir.chameh.app.domain.model.Collection
import ir.chameh.app.domain.model.Poem
import ir.chameh.app.domain.model.Poet
import ir.chameh.app.domain.model.Verse
import ir.chameh.app.domain.text.PersianTextNormalizer

internal fun String?.nullIfBlank(): String? = this?.trim()?.takeIf { it.isNotEmpty() }

internal fun PoetEntity.toDomain(): Poet =
  Poet(
    id = id,
    name = name,
    normalizedName = normalizedName,
    slug = slug,
    sourceType = sourceType,
    sourceId = sourceId,
    description = description,
    birthYear = birthYear,
    deathYear = deathYear,
    imageUrl = imageUrl,
    sortOrder = sortOrder,
    createdAt = createdAt,
    updatedAt = updatedAt,
  )

internal fun Poet.toEntity(nowMillis: Long): PoetEntity {
  val created = if (createdAt > 0L) createdAt else nowMillis
  val updated = if (updatedAt > 0L) updatedAt else nowMillis
  val normalized =
    normalizedName.ifBlank { PersianTextNormalizer.normalizePoetName(name) }
  return PoetEntity(
    id = id,
    name = name,
    normalizedName = normalized,
    slug = slug.trim(),
    sourceType = sourceType.nullIfBlank(),
    sourceId = sourceId.nullIfBlank(),
    description = description,
    birthYear = birthYear,
    deathYear = deathYear,
    imageUrl = imageUrl,
    sortOrder = sortOrder,
    createdAt = created,
    updatedAt = updated,
  )
}

internal fun CollectionEntity.toDomain(): Collection =
  Collection(
    id = id,
    poetId = poetId,
    title = title,
    normalizedTitle = normalizedTitle,
    description = description,
    sortOrder = sortOrder,
    slug = slug,
    sourceType = sourceType,
    sourceId = sourceId,
    createdAt = createdAt,
    updatedAt = updatedAt,
  )

internal fun Collection.toEntity(nowMillis: Long): CollectionEntity {
  val created = if (createdAt > 0L) createdAt else nowMillis
  val updated = if (updatedAt > 0L) updatedAt else nowMillis
  val normalized =
    normalizedTitle.ifBlank { PersianTextNormalizer.normalizeTitle(title) }
  return CollectionEntity(
    id = id,
    poetId = poetId,
    title = title,
    normalizedTitle = normalized,
    description = description,
    sortOrder = sortOrder,
    slug = slug.trim(),
    sourceType = sourceType.nullIfBlank(),
    sourceId = sourceId.nullIfBlank(),
    createdAt = created,
    updatedAt = updated,
  )
}

internal fun PoemEntity.toDomain(): Poem =
  Poem(
    id = id,
    collectionId = collectionId,
    title = title,
    normalizedTitle = normalizedTitle,
    poemType = poemType,
    excerpt = excerpt,
    sortOrder = sortOrder,
    slug = slug,
    sourceType = sourceType,
    sourceId = sourceId,
    createdAt = createdAt,
    updatedAt = updatedAt,
  )

internal fun Poem.toEntity(nowMillis: Long): PoemEntity {
  val created = if (createdAt > 0L) createdAt else nowMillis
  val updated = if (updatedAt > 0L) updatedAt else nowMillis
  val normalized =
    normalizedTitle.ifBlank { PersianTextNormalizer.normalizeTitle(title) }
  return PoemEntity(
    id = id,
    collectionId = collectionId,
    title = title,
    normalizedTitle = normalized,
    poemType = poemType,
    excerpt = excerpt,
    sortOrder = sortOrder,
    slug = slug.trim(),
    sourceType = sourceType.nullIfBlank(),
    sourceId = sourceId.nullIfBlank(),
    createdAt = created,
    updatedAt = updated,
  )
}

internal fun VerseEntity.toDomain(): Verse =
  Verse(
    id = id,
    poemId = poemId,
    position = position,
    text = text,
    normalizedText = normalizedText,
    firstHemistich = firstHemistich,
    secondHemistich = secondHemistich,
    createdAt = createdAt,
  )

internal fun Verse.toEntity(nowMillis: Long): VerseEntity {
  val created = if (createdAt > 0L) createdAt else nowMillis
  val normalized =
    normalizedText.ifBlank { PersianTextNormalizer.normalizeVerseText(text) }
  return VerseEntity(
    id = id,
    poemId = poemId,
    position = position,
    text = text,
    normalizedText = normalized,
    firstHemistich = firstHemistich,
    secondHemistich = secondHemistich,
    createdAt = created,
  )
}
