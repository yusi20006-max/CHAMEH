package ir.chameh.app

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.ext.junit.runners.AndroidJUnit4
import ir.chameh.app.core.settings.AppVersionInfo
import ir.chameh.app.core.ui.theme.ChamehTheme
import ir.chameh.app.core.ui.theme.ThemeMode
import ir.chameh.app.domain.model.Collection
import ir.chameh.app.domain.model.CollectionSummary
import ir.chameh.app.domain.model.Poem
import ir.chameh.app.domain.model.Poet
import ir.chameh.app.features.about.AboutScreen
import ir.chameh.app.features.catalog.DownloadPoetDetailScreen
import ir.chameh.app.features.catalog.DownloadPoetDetailUiState
import ir.chameh.app.features.catalog.SelectableRemoteCollection
import ir.chameh.app.domain.model.RemoteCollectionNode
import ir.chameh.app.domain.model.RemotePoetSummary
import ir.chameh.app.features.collectionpoems.CollectionPoemsScreen
import ir.chameh.app.features.collectionpoems.CollectionPoemsUiState
import ir.chameh.app.features.poetdetail.PoetDetailScreen
import ir.chameh.app.features.poetdetail.PoetDetailUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** RTL and accessibility regression coverage for remaining secondary library screens. */
@RunWith(AndroidJUnit4::class)
class RemainingScreensAccessibilityInstrumentedTest {
  @get:Rule val composeTestRule = createComposeRule()

  private fun assertMinimumTouchTarget(tag: String, minimumDp: Float = 48f) {
    val node = composeTestRule.onNodeWithTag(tag)
    node.assertIsDisplayed().assertHasClickAction()
    val bounds = node.fetchSemanticsNode().boundsInRoot
    val minimumPx = minimumDp * composeTestRule.density.density
    assertTrue(
      "$tag must expose at least a ${minimumDp}dp square touch target; actual: ${bounds.width}x${bounds.height}px",
      bounds.width >= minimumPx && bounds.height >= minimumPx,
    )
  }

  @Test
  fun aboutContentAndSourceLinkRemainAccessibleWhenScrolledInRtl() {
    composeTestRule.setContent {
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        ChamehTheme(themeMode = ThemeMode.MINIMAL_WHITE) {
          AboutScreen(
            onNavigateBack = {},
            versionInfo = AppVersionInfo("1.0.0", 1, "ir.chameh.app"),
          )
        }
      }
    }

    composeTestRule.onNodeWithTag("about_screen").assertIsDisplayed()
    val sourceLink = composeTestRule.onNodeWithTag("about_ganjoor_link")
    sourceLink.performScrollTo()
    assertMinimumTouchTarget("about_ganjoor_link")
    composeTestRule.onNodeWithTag("about_version_card").performScrollTo().assertIsDisplayed()
  }

  @Test
  fun poetCollectionsRemainActionableInRtl() {
    var openedCollectionId: Long? = null
    val collection = Collection(
      id = 77L,
      poetId = 9L,
      title = "دیوان حافظ ۱۲۳ (ABC)",
      normalizedTitle = "دیوان حافظ",
      slug = "divan",
    )
    val poet = Poet(
      id = 9L,
      name = "حافظ",
      normalizedName = "حافظ",
      slug = "hafez",
      description = "شاعر نامدار فارسی",
    )

    composeTestRule.setContent {
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        ChamehTheme(themeMode = ThemeMode.DARK_LAPIS) {
          PoetDetailScreen(
            uiState = PoetDetailUiState.Content(
              poet = poet,
              collections = listOf(CollectionSummary(collection, poemCount = 12)),
              totalPoemCount = 12,
            ),
            onCollectionClick = { openedCollectionId = it },
            onRetry = {},
            onNavigateBack = {},
          )
        }
      }
    }

    composeTestRule.onNodeWithTag("poet_detail_screen").assertIsDisplayed()
    composeTestRule.onNodeWithTag("poet_detail_name").assertIsDisplayed()
    composeTestRule.onNodeWithTag("poet_detail_bio").assertIsDisplayed()
    val row = composeTestRule.onNodeWithTag("collection_item_77")
    row.assertIsDisplayed()
    row.assertHasClickAction()
    val bounds = row.fetchSemanticsNode().boundsInRoot
    val minimumPx = 48f * composeTestRule.density.density
    assertTrue("Collection row must expose a 48dp touch target", bounds.width >= minimumPx && bounds.height >= minimumPx)
    row.performClick()
    composeTestRule.runOnIdle { assertEquals(77L, openedCollectionId) }
  }

  @Test
  fun collectionPoemRowsRemainActionableInRtl() {
    var openedPoemId: Long? = null
    val collection = Collection(
      id = 21L,
      poetId = 9L,
      title = "مثنوی معنوی",
      normalizedTitle = "مثنوی معنوی",
      slug = "masnavi",
    )
    val poet = Poet(name = "مولانا", normalizedName = "مولانا", slug = "molavi")
    val poem = Poem(
      id = 314L,
      collectionId = collection.id,
      title = "آغاز دفتر اول ۱۲۳ (ABC)",
      normalizedTitle = "آغاز دفتر اول",
      excerpt = "بشنو از نی چون حکایت می‌کند",
      slug = "opening",
    )

    composeTestRule.setContent {
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        ChamehTheme(themeMode = ThemeMode.DARK_GREEN) {
          CollectionPoemsScreen(
            uiState = CollectionPoemsUiState.Content(
              collection = collection,
              poet = poet,
              poems = listOf(poem),
              totalCount = 1,
              hasMore = false,
            ),
            onPoemClick = { openedPoemId = it },
            onLoadMore = {},
            onRetry = {},
            onNavigateBack = {},
          )
        }
      }
    }

    composeTestRule.onNodeWithTag("collection_poems_screen").assertIsDisplayed()
    composeTestRule.onNodeWithTag("collection_poems_list").assertIsDisplayed()
    val row = composeTestRule.onNodeWithTag("poem_item_314")
    row.assertIsDisplayed().assertHasClickAction()
    val bounds = row.fetchSemanticsNode().boundsInRoot
    val minimumPx = 48f * composeTestRule.density.density
    assertTrue("Poem row must expose a 48dp touch target", bounds.width >= minimumPx && bounds.height >= minimumPx)
    row.performClick()
    composeTestRule.runOnIdle { assertEquals(314L, openedPoemId) }
  }
  @Test
  fun remotePoetCollectionSelectionRemainsAccessibleInRtl() {
    var toggledCollectionId: Int? = null
    val collection = RemoteCollectionNode(
      ganjoorCatId = 501,
      title = "غزلیات ۱۲۳ (ABC)",
      urlSlug = "ghazaliat",
      directPoemCountHint = 120,
    )
    composeTestRule.setContent {
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        ChamehTheme(themeMode = ThemeMode.CHEERFUL_SOFT) {
          DownloadPoetDetailScreen(
            uiState = DownloadPoetDetailUiState.Content(
              poet = RemotePoetSummary(ganjoorId = 50, name = "سعدی", rootCatId = 50),
              collections = listOf(
                SelectableRemoteCollection(
                  node = collection,
                  isSelected = false,
                  isAlreadyDownloaded = false,
                ),
              ),
              downloadedCollectionsCount = 0,
              localPoetId = null,
              activeTask = null,
              latestTerminalTask = null,
            ),
            onToggleCollection = { toggledCollectionId = it },
            onSelectAll = {},
            onClearSelection = {},
            onDownloadSelected = {},
            onDownloadAll = {},
            onCancelTask = {},
            onRetryTask = {},
            onOpenLocalPoet = {},
            onOpenDownloads = {},
            onRetryLoad = {},
            onNavigateBack = {},
          )
        }
      }
    }

    composeTestRule.onNodeWithTag("download_poet_detail_screen").assertIsDisplayed()
    val row = composeTestRule.onNodeWithTag("download_collection_item_501")
    row.assertIsDisplayed().assertHasClickAction()
    val bounds = row.fetchSemanticsNode().boundsInRoot
    val minimumPx = 48f * composeTestRule.density.density
    assertTrue("Remote collection row must expose a 48dp touch target", bounds.width >= minimumPx && bounds.height >= minimumPx)
    row.performClick()
    composeTestRule.runOnIdle { assertEquals(501, toggledCollectionId) }
  }

}
