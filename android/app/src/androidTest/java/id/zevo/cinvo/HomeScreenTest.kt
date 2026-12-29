package id.zevo.cinvo

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNode
import androidx.compose.ui.test.performScrollToNode
import org.junit.Rule
import org.junit.Test

class HomeScreenTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    @Test fun homeShowsBrandAndCatalog() {
        compose.waitUntil(timeoutMillis = 10000) { compose.onAllNodesWithText("CIN").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("CIN", substring = false).assertIsDisplayed()
        compose.onNodeWithText("VO", substring = false).assertIsDisplayed()
        compose.onNodeWithText("STORIES BEYOND LIMITS.").assertIsDisplayed()
    }
    @Test fun languageToggleChangesInterface() {
        compose.waitUntil(timeoutMillis = 10000) { compose.onAllNodesWithText("ID  /  EN").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("ID  /  EN").performClick()
        compose.onNodeWithText("Discover stories").assertIsDisplayed()
        compose.onNodeWithText("EN  /  ID").performClick()
    }
    @Test fun liveCatalogOpensAnInAppDetailNotExternalBrowser() {
        compose.waitUntil(timeoutMillis = 30000) {
            compose.onAllNodesWithText("NETSHORT · ", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("NETSHORT · SHORT DRAMA"))
        compose.onAllNodesWithText("NETSHORT · SHORT DRAMA")[0].performClick()
        compose.onNodeWithText("Pemutaran di CINVO belum tersedia untuk judul ini.").assertIsDisplayed()
    }
    @Test fun realChineseFilmPlaysInNativeApp() {
        compose.waitUntil(timeoutMillis = 30000) { compose.onAllNodesWithText("The Goddess (1934)").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("The Goddess (1934)").performClick()
        compose.onNodeWithText("Putar", substring=false).performClick()
        compose.waitUntil(timeoutMillis = 60000) { compose.onAllNodesWithText("Memutar", substring=false).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Memutar", substring=false).assertIsDisplayed()
    }

}
