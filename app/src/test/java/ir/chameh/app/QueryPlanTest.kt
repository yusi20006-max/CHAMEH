package ir.chameh.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import ir.chameh.app.data.local.database.ChamehDatabase
import ir.chameh.app.data.local.database.DatabaseModule
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Deterministic performance guard: the hot read queries must not fall back to a full table scan of
 * the large content tables. This inspects the SQLite query plan (it does not measure time), so it
 * cannot be flaky, and it protects the indexes declared on the entities.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class QueryPlanTest {

  private lateinit var database: ChamehDatabase

  @Before
  fun setUp() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    database = DatabaseModule.createInMemoryDatabase(context)
  }

  @After
  fun tearDown() {
    database.close()
  }

  private fun plan(sql: String): List<String> {
    val rows = mutableListOf<String>()
    database.openHelper.readableDatabase.query("EXPLAIN QUERY PLAN $sql").use { cursor ->
      val detailColumn = cursor.getColumnIndexOrThrow("detail")
      while (cursor.moveToNext()) rows += cursor.getString(detailColumn)
    }
    return rows
  }

  private fun assertNoFullScan(name: String, sql: String, vararg tables: String) {
    val rows = plan(sql)
    val scan = Regex("^SCAN (TABLE )?(${tables.joinToString("|")})\\b")
    val offenders = rows.filter { scan.containsMatchIn(it) }
    assertTrue("$name does a full scan: $offenders (plan: $rows)", offenders.isEmpty())
  }

  @Test
  fun poemsPageByCollectionUsesAnIndex() =
    assertNoFullScan(
      "poems page",
      "SELECT * FROM poems WHERE collection_id = 1 ORDER BY sort_order ASC, id ASC LIMIT 20 OFFSET 0",
      "poems",
    )

  @Test
  fun versesOfAPoemUseAnIndex() =
    assertNoFullScan(
      "verses of a poem",
      "SELECT * FROM verses WHERE poem_id = 1 ORDER BY position ASC, id ASC",
      "verses",
    )

  @Test
  fun poetListWithCountsDoesNotScanCollectionsOrPoems() =
    assertNoFullScan(
      "poet list with counts",
      """
      SELECT p.*,
        (SELECT COUNT(*) FROM collections c WHERE c.poet_id = p.id) AS collection_count,
        (SELECT COUNT(*) FROM poems pm INNER JOIN collections c ON pm.collection_id = c.id WHERE c.poet_id = p.id) AS poem_count
      FROM poets p ORDER BY p.sort_order ASC, p.id ASC LIMIT 20 OFFSET 0
      """.trimIndent(),
      "collections",
      "poems",
    )

  @Test
  fun collectionListWithCountsDoesNotScanPoemsOrVerses() =
    assertNoFullScan(
      "collection list with counts",
      """
      SELECT c.*,
        (SELECT COUNT(*) FROM poems pm WHERE pm.collection_id = c.id) AS poem_count,
        (SELECT COUNT(*) FROM verses v INNER JOIN poems pm ON v.poem_id = pm.id WHERE pm.collection_id = c.id) AS verse_count
      FROM collections c WHERE c.poet_id = 1 ORDER BY c.sort_order ASC, c.id ASC
      """.trimIndent(),
      "poems",
      "verses",
    )

  @Test
  fun bookmarkSummariesJoinDoesNotScanContentTables() =
    assertNoFullScan(
      "bookmark summaries join",
      """
      SELECT poems.*, collections.title AS collection_title, poets.name AS poet_name
      FROM bookmarks
      INNER JOIN poems ON poems.id = bookmarks.poem_id
      INNER JOIN collections ON collections.id = poems.collection_id
      INNER JOIN poets ON poets.id = collections.poet_id
      ORDER BY bookmarks.created_at DESC, bookmarks.id DESC
      """.trimIndent(),
      "poems",
      "collections",
      "poets",
    )

  @Test
  fun bookmarkedPoemsLookUpPoemsByPrimaryKey() =
    assertNoFullScan(
      "bookmarked poems",
      "SELECT poems.* FROM poems INNER JOIN bookmarks ON bookmarks.poem_id = poems.id ORDER BY bookmarks.created_at DESC, bookmarks.id DESC",
      "poems",
    )
}
