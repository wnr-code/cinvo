package id.zevo.cinvo

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import org.junit.Rule
import org.junit.Test

class HomeScreenTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    @Test fun homeShowsBrandAndCatalog() {
        compose.onNodeWithText("CIN", substring = false).assertIsDisplayed()
        compose.onNodeWithText("VO", substring = false).assertIsDisplayed()
        compose.onNodeWithText("STORIES BEYOND LIMITS.").assertIsDisplayed()
    }
}
