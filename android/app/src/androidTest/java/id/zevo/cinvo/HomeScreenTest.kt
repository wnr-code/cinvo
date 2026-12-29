package id.zevo.cinvo

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.printToLog
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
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
            compose.onAllNodesWithText("NetShort · ", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("NETSHORT · SHORT DRAMA"))
        compose.onAllNodesWithText("NETSHORT · SHORT DRAMA")[0].performClick()
        compose.onNodeWithText("Daftar episode").assertIsDisplayed()
    }
    @Test fun switchingProvidersShowsSeparateCatalog() {
        compose.waitUntil(timeoutMillis = 30000) { compose.onAllNodesWithText("NetShort · ", substring=true).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("NetShort · ", substring=true).performClick()
        compose.onNodeWithText("ShortMax", substring=false).performClick()
        compose.waitUntil(timeoutMillis = 30000) { compose.onAllNodesWithText("ShortMax · ", substring=true).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("SHORTMAX · SHORT DRAMA"))
        compose.onAllNodesWithText("SHORTMAX · SHORT DRAMA")[0].assertIsDisplayed()
    }
    @Test fun indonesianSourceVersionAndSubtitleAreSelected() {
        compose.waitUntil(timeoutMillis = 30000) { compose.onAllNodesWithText("NetShort · ", substring = true).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Cari judul...").performTextInput("From Goblin to God")
        compose.waitUntil(timeoutMillis = 20000) { compose.onAllNodesWithText("From Goblin to God", substring = true).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("From Goblin to God: My Endless Evolution", substring = true).performClick()
        compose.waitUntil(timeoutMillis = 45000) { compose.onAllNodesWithText("Dari Goblin Menjadi Dewa Abadi", substring = true).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Versi Indonesia dari NetShort").assertIsDisplayed()
        compose.waitUntil(timeoutMillis = 30000) { compose.onAllNodesWithText("Episode 1", substring = false).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Episode 1", substring = false).performClick()
        try { compose.waitUntil(timeoutMillis = 30000) { compose.onAllNodesWithText("Subtitle Bahasa Indonesia aktif").fetchSemanticsNodes().isNotEmpty() } } catch (e: Throwable) { compose.onRoot().printToLog("CinvoUITest"); throw e }
        compose.onNodeWithText("Subtitle Bahasa Indonesia aktif").assertIsDisplayed()
    }

}
