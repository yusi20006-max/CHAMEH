package ir.chameh.app.domain.search

import ir.chameh.app.domain.text.PersianTextNormalizer

/**
 * Builds a conservative FTS4 expression from untrusted user input.
 *
 * Tokens are normalized before they reach SQLite, quoted, and joined with AND.
 * A trailing FTS prefix operator enables partial last-word and full-word matching.
 * Punctuation is never interpreted as FTS syntax.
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
    return tokens.joinToString(" AND ") { token -> "\"$token\"*" }
  }

  fun normalizedPhrase(query: String?): String =
    PersianTextNormalizer.normalizeQuery(query)
      .replace(Regex("[^\\p{L}\\p{N}\\s]"), " ")
      .replace(Regex("\\s+"), " ")
      .trim()
}
