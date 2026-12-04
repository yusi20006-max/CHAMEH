package ir.chameh.app

import android.database.sqlite.SQLiteDatabase
import ir.chameh.app.domain.text.PersianTextNormalizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Compatibility prototype for the platform SQLite available at the app's minimum API level.
 *
 * This deliberately uses Android's SQLiteDatabase rather than a bundled SQLite dependency.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26])
class PersianFts4CompatibilityTest {

  @Test
  fun fts4Unicode61FindsNormalizedPersianTextOnApi26() {
    val database = SQLiteDatabase.create(null)

    try {
      val sqliteVersion =
        database.rawQuery("SELECT sqlite_version()", null).use { cursor ->
          assertTrue(cursor.moveToFirst())
          cursor.getString(0)
        }
      assertTrue(
        "Expected a platform SQLite version, got $sqliteVersion",
        sqliteVersion.isNotBlank(),
      )

      database.execSQL(
        """
        CREATE VIRTUAL TABLE verse_search USING fts4(
          verse_text,
          poem_title,
          tokenize=unicode61
        )
        """.trimIndent(),
      )

      val originalVerse = "می‌روم به کتاب‌خانه، با شِعرِ فارسی و س‍خن"
      // Arabic Yeh and Kaf plus Persian digits are deliberately present in source text.
      val originalTitle = "غزلِ حافظ شيرازي و كتاب شمارهٔ ۱۲"
      database.execSQL(
        """
        INSERT INTO verse_search (rowid, verse_text, poem_title)
        VALUES (?, ?, ?)
        """.trimIndent(),
        arrayOf<Any?>(
          101L,
          PersianTextNormalizer.normalizeVerseText(originalVerse),
          PersianTextNormalizer.normalizeTitle(originalTitle),
        ),
      )

      assertEquals(listOf(101L), matchingRows(database, "می روم"))
      assertEquals(listOf(101L), matchingRows(database, "کتاب خانه"))
      assertEquals(listOf(101L), matchingRows(database, "شِعر، فارسی"))
      assertEquals(listOf(101L), matchingRows(database, "حافظ شیرازی"))
      assertEquals(listOf(101L), matchingRows(database, "کتاب"))
      assertEquals(listOf(101L), matchingRows(database, "۱۲"))
      assertEquals(listOf(101L), matchingRows(database, "س‍خن"))

      // The index stores normalized representations only; source/display strings stay untouched.
      assertEquals("می‌روم به کتاب‌خانه، با شِعرِ فارسی و س‍خن", originalVerse)
      assertEquals("غزلِ حافظ شيرازي و كتاب شمارهٔ ۱۲", originalTitle)
    } finally {
      database.close()
    }
  }

  private fun matchingRows(database: SQLiteDatabase, rawQuery: String): List<Long> {
    val normalizedQuery = PersianTextNormalizer.normalizeQuery(rawQuery)
    if (normalizedQuery.isBlank()) return emptyList()

    // Quoted phrase keeps multi-token Persian phrases together and avoids treating punctuation
    // in user text as FTS operators. Production query escaping is implemented in Stage 5A.3.
    val phrase = normalizedQuery.replace("\"", "\"\"")
    val matchExpression = "\"$phrase\""

    return database.rawQuery(
      "SELECT rowid FROM verse_search WHERE verse_search MATCH ? ORDER BY rowid",
      arrayOf(matchExpression),
    ).use { cursor ->
      buildList {
        while (cursor.moveToNext()) add(cursor.getLong(0))
      }
    }
  }
}
