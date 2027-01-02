package id.zevo.cinvo

import android.net.Uri
import android.os.SystemClock
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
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
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.printToString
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
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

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

    @Test fun guestDoesNotStartSecureStorage() {
        val calls=java.util.concurrent.atomic.AtomicInteger(0)
        val outbox=object:CommentOutbox {
            override fun load(provider:String,titleKey:String):PendingComment? {calls.incrementAndGet();return null}
            override fun save(provider:String,titleKey:String,comment:PendingComment) {error("unexpected save")}
            override fun remove(provider:String,titleKey:String,expected:PendingComment) {error("unexpected remove")}
        }
        val account=CinvoAccount(InstrumentationRegistry.getInstrumentation().targetContext,CinvoSessionState())
        compose.setContent { CinvoDiscussionScreen(true,account,"moboreels","guest-test","Drama",onBack={},onLogin={},onTopUp={},outbox=outbox) }
        compose.onNodeWithText("Masuk untuk melihat dan ikut berdiskusi.").assertIsDisplayed()
        compose.runOnIdle { assertEquals(0,calls.get()) }
    }
    @Test fun secureStorageFailureExplainsAndCanRetryWithoutCharging() {
        val calls=java.util.concurrent.atomic.AtomicInteger(0)
        val outbox=object:CommentOutbox {
            override fun load(provider:String,titleKey:String):PendingComment? {if(calls.incrementAndGet()==1)error("synthetic failure");return null}
            override fun save(provider:String,titleKey:String,comment:PendingComment) {error("unexpected save")}
            override fun remove(provider:String,titleKey:String,expected:PendingComment) {error("unexpected remove")}
        }
        val api=object:DiscussionTransport {
            override suspend fun comments(session:String,provider:String?,titleKey:String?)=JSONObject().put("comments",org.json.JSONArray())
            override suspend fun wallet(session:String)=JSONObject().put("balance",20)
            override suspend fun post(session:String,id:String,provider:String,titleKey:String,body:String):JSONObject = error("unexpected payment")
        }
        val account=CinvoAccount(InstrumentationRegistry.getInstrumentation().targetContext,CinvoSessionState().apply{token="a".repeat(43)})
        compose.setContent { CinvoDiscussionScreen(true,account,"moboreels","retry-storage","Drama",onBack={},onLogin={},onTopUp={},transport=api,outbox=outbox) }
        compose.waitUntil(15000) {compose.onAllNodes(hasTestTag("discussion-storage-error")).fetchSemanticsNodes().isNotEmpty()}
        compose.onNodeWithTag("discussion-storage-retry").performScrollTo().performClick()
        compose.waitUntil(15000) {compose.onAllNodes(hasTestTag("discussion-draft") and isEnabled()).fetchSemanticsNodes().isNotEmpty()}
        compose.runOnIdle {assertEquals(2,calls.get())}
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
    @Test fun communityCommentsShowAvatarFallbackAndBadges() {
        val account=CinvoAccount(InstrumentationRegistry.getInstrumentation().targetContext,CinvoSessionState().apply {token="a".repeat(43)})
        val api=object:DiscussionTransport {
            override suspend fun comments(session:String,provider:String?,titleKey:String?)=JSONObject().put("comments",org.json.JSONArray().put(JSONObject().put("id","test-comment").put("displayName","Nadia").put("body","Cerita bagus").put("provider","moboreels").put("titleKey","story-1").put("coinCrown",true).put("donationTier","bronze")))
            override suspend fun wallet(session:String)=JSONObject().put("balance",20)
            override suspend fun post(session:String,id:String,provider:String,titleKey:String,body:String):JSONObject=error("unexpected post")
        }
        compose.setContent { CinvoDiscussionScreen(true,account,null,null,null,onBack={},onLogin={},onTopUp={},transport=api) }
        compose.waitUntil(15000) {compose.onAllNodes(hasTestTag("discussion-avatar")).fetchSemanticsNodes().isNotEmpty()}
        compose.onNodeWithText("Nadia").assertIsDisplayed()
        compose.onNodeWithText("N").assertIsDisplayed()
        compose.onNodeWithText("  ♛").assertIsDisplayed()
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
        compose.onNodeWithTag("discussion-list").performScrollToNode(hasTestTag("discussion-draft"))
        try { compose.waitUntil(30000) { compose.onAllNodes(hasTestTag("discussion-draft") and isEnabled()).fetchSemanticsNodes().isNotEmpty() } } catch (e:Throwable) { throw AssertionError("Draft unavailable: "+compose.onRoot().printToString(),e) }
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

    @Test fun openingAndClosingCommentsKeepsNativeVideoPlaying() {
        val instrumentation=InstrumentationRegistry.getInstrumentation()
        val target=instrumentation.targetContext
        val file=File(target.cacheDir,"draft-comment-player-fixture.mp4")
        instrumentation.context.assets.open("player-fixture.mp4").use { input -> file.outputStream().use {input.copyTo(it)} }
        val started=CountDownLatch(1)
        lateinit var player:ExoPlayer
        instrumentation.runOnMainSync {
            player=ExoPlayer.Builder(target).build()
            player.repeatMode=Player.REPEAT_MODE_ONE
            player.addListener(object:Player.Listener { override fun onIsPlayingChanged(isPlaying:Boolean){if(isPlaying)started.countDown()} })
            player.setMediaItem(MediaItem.fromUri(Uri.fromFile(file)));player.prepare();player.playWhenReady=true
        }
        try {
            val account=CinvoAccount(target,CinvoSessionState())
            compose.setContent {
                var opened by remember {mutableStateOf(false)}
                Box(Modifier.fillMaxSize()) {
                    AndroidView(factory={context -> PlayerView(context).apply {this.player=player;useController=false}},modifier=Modifier.fillMaxSize())
                    Button(onClick={opened=true},modifier=Modifier.testTag("test-open-comments")){Text("Open")}
                    if(opened)PlayerDiscussionOverlay(true,account,"moboreels","fixture","Demo",onClose={opened=false},onLogin={})
                }
            }
            assertTrue("Fixture did not start",started.await(20,TimeUnit.SECONDS))
            compose.onNodeWithTag("test-open-comments").performClick()
            compose.onNodeWithTag("player-discussion-sheet").assertIsDisplayed()
            var before=0L;var after=0L;var stillPlaying=false
            instrumentation.runOnMainSync {before=player.currentPosition}
            SystemClock.sleep(700)
            instrumentation.runOnMainSync {after=player.currentPosition;stillPlaying=player.isPlaying}
            assertTrue("Video stopped under comments",stillPlaying && before!=after)
            compose.onNodeWithTag("discussion-back").performClick()
            compose.onNodeWithTag("player-discussion-sheet").assertDoesNotExist()
            instrumentation.runOnMainSync {stillPlaying=player.isPlaying}
            assertTrue("Video stopped after closing comments",stillPlaying)
        } finally {instrumentation.runOnMainSync {player.release()};file.delete()}
    }



}
