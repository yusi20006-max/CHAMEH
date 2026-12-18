package ir.chameh.app.domain.search

import ir.chameh.app.domain.text.PersianTextNormalizer

/**
 * Builds a conservative FTS4 expression from untrusted user input.
 *
 * Every token is normalized and reduced to Unicode letters/digits before being emitted.
 * FTS4 requires an unquoted token followed by * for true token-prefix matching; quoting it
 * as a phrase ("token"*) disables the expected prefix behavior on Android's SQLite.
 * Since tokenRegex is a strict whitelist, user punctuation and FTS operators never reach SQL.
 */
object PersianSearchQueryBuilder {
  private val tokenRegex = Regex("[\\p{L}\\p{N}]+")
  private const val MIN_TOKEN_LENGTH = 2

  fun terms(query: String?): List<String> {
    val normalized = PersianTextNormalizer.normalizeQuery(query)
    if (normalized.isBlank()) return emptyList()
    return tokenRegex.findAll(normalized)
      .map { it.value }
      .filter { it.length >= MIN_TOKEN_LENGTH }
      .distinct()
      .toList()
  }

  fun build(query: String?): String? {
    val tokens = terms(query)
    if (tokens.isEmpty()) return null
    // Space means implicit AND in FTS4 standard query syntax. The keyword "AND" is only an
    // operator with the enhanced syntax, which Android's SQLite build does not enable, where it is
    // searched as a literal word and multi-word queries find nothing.
    return tokens.joinToString(" ") { token -> "$token*" }
  }

  fun normalizedPhrase(query: String?): String =
    PersianTextNormalizer.normalizeQuery(query)
      .replace(Regex("[^\\p{L}\\p{N}\\s]"), " ")
      .replace(Regex("\\s+"), " ")
      .trim()
}
