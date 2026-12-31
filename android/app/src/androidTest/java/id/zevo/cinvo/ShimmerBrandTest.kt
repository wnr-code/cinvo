package id.zevo.cinvo

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import org.junit.Rule
import org.junit.Test

class ShimmerBrandTest {
    @get:Rule val compose=createComposeRule()
    @Test fun loadingPosterDisplaysCinvoBrand() {
        compose.setContent { PosterLoadingCard() }
        compose.onNodeWithTag("shimmer-cinvo-brand").assertIsDisplayed()
    }
}
