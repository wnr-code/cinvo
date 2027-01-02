package id.zevo.cinvo

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.json.JSONObject
import java.util.UUID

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
        compose.onNodeWithTag("profile-cover-ocean").performScrollTo().performClick()
        compose.runOnIdle { assertEquals("ocean",chosen) }
        compose.onNodeWithTag("profile-save").performScrollTo()
        compose.onNodeWithText("Nama, foto, dan sampul terlihat oleh pengguna lain di profil dan komentar.").assertIsDisplayed()
    }
    @Test fun uncertainCommentRetryUsesSameIdAndNeverDoubleDebits() {
        val state=CinvoSessionState().apply { token="a".repeat(43) }
        val account=CinvoAccount(InstrumentationRegistry.getInstrumentation().targetContext,state)
        val ids=mutableListOf<String>()
        var debits=0
        val api=object:DiscussionTransport {
            override suspend fun comments(session:String,provider:String?,titleKey:String?)=JSONObject().put("comments",org.json.JSONArray())
            override suspend fun wallet(session:String)=JSONObject().put("balance",20)
            override suspend fun post(session:String,id:String,provider:String,titleKey:String,body:String):JSONObject {
                ids.add(id)
                if(ids.size==1){debits++;throw CommunityApiException(503,"synthetic_disconnect")}
                check(id==ids.first() && body=="Cerita bagus")
                return JSONObject().put("id",id).put("status","pending")
            }
        }
        val title="synthetic-"+UUID.randomUUID().toString()
        compose.setContent { CinvoDiscussionScreen(true,account,"moboreels",title,"Drama",onBack={},onLogin={},onTopUp={},transport=api) }
        compose.waitUntil(15000) { compose.onAllNodes(hasTestTag("discussion-draft") and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("discussion-draft").performTextInput("Cerita bagus")
        compose.onNodeWithTag("discussion-send").performScrollTo().performClick()
        compose.onNodeWithText("Kirim · 10 Coin").performClick()
        compose.waitUntil(15000) { compose.onAllNodes(hasTestTag("discussion-send") and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Coba lagi").performScrollTo().performClick()
        compose.waitUntil(15000) { ids.size==2 }
        compose.waitUntil(15000) { compose.onAllNodes(hasTestTag("discussion-draft") and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
        compose.runOnIdle { assertEquals(ids[0],ids[1]);assertEquals(1,debits) }
        compose.onNodeWithTag("discussion-list").performScrollToNode(hasText("Komentar terkirim dan menunggu moderasi."))
        compose.onNodeWithText("Komentar terkirim dan menunggu moderasi.").assertIsDisplayed()
    }

}
