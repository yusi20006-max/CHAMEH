package ir.chameh.app.data.remote

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

/**
 * DTO models strictly mirroring `ganjoor/GanjoorService` public REST responses (`api.ganjoor.net`).
 * Optional fields default cleanly so upstream optional omissions never break deserialization.
 */
@JsonClass(generateAdapter = true)
data class GanjoorPoetDto(
  @param:Json(name = "id") val id: Int? = null,
  @param:Json(name = "name") val name: String? = null,
  @param:Json(name = "description") val description: String? = null,
  @param:Json(name = "fullUrl") val fullUrl: String? = null,
  @param:Json(name = "rootCatId") val rootCatId: Int? = null,
  @param:Json(name = "nickname") val nickname: String? = null,
  @param:Json(name = "published") val published: Boolean? = null,
  @param:Json(name = "imageUrl") val imageUrl: String? = null,
  @param:Json(name = "birthYearInLHijri") val birthYearInLHijri: Int? = null,
  @param:Json(name = "validBirthDate") val validBirthDate: Boolean? = null,
  @param:Json(name = "deathYearInLHijri") val deathYearInLHijri: Int? = null,
  @param:Json(name = "validDeathDate") val validDeathDate: Boolean? = null,
  @param:Json(name = "pinOrder") val pinOrder: Int? = null,
  @param:Json(name = "birthPlace") val birthPlace: String? = null,
  @param:Json(name = "deathPlace") val deathPlace: String? = null,
)

@JsonClass(generateAdapter = true)
data class GanjoorPoetCompleteDto(
  @param:Json(name = "poet") val poet: GanjoorPoetDto? = null,
  @param:Json(name = "cat") val cat: GanjoorCatDto? = null,
)

/**
 * Supports both `{ "poet": ..., "cat": { ... } }` (GanjoorService `GanjoorPoetCompleteViewModel`)
 * and unwrapped category payloads (`{ "id": ..., "children": ..., "poems": ... }`).
 */
@JsonClass(generateAdapter = true)
data class GanjoorCatResponseDto(
  @param:Json(name = "poet") val poet: GanjoorPoetDto? = null,
  @param:Json(name = "cat") val cat: GanjoorCatDto? = null,
  @param:Json(name = "id") val id: Int? = null,
  @param:Json(name = "title") val title: String? = null,
  @param:Json(name = "urlSlug") val urlSlug: String? = null,
  @param:Json(name = "fullUrl") val fullUrl: String? = null,
  @param:Json(name = "description") val description: String? = null,
  @param:Json(name = "catType") val catType: Int? = null,
  @param:Json(name = "children") val children: List<GanjoorCatDto>? = null,
  @param:Json(name = "poems") val poems: List<GanjoorPoemSummaryDto>? = null,
) {
  fun unwrapCategory(): GanjoorCatDto? {
    if (cat != null) return cat
    if (id == null && title == null && children == null && poems == null) return null
    return GanjoorCatDto(
      id = id,
      title = title,
      urlSlug = urlSlug,
      fullUrl = fullUrl,
      description = description,
      catType = catType,
      children = children,
      poems = poems,
    )
  }
}

@JsonClass(generateAdapter = true)
data class GanjoorCatDto(
  @param:Json(name = "id") val id: Int? = null,
  @param:Json(name = "title") val title: String? = null,
  @param:Json(name = "urlSlug") val urlSlug: String? = null,
  @param:Json(name = "fullUrl") val fullUrl: String? = null,
  @param:Json(name = "description") val description: String? = null,
  @param:Json(name = "catType") val catType: Int? = null,
  @param:Json(name = "children") val children: List<GanjoorCatDto>? = null,
  @param:Json(name = "poems") val poems: List<GanjoorPoemSummaryDto>? = null,
)

@JsonClass(generateAdapter = true)
data class GanjoorPoemSummaryDto(
  @param:Json(name = "id") val id: Int? = null,
  @param:Json(name = "title") val title: String? = null,
  @param:Json(name = "urlSlug") val urlSlug: String? = null,
  @param:Json(name = "fullUrl") val fullUrl: String? = null,
  @param:Json(name = "excerpt") val excerpt: String? = null,
)

@JsonClass(generateAdapter = true)
data class GanjoorPoemCompleteDto(
  @param:Json(name = "id") val id: Int? = null,
  @param:Json(name = "title") val title: String? = null,
  @param:Json(name = "fullTitle") val fullTitle: String? = null,
  @param:Json(name = "urlSlug") val urlSlug: String? = null,
  @param:Json(name = "fullUrl") val fullUrl: String? = null,
  @param:Json(name = "excerpt") val excerpt: String? = null,
  @param:Json(name = "plainText") val plainText: String? = null,
  @param:Json(name = "verses") val verses: List<GanjoorVerseDto>? = null,
)

@JsonClass(generateAdapter = true)
data class GanjoorVerseDto(
  @param:Json(name = "id") val id: Int? = null,
  @param:Json(name = "vOrder") val vOrder: Int? = null,
  @param:Json(name = "versePosition") val versePosition: Int? = null,
  @param:Json(name = "position") val position: Int? = null,
  @param:Json(name = "coupletIndex") val coupletIndex: Int? = null,
  @param:Json(name = "sectionIndex1") val sectionIndex1: Int? = null,
  @param:Json(name = "sectionIndex2") val sectionIndex2: Int? = null,
  @param:Json(name = "text") val text: String? = null,
)

/**
 * VersePosition values defined in `ganjoor/GanjoorService` (`RMuseum.Models.Ganjoor.VersePosition`).
 */
object GanjoorVersePosition {
  const val PARAGRAPH = -1
  const val RIGHT = 0
  const val LEFT = 1
  const val CENTERED_VERSE_1 = 2
  const val CENTERED_VERSE_2 = 3
  const val SINGLE = 4
  const val COMMENT = 5
}
