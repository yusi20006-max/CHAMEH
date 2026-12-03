package ir.chameh.app.domain.model

/**
 * Attribution and canonical endpoint metadata for the public Ganjoor library service.
 */
object GanjoorSourceMetadata {
  const val SOURCE_TYPE = "ganjoor"
  const val BASE_URL = "https://api.ganjoor.net/"
  const val WEB_URL = "https://ganjoor.net"
  const val SOURCE_NAME_FA = "گنجور"
  const val ATTRIBUTION_FA = "منبع محتوا: گنجور (ganjoor.net)"
}

/**
 * Verified remote poet item returned by the Ganjoor catalog endpoint.
 */
data class RemotePoetSummary(
  val ganjoorId: Int,
  val name: String,
  val nickname: String? = null,
  val description: String? = null,
  val fullUrl: String? = null,
  val rootCatId: Int,
  val imageUrl: String? = null,
  val birthYearInLHijri: Int? = null,
  val deathYearInLHijri: Int? = null,
  val birthPlace: String? = null,
  val deathPlace: String? = null,
  val sortOrder: Int = 0,
)

/**
 * Selectable top-level work / Divan / category belonging to a remote Ganjoor poet.
 */
data class RemoteCollectionNode(
  val ganjoorCatId: Int,
  val title: String,
  val urlSlug: String,
  val fullUrl: String? = null,
  val description: String? = null,
  val sortOrder: Int = 0,
  val isDirectRootPoems: Boolean = false,
  val directPoemCountHint: Int? = null,
)

/**
 * Verified remote poet profile along with its selectable collections.
 */
data class RemotePoetDetail(
  val poet: RemotePoetSummary,
  val collections: List<RemoteCollectionNode>,
)

/**
 * Verified remote category node returned by `/api/ganjoor/cat/{id}`.
 */
data class RemoteCategoryTree(
  val ganjoorCatId: Int,
  val title: String,
  val urlSlug: String,
  val fullUrl: String? = null,
  val description: String? = null,
  val children: List<RemoteCategorySummary>,
  val poems: List<RemotePoemSummary>,
)

data class RemoteCategorySummary(
  val ganjoorCatId: Int,
  val title: String,
  val urlSlug: String,
  val fullUrl: String? = null,
  val description: String? = null,
)

data class RemotePoemSummary(
  val ganjoorId: Int,
  val title: String,
  val urlSlug: String,
  val fullUrl: String? = null,
  val excerpt: String? = null,
)

data class RemotePoemDetail(
  val ganjoorId: Int,
  val title: String,
  val urlSlug: String,
  val fullUrl: String? = null,
  val excerpt: String? = null,
  val verses: List<RemoteVerse>,
)

data class RemoteVerse(
  val vOrder: Int,
  val versePosition: Int,
  val coupletIndex: Int? = null,
  val text: String,
)

/**
 * Typed domain errors mapped from network, HTTP, timeout, and payload validation failures.
 */
sealed class RemoteError(
  message: String,
  cause: Throwable? = null,
) : Exception(message, cause) {
  class Offline(
    message: String = "اتصال اینترنت در دسترس نیست.",
    cause: Throwable? = null,
  ) : RemoteError(message, cause)

  class Timeout(
    message: String = "پاسخ سرور گنجور بیش از حد طول کشید.",
    cause: Throwable? = null,
  ) : RemoteError(message, cause)

  class HttpError(
    val code: Int,
    message: String = "خطای سرور گنجور (کد $code)",
    cause: Throwable? = null,
  ) : RemoteError(message, cause)

  class MalformedPayload(
    message: String = "ساختار دادهٔ دریافت‌شده از گنجور معتبر نیست.",
    cause: Throwable? = null,
  ) : RemoteError(message, cause)

  class Unexpected(
    message: String = "خطای غیرمنتظره در ارتباط با گنجور.",
    cause: Throwable? = null,
  ) : RemoteError(message, cause)
}
