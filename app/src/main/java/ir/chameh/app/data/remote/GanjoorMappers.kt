package ir.chameh.app.data.remote

import ir.chameh.app.domain.model.GanjoorSourceMetadata
import ir.chameh.app.domain.model.RemoteCategorySummary
import ir.chameh.app.domain.model.RemoteCategoryTree
import ir.chameh.app.domain.model.RemoteCollectionNode
import ir.chameh.app.domain.model.RemoteError
import ir.chameh.app.domain.model.RemotePoemDetail
import ir.chameh.app.domain.model.RemotePoemSummary
import ir.chameh.app.domain.model.RemotePoetDetail
import ir.chameh.app.domain.model.RemotePoetSummary
import ir.chameh.app.domain.model.RemoteVerse
import ir.chameh.app.domain.model.VerseImportInput
import java.net.URI

/**
 * Pure, strictly validated mappers between Ganjoor API DTOs, remote domain models,
 * and local import inputs. Preserves original Persian text (including ZWNJ/ZWJ).
 */
object GanjoorMappers {

  fun mapPoetsList(dtos: List<GanjoorPoetDto>): List<RemotePoetSummary> {
    return dtos
      .asSequence()
      .filter { it.published != false }
      .mapIndexedNotNull { index, dto ->
        val id = dto.id ?: return@mapIndexedNotNull null
        val name = dto.name?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapIndexedNotNull null
        val rootCatId = dto.rootCatId ?: return@mapIndexedNotNull null
        if (id <= 0 || rootCatId <= 0) return@mapIndexedNotNull null
        dto.toSummary(fallbackOrder = index)
      }
      .toList()
  }

  fun GanjoorPoetDto.toSummary(fallbackOrder: Int = 0): RemotePoetSummary {
    val validId = id?.takeIf { it > 0 }
      ?: throw RemoteError.MalformedPayload("شناسهٔ شاعر گنجور معتبر نیست.")
    val validName = name?.trim()?.takeIf { it.isNotEmpty() }
      ?: throw RemoteError.MalformedPayload("نام شاعر در پاسخ گنجور خالی است.")
    val validRootCatId = rootCatId?.takeIf { it > 0 }
      ?: throw RemoteError.MalformedPayload("شناسهٔ دستهٔ ریشهٔ شاعر معتبر نیست.")

    val resolvedBirthYear =
      if (validBirthDate != false && birthYearInLHijri != null && birthYearInLHijri > 0) {
        birthYearInLHijri
      } else {
        null
      }
    val resolvedDeathYear =
      if (validDeathDate != false && deathYearInLHijri != null && deathYearInLHijri > 0) {
        deathYearInLHijri
      } else {
        null
      }

    return RemotePoetSummary(
      ganjoorId = validId,
      name = validName,
      nickname = nickname.cleanOptional(),
      description = description.cleanOptional(),
      fullUrl = fullUrl.cleanOptional(),
      rootCatId = validRootCatId,
      imageUrl = resolveImageUrl(imageUrl),
      birthYearInLHijri = resolvedBirthYear,
      deathYearInLHijri = resolvedDeathYear,
      birthPlace = birthPlace.cleanOptional(),
      deathPlace = deathPlace.cleanOptional(),
      sortOrder = pinOrder?.takeIf { it >= 0 } ?: fallbackOrder,
    )
  }

  fun GanjoorPoetCompleteDto.toPoetDetail(): RemotePoetDetail {
    val poetSummary = poet?.toSummary()
      ?: throw RemoteError.MalformedPayload("اطلاعات شاعر در پاسخ گنجور وجود ندارد.")
    val rootCat = cat
      ?: throw RemoteError.MalformedPayload("ساختار آثار شاعر در پاسخ گنجور وجود ندارد.")
    val rootCatId = rootCat.id?.takeIf { it > 0 } ?: poetSummary.rootCatId

    val collections = mutableListOf<RemoteCollectionNode>()
    val childCats = rootCat.children.orEmpty()
    childCats.forEachIndexed { index, child ->
      val childId = child.id ?: return@forEachIndexed
      if (childId <= 0) return@forEachIndexed
      val title = child.title?.trim()?.takeIf { it.isNotEmpty() } ?: return@forEachIndexed
      collections +=
        RemoteCollectionNode(
          ganjoorCatId = childId,
          title = title,
          urlSlug = buildSafeSlug(child.urlSlug, child.fullUrl, "ganjoor-cat-$childId"),
          fullUrl = child.fullUrl.cleanOptional(),
          description = child.description.cleanOptional(),
          sortOrder = index,
          isDirectRootPoems = false,
          directPoemCountHint = null,
        )
    }

    val directRootPoems = rootCat.poems.orEmpty().filter { (it.id ?: 0) > 0 }
    if (directRootPoems.isNotEmpty() || collections.isEmpty()) {
      val rootTitle = rootCat.title?.trim()?.takeIf { it.isNotEmpty() } ?: "مجموعهٔ اشعار"
      collections +=
        RemoteCollectionNode(
          ganjoorCatId = rootCatId,
          title = rootTitle,
          urlSlug = buildSafeSlug(rootCat.urlSlug, rootCat.fullUrl, "ganjoor-cat-$rootCatId"),
          fullUrl = rootCat.fullUrl.cleanOptional(),
          description = rootCat.description.cleanOptional(),
          sortOrder = collections.size,
          isDirectRootPoems = true,
          directPoemCountHint = if (directRootPoems.isNotEmpty()) directRootPoems.size else null,
        )
    }

    return RemotePoetDetail(
      poet = poetSummary,
      collections = collections,
    )
  }

  fun GanjoorCatResponseDto.toCategoryTree(): RemoteCategoryTree {
    val catDto = unwrapCategory()
      ?: throw RemoteError.MalformedPayload("ساختار مجموعهٔ گنجور در پاسخ سرور یافت نشد.")
    val validId = catDto.id?.takeIf { it > 0 }
      ?: throw RemoteError.MalformedPayload("شناسهٔ مجموعهٔ گنجور معتبر نیست.")
    val validTitle = catDto.title?.trim()?.takeIf { it.isNotEmpty() }
      ?: throw RemoteError.MalformedPayload("عنوان مجموعهٔ گنجور خالی است.")

    val children =
      catDto.children.orEmpty().mapNotNull { child ->
        val childId = child.id?.takeIf { it > 0 } ?: return@mapNotNull null
        val childTitle = child.title?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
        RemoteCategorySummary(
          ganjoorCatId = childId,
          title = childTitle,
          urlSlug = buildSafeSlug(child.urlSlug, child.fullUrl, "ganjoor-cat-$childId"),
          fullUrl = child.fullUrl.cleanOptional(),
          description = child.description.cleanOptional(),
        )
      }

    val poems =
      catDto.poems.orEmpty().mapNotNull { poem ->
        val poemId = poem.id?.takeIf { it > 0 } ?: return@mapNotNull null
        val poemTitle = poem.title?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
        RemotePoemSummary(
          ganjoorId = poemId,
          title = poemTitle,
          urlSlug = buildSafeSlug(poem.urlSlug, poem.fullUrl, "ganjoor-poem-$poemId"),
          fullUrl = poem.fullUrl.cleanOptional(),
          excerpt = poem.excerpt.cleanOptional(),
        )
      }

    return RemoteCategoryTree(
      ganjoorCatId = validId,
      title = validTitle,
      urlSlug = buildSafeSlug(catDto.urlSlug, catDto.fullUrl, "ganjoor-cat-$validId"),
      fullUrl = catDto.fullUrl.cleanOptional(),
      description = catDto.description.cleanOptional(),
      children = children,
      poems = poems,
    )
  }

  fun GanjoorPoemCompleteDto.toPoemDetail(): RemotePoemDetail {
    val validId = id?.takeIf { it > 0 }
      ?: throw RemoteError.MalformedPayload("شناسهٔ شعر گنجور معتبر نیست.")
    val validTitle = title?.trim()?.takeIf { it.isNotEmpty() }
      ?: throw RemoteError.MalformedPayload("عنوان شعر گنجور خالی است.")

    val sortedVerses =
      verses
        .orEmpty()
        .mapIndexedNotNull { index, dto ->
          val verseText = dto.text?.takeIf { it.isNotBlank() } ?: return@mapIndexedNotNull null
          val order = dto.vOrder ?: index
          if (order < 0) return@mapIndexedNotNull null
          val position = dto.versePosition ?: dto.position ?: GanjoorVersePosition.SINGLE
          RemoteVerse(
            vOrder = order,
            versePosition = position,
            coupletIndex = dto.coupletIndex,
            text = verseText,
          )
        }
        .sortedBy { it.vOrder }

    val fallbackExcerpt =
      excerpt.cleanOptional()
        ?: sortedVerses.firstOrNull()?.text?.trim()?.takeIf { it.isNotEmpty() }
        ?: plainText
          ?.lineSequence()
          ?.firstOrNull { it.isNotBlank() }
          ?.trim()

    return RemotePoemDetail(
      ganjoorId = validId,
      title = validTitle,
      urlSlug = buildSafeSlug(urlSlug, fullUrl, "ganjoor-poem-$validId"),
      fullUrl = fullUrl.cleanOptional(),
      excerpt = fallbackExcerpt,
      verses = sortedVerses,
    )
  }

  /**
   * Pairs Ganjoor hemistichs (`Right=0` + `Left=1`, or `CenteredVerse1=2` + `CenteredVerse2=3`)
   * into classical two-hemistich [VerseImportInput] items while leaving `Single`, `Paragraph`,
   * and unpaired free-form lines as single-line verses without forced splitting.
   *
   * Original Persian text (including ZWNJ/ZWJ and internal punctuation) is preserved intact.
   */
  fun mapVersesToImportInputs(verses: List<RemoteVerse>): List<VerseImportInput> {
    if (verses.isEmpty()) return emptyList()
    val ordered = verses.sortedBy { it.vOrder }
    val output = ArrayList<VerseImportInput>(ordered.size)
    var index = 0
    var position = 0

    while (index < ordered.size) {
      val current = ordered[index]
      val next = ordered.getOrNull(index + 1)

      val isRightLeftPair =
        next != null &&
          current.versePosition == GanjoorVersePosition.RIGHT &&
          next.versePosition == GanjoorVersePosition.LEFT &&
          areCoupletCompatible(current.coupletIndex, next.coupletIndex)

      val isCenteredPair =
        next != null &&
          current.versePosition == GanjoorVersePosition.CENTERED_VERSE_1 &&
          next.versePosition == GanjoorVersePosition.CENTERED_VERSE_2 &&
          areCoupletCompatible(current.coupletIndex, next.coupletIndex)

      if (isRightLeftPair || isCenteredPair) {
        val pairedNext = checkNotNull(next)
        val first = current.text.trim()
        val second = pairedNext.text.trim()
        output +=
          VerseImportInput(
            position = position++,
            text = "$first / $second",
            firstHemistich = first,
            secondHemistich = second,
          )
        index += 2
      } else {
        output +=
          VerseImportInput(
            position = position++,
            text = current.text.trim(),
            firstHemistich = null,
            secondHemistich = null,
          )
        index += 1
      }
    }

    return output
  }

  fun buildSafeSlug(
    urlSlug: String?,
    fullUrl: String?,
    fallback: String,
  ): String {
    val fromSlug = urlSlug?.trim()?.trim('/')?.takeIf { it.isNotEmpty() && !it.contains("..") }
    if (fromSlug != null) return fromSlug
    val fromUrl =
      fullUrl
        ?.trim()
        ?.trim('/')
        ?.replace('/', '-')
        ?.takeIf { it.isNotEmpty() && !it.contains("..") }
    return fromUrl ?: fallback
  }

  fun resolveImageUrl(rawUrl: String?): String? {
    val trimmed = rawUrl?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    if (trimmed.contains("..")) return null
    return if (trimmed.startsWith("/")) {
      GanjoorSourceMetadata.BASE_URL.trimEnd('/') + trimmed
    } else {
      try {
        val uri = URI(trimmed)
        val scheme = uri.scheme?.lowercase()
        if ((scheme == "https" || scheme == "http") && !uri.host.isNullOrBlank()) {
          trimmed
        } else {
          null
        }
      } catch (_: Exception) {
        null
      }
    }
  }

  private fun areCoupletCompatible(firstIndex: Int?, secondIndex: Int?): Boolean {
    return (firstIndex == null && secondIndex == null) ||
      (firstIndex != null && secondIndex != null && firstIndex == secondIndex)
  }

  private fun String?.cleanOptional(): String? = this?.trim()?.takeIf { it.isNotEmpty() }
}
