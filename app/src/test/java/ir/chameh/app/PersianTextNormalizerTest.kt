package ir.chameh.app

import ir.chameh.app.data.local.database.converters.DatabaseConverters
import ir.chameh.app.domain.text.PersianTextNormalizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class PersianTextNormalizerTest {

  @Test
  fun normalizesArabicYehVariantsToPersianYeh() {
    assertEquals("شیرازی", PersianTextNormalizer.normalize("شيرازي"))
    assertEquals("موسی", PersianTextNormalizer.normalize("موسى"))
    assertEquals(
      PersianTextNormalizer.normalize("حافظ شيرازي"),
      PersianTextNormalizer.normalize("حافظ شیرازی"),
    )
  }

  @Test
  fun normalizesArabicKafToPersianKaf() {
    assertEquals("کتابخانه", PersianTextNormalizer.normalize("كتابخانه"))
    assertEquals(
      PersianTextNormalizer.normalize("كليات سعدي"),
      PersianTextNormalizer.normalize("کلیات سعدی"),
    )
  }

  @Test
  fun removesArabicAndPersianDiacritics() {
    val withDiacritics = "شِعرِ فارْسیِ کُهَنٌ و زَلالً"
    assertEquals("شعر فارسی کهن و زلال", PersianTextNormalizer.normalize(withDiacritics))
  }

  @Test
  fun removesArabicKashidaTatweel() {
    assertEquals("غزلیات", PersianTextNormalizer.normalize("غـــزلـیـــات"))
  }

  @Test
  fun collapsesMultipleSpacesTabsNewlinesAndNbsp() {
    val messy = "  دیوان\u00A0\u00A0شمس\t\t  تبریزی\n  "
    assertEquals("دیوان شمس تبریزی", PersianTextNormalizer.normalize(messy))
  }

  @Test
  fun normalizesHalfSpaceZwnjConsistentlyWithRegularSpace() {
    val withZwnj = "می‌روم به کتاب‌خانه"
    val withSpace = "می روم به کتاب خانه"
    assertEquals("می روم به کتاب خانه", PersianTextNormalizer.normalize(withZwnj))
    assertEquals(
      PersianTextNormalizer.normalize(withZwnj),
      PersianTextNormalizer.normalize(withSpace),
    )
  }

  @Test
  fun stripsZeroWidthJoinerWithoutSplittingWord() {
    val withZwj = "ه\u200Dجری و س\u200Dخن"
    assertEquals("هجری و سخن", PersianTextNormalizer.normalize(withZwj))
  }

  @Test
  fun handlesUnicodeDecomposedCombiningCharacters() {
    // Decomposed Alef + combining Madda (U+0627 + U+0653) -> NFC composes to 'آ' (U+0622)
    val decomposedAlefMadda = "\u0627\u0653سمان"
    assertEquals("آسمان", PersianTextNormalizer.normalize(decomposedAlefMadda))

    // Alef Madda 'آ' stays distinct from plain Alef 'ا'
    assertNotEquals(
      PersianTextNormalizer.normalize("آرام"),
      PersianTextNormalizer.normalize("ارام"),
    )

    // Heh with Yeh above (U+06C0) and decomposed Heh + Hamza above (U+0647 + U+0654) -> 'ه'
    assertEquals("خانه", PersianTextNormalizer.normalize("خانهٔ"))
    assertEquals("خانه", PersianTextNormalizer.normalize("خانۀ"))
  }

  @Test
  fun normalizesPersianAndArabicIndicDigitsUniformly() {
    assertEquals("غزل 12", PersianTextNormalizer.normalize("غزل ۱۲"))
    assertEquals("غزل 12", PersianTextNormalizer.normalize("غزل ١٢"))
    assertEquals("غزل 12", PersianTextNormalizer.normalize("غزل 12"))
  }

  @Test
  fun handlesEmptyBlankAndNullInputsSafely() {
    assertEquals("", PersianTextNormalizer.normalize(null))
    assertEquals("", PersianTextNormalizer.normalize(""))
    assertEquals("", PersianTextNormalizer.normalize("   \t\n\u200C  "))
    assertEquals("", PersianTextNormalizer.normalizePoetName(null))
    assertEquals("", PersianTextNormalizer.normalizeTitle(""))
    assertEquals("", PersianTextNormalizer.normalizeVerseText("   "))
    assertEquals("", PersianTextNormalizer.normalizeQuery(null))
  }

  @Test
  fun matchesEquivalentPoetNamesAndTitlesAcrossVariants() {
    assertEquals(
      PersianTextNormalizer.normalizePoetName("سَعدي   شيرازي"),
      PersianTextNormalizer.normalizePoetName("سعدی شیرازی"),
    )
    assertEquals(
      PersianTextNormalizer.normalizeTitle("غزلِ شمارهٔ ۱"),
      PersianTextNormalizer.normalizeTitle("غزل شماره 1"),
    )
  }

  @Test
  fun preservesOriginalInputNonDestructively() {
    val originalVerse = "مصرعِ می‌آمد و نـمی‌رفت"
    val normalized = PersianTextNormalizer.normalizeVerseText(originalVerse)
    assertEquals("مصرعِ می‌آمد و نـمی‌رفت", originalVerse)
    assertEquals("مصرع می آمد و نمی رفت", normalized)
  }

  @Test
  fun databaseConvertersRoundTripStringLists() {
    val converters = DatabaseConverters()
    assertEquals(null, converters.fromStringList(null))
    assertEquals(null, converters.toStringList(null))
    assertEquals(emptyList<String>(), converters.toStringList(converters.fromStringList(emptyList())))

    val sample = listOf("غزل", "قصیده", "رباعی")
    val encoded = converters.fromStringList(sample)
    assertEquals(sample, converters.toStringList(encoded))
  }
}
