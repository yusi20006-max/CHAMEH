package ir.chameh.app.domain.text

import java.text.Normalizer

/**
 * Deterministic, pure-Kotlin Persian text normalizer for search, indexing, and matching.
 *
 * CRITICAL INVARIANT:
 * Original poetic text (`Poet.name`, `Collection.title`, `Poem.title`, `Verse.text`,
 * `Verse.firstHemistich`, `Verse.secondHemistich`) must NEVER be destructively overwritten
 * with normalized output. Normalized strings are stored in separate `normalized*` fields
 * strictly for indexing, comparison, and search queries.
 *
 * Normalization pipeline (applied in strict order):
 * 1. Unicode NFC canonical composition so decomposed combining sequences become consistent.
 * 2. Strip invisible bidirectional/format controls (BOM, LRM/RLM, isolates, soft hyphen).
 * 3. Strip Arabic/Persian diacritics (Tashkil/Aerab: Fatha, Damma, Kasra, Shadda, Sukun,
 *    Tanwin, Superscript Alef, Quranic annotations, and Hamza above Heh when combining).
 * 4. Strip Arabic Tatweel / Kashida (`ـ`, U+0640).
 * 5. Unify Arabic/Persian character variants:
 *    - `ي` (U+064A), `ى` (U+0649), `ۍ`, `ێ` -> `ی` (U+06CC)
 *    - `ك` (U+0643), `ڪ`, `ګ` -> `ک` (U+06A9)
 *    - `ۀ` (U+06C0), `ة` (U+0629), `ە` (U+06D5) -> `ه` (U+0647)
 *    - `أ` (U+0623), `إ` (U+0625), `ٱ` (U+0671) -> `ا` (U+0627)
 *    - `ؤ` (U+0624) -> `و` (U+0648)
 *    - Persian (`۰-۹`) and Arabic-Indic (`٠-٩`) digits -> ASCII `0-9` for uniform numeric matching.
 * 6. Half-space (ZWNJ / نیم‌فاصله, U+200C) policy:
 *    - Converted to a single space `' '` along with all Unicode whitespace characters, then
 *      consecutive spaces are collapsed and leading/trailing spaces are trimmed.
 *    - Rationale: Persian users routinely type `"می روم"` (regular space) when searching for
 *      `"می‌روم"` (ZWNJ) or `"کتابخانه"` / `"کتاب‌خانه"`. Mapping ZWNJ to space in normalized
 *      fields ensures standard search queries match reliably regardless of keyboard half-space
 *      usage, while preserving exact ZWNJ typography in the original display text.
 *    - Zero-Width Joiner (ZWJ, U+200D) is stripped rather than converted to a space because
 *      it is an intra-word ligature/joining hint and must never split a word in two.
 */
object PersianTextNormalizer {

  private const val PERSIAN_YEH = '\u06CC'
  private const val PERSIAN_KAF = '\u06A9'
  private const val PERSIAN_HEH = '\u0647'
  private const val PERSIAN_ALEF = '\u0627'
  private const val PERSIAN_WAW = '\u0648'
  private const val TATWEEL = '\u0640'
  private const val ZWNJ = '\u200C'

  fun normalize(input: String?): String {
    if (input.isNullOrBlank()) return ""

    val nfc = Normalizer.normalize(input, Normalizer.Form.NFC)
    val builder = StringBuilder(nfc.length)
    var previousWasSpace = true

    for (ch in nfc) {
      if (isIgnorableFormatChar(ch) || isArabicDiacritic(ch) || ch == TATWEEL) {
        continue
      }

      if (ch == ZWNJ || isWhitespaceChar(ch)) {
        if (!previousWasSpace) {
          builder.append(' ')
          previousWasSpace = true
        }
        continue
      }

      val mapped = mapCharacter(ch)
      builder.append(mapped)
      previousWasSpace = false
    }

    // Trim any single trailing space.
    if (builder.isNotEmpty() && builder[builder.length - 1] == ' ') {
      builder.setLength(builder.length - 1)
    }

    return builder.toString()
  }

  fun normalizePoetName(name: String?): String = normalize(name)

  fun normalizeTitle(title: String?): String = normalize(title)

  fun normalizeVerseText(text: String?): String = normalize(text)

  fun normalizeQuery(query: String?): String = normalize(query)

  private fun mapCharacter(ch: Char): Char =
    when (ch) {
      // Arabic / regional Yeh variants -> Persian Yeh
      '\u064A', '\u0649', '\u06CD', '\u06CE' -> PERSIAN_YEH
      // Arabic / regional Kaf variants -> Persian Kaf
      '\u0643', '\u06AA', '\u06AB' -> PERSIAN_KAF
      // Heh with Yeh above / Teh Marbuta / Kurdish Ae -> Persian Heh
      '\u06C0', '\u0629', '\u06D5' -> PERSIAN_HEH
      // Alef variants (preserving Alef Madda 'آ' as distinct Persian letter)
      '\u0623', '\u0625', '\u0671' -> PERSIAN_ALEF
      // Waw with Hamza above -> Waw
      '\u0624' -> PERSIAN_WAW
      // Persian digits -> ASCII 0..9
      in '\u06F0'..'\u06F9' -> ('0'.code + (ch.code - '\u06F0'.code)).toChar()
      // Arabic-Indic digits -> ASCII 0..9
      in '\u0660'..'\u0669' -> ('0'.code + (ch.code - '\u0660'.code)).toChar()
      else -> ch.lowercaseChar()
    }

  private fun isArabicDiacritic(ch: Char): Boolean {
    val code = ch.code
    return (code in 0x0610..0x061A) ||
      (code in 0x064B..0x065F) ||
      code == 0x0670 ||
      (code in 0x06D6..0x06ED)
  }

  private fun isIgnorableFormatChar(ch: Char): Boolean {
    val code = ch.code
    return code == 0xFEFF ||
      code == 0x00AD ||
      code == 0x200D ||
      code == 0x200E ||
      code == 0x200F ||
      (code in 0x202A..0x202E) ||
      (code in 0x2066..0x2069)
  }

  private fun isWhitespaceChar(ch: Char): Boolean =
    Character.isWhitespace(ch) || Character.isSpaceChar(ch)
}
