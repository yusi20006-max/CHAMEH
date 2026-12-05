package ir.chameh.app.domain.search

import ir.chameh.app.domain.text.PersianTextNormalizer

/** Original-text snippet generation. Highlight offsets always refer to the returned snippet. */
object PersianSearchSnippetBuilder {
  private val wordRegex = Regex("[\\p{L}\\p{N}]+")

  data class Snippet(
    val text: String,
    val highlightStart: Int?,
    val highlightEnd: Int?,
  )

  fun build(originalText: String, query: String?, contextChars: Int = 52): Snippet {
    if (originalText.isEmpty()) return Snippet("", null, null)
    val terms = PersianSearchQueryBuilder.terms(query)
    if (terms.isEmpty()) return Snippet(trimToWindow(originalText, contextChars), null, null)

    val match = wordRegex.findAll(originalText).firstOrNull { range ->
      val normalizedWord = PersianTextNormalizer.normalize(range.value)
      terms.any { term -> normalizedWord.contains(term) || term.contains(normalizedWord) }
    }

    if (match == null) return Snippet(trimToWindow(originalText, contextChars), null, null)

    var start = (match.range.first - contextChars).coerceAtLeast(0)
    if (start > 0) {
      val boundary = originalText.indexOf(' ', start)
      if (boundary in start until match.range.first) start = boundary + 1
    }
    var endExclusive = (match.range.last + 1 + contextChars).coerceAtMost(originalText.length)
    if (endExclusive < originalText.length) {
      val boundary = originalText.lastIndexOf(' ', endExclusive)
      if (boundary > match.range.last) endExclusive = boundary
    }

    val prefix = if (start > 0) "…" else ""
    val suffix = if (endExclusive < originalText.length) "…" else ""
    val snippetText = prefix + originalText.substring(start, endExclusive) + suffix
    val highlightStart = prefix.length + match.range.first - start
    val highlightEnd = prefix.length + match.range.last + 1 - start
    return Snippet(snippetText, highlightStart, highlightEnd)
  }

  private fun trimToWindow(text: String, contextChars: Int): String =
    if (text.length <= contextChars * 2) text else text.take(contextChars * 2) + "…"
}
