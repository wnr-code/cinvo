package id.zevo.cinvo

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertDoesNotExist
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNode
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class DraftFeatureUiTest {
    @get:Rule val compose=createComposeRule()

    @Test fun signedOutDiscussionRequiresLoginWithoutCharging() {
        var login=false
        val account=CinvoAccount(InstrumentationRegistry.getInstrumentation().targetContext,CinvoSessionState())
        compose.setContent { CinvoDiscussionScreen(true,account,"moboreels","story-1","Drama",onBack={},onLogin={login=true},onTopUp={}) }
        compose.onNodeWithText("Masuk untuk melihat dan ikut berdiskusi.").assertIsDisplayed()
        compose.onNodeWithText("Masuk ke CINVO").performClick()
        compose.runOnIdle { assertTrue(login) }
        compose.onNodeWithTag("discussion-send").assertDoesNotExist()
    }

    @Test fun publicProfileShowsPrivacyNoticeAndDistinctBadges() {
        var chosen=""
        compose.setContent {
            var state by remember { mutableStateOf(ProfileEditorState(displayName="Nadia",coinCrown=true,donationTier="bronze")) }
            CinvoProfileEditor(true,state,onBack={},onName={state=state.copy(displayName=it)},onCover={chosen=it;state=state.copy(coverId=it)},onChooseAvatar={},onSave={})
        }
        compose.onNodeWithTag("profile-coin-crown").assertIsDisplayed()
        compose.onNodeWithText("DONATUR BRONZE").assertIsDisplayed()
        compose.onNode(hasScrollAction()).performScrollToNode(hasTestTag("profile-cover-ocean"))
        compose.onNodeWithTag("profile-cover-ocean").performClick()
        compose.runOnIdle { assertEquals("ocean",chosen) }
        compose.onNode(hasScrollAction()).performScrollToNode(hasTestTag("profile-save"))
        compose.onNodeWithText("Nama, foto, dan sampul terlihat oleh pengguna lain di profil dan komentar.").assertIsDisplayed()
    }
}
