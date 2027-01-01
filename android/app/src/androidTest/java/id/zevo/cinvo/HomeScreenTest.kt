package id.zevo.cinvo

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import android.view.View
import android.view.ViewGroup
import android.view.MotionEvent
import android.os.SystemClock
import android.util.Log
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import android.webkit.WebView
import androidx.media3.ui.PlayerView
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.After
import org.junit.Before
import androidx.test.platform.app.InstrumentationRegistry

class HomeScreenTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    @Before fun disableTrendingTelemetry() { GlobalTrending.setEnabled(InstrumentationRegistry.getInstrumentation().targetContext,false) }
    @After fun resetLanguagePreference() {
        InstrumentationRegistry.getInstrumentation().targetContext.getSharedPreferences("cinvo_settings", 0).edit().clear().commit()
    }
    private fun findReelPlayer(view: View): PlayerView? {
        if (view is PlayerView) return view
        if (view is ViewGroup) for (i in 0 until view.childCount) findReelPlayer(view.getChildAt(i))?.let { return it }
        return null
    }
    private fun findWebView(view: View): WebView? {
        if (view is WebView) return view
        if (view is ViewGroup) for (i in 0 until view.childCount) findWebView(view.getChildAt(i))?.let { return it }
        return null
    }
    private fun wetvVideoState(): String {
        val value=AtomicReference("")
        val done=CountDownLatch(1)
        compose.runOnIdle {
            val webView=findWebView(compose.activity.window.decorView)
            if (webView == null) done.countDown() else webView.evaluateJavascript("(() => { const v=document.querySelector('video'); return v ? [v.videoWidth,v.videoHeight,v.currentTime,v.paused,v.readyState].join('|') : 'missing'; })()") { result -> value.set(result.orEmpty().trim('"'));done.countDown() }
        }
        done.await(5,TimeUnit.SECONDS)
        return value.get()
    }
    private fun waitForWeTVAgent(desktop:Boolean) {
        val deadline=SystemClock.elapsedRealtime()+30000
        var matched=false
        while(SystemClock.elapsedRealtime()<deadline && !matched) {
            val value=AtomicReference("")
            val done=CountDownLatch(1)
            compose.runOnIdle {
                val view=findWebView(compose.activity.window.decorView)
                if(view==null) done.countDown() else view.evaluateJavascript("navigator.userAgent") { result -> value.set(result.orEmpty());done.countDown() }
            }
            done.await(5,TimeUnit.SECONDS)
            val agent=value.get()
            matched=agent.contains("Chrome/") && (if(desktop) !agent.contains("Android") && !agent.contains("Mobile") else agent.contains("Android") && agent.contains("Mobile"))
            if(!matched) Thread.sleep(300)
        }
        assertTrue(if(desktop) "WeTV fullscreen must use desktop mode" else "WeTV page must use mobile mode",matched)
    }
    private fun logPreparationState() {
        val done=CountDownLatch(1)
        compose.runOnIdle {
            val view=findWebView(compose.activity.window.decorView)
            if(view==null) done.countDown() else view.evaluateJavascript("(() => { const v=document.querySelector('video');const p=v?.closest('[data-cinvo-player=true]');const r=p?.getBoundingClientRect();return JSON.stringify({focus:document.documentElement.classList.contains('cinvo-focus'),video:!!v,parent:!!p,width:r?.width,height:r?.height,viewport:[innerWidth,innerHeight],ready:v?.readyState,paused:v?.paused,videoWidth:v?.videoWidth,videoHeight:v?.videoHeight,visibility:p?getComputedStyle(p).visibility:null,display:p?getComputedStyle(p).display:null}); })()") { value -> Log.i("CinvoOfficialProbe","readiness $value");done.countDown() }
        }
        done.await(5,TimeUnit.SECONDS)
    }
    private fun assertOfficialBrandAndDonation() {
        compose.waitUntil(timeoutMillis=20000) { compose.onAllNodesWithTag("donation-button").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithContentDescription("Watermark CINVO").assertIsDisplayed()
        compose.onNodeWithContentDescription("Donasi untuk CINVO").performClick()
        compose.onNodeWithText("Donasi CINVO").assertIsDisplayed()
        compose.onNodeWithText("✕").performClick()
        compose.onNodeWithContentDescription("Watermark CINVO").assertIsDisplayed()
    }
    private fun showReelControls() {
        compose.runOnIdle { findReelPlayer(compose.activity.window.decorView)?.showController() }
    }
    private fun openNetshort() {
        compose.waitUntil(timeoutMillis = 15000) { compose.onAllNodesWithTag("cinema-home").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Jelajah", substring=false).performClick()
        compose.waitUntil(timeoutMillis = 30000) { compose.onAllNodesWithText("NetShort · ", substring=true).fetchSemanticsNodes().isNotEmpty() }
    }
    @Test fun guestProfileKeepsLibraryArchiveAndPrivacy() {
        compose.waitUntil(timeoutMillis=15000) { compose.onAllNodesWithTag("cinema-home").fetchSemanticsNodes().isNotEmpty() }
        compose.onAllNodesWithText("Arsip",substring=false).assertCountEquals(0)
        compose.onNodeWithText("Profil",substring=false).performClick()
        compose.onNodeWithTag("guest-profile").assertIsDisplayed()
        compose.onNodeWithText("Profil Tamu").assertIsDisplayed()
        compose.onNodeWithText("Dompet Coin").performScrollTo().performClick()
        compose.onNodeWithText("Masuk ke CINVO untuk melihat saldo dan transaksi.").assertIsDisplayed()
        compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithTag("guest-profile").assertIsDisplayed()
        compose.onNodeWithText("Pustaka saya").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Arsip",substring=false).performScrollTo().performClick()
        compose.onNodeWithTag("archive-screen").assertIsDisplayed()
        compose.onNodeWithText("Belum ada platform yang diarsipkan.").assertIsDisplayed()
        compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithTag("profile-trending-switch").performScrollTo()
        assertTrue(!GlobalTrending.enabled(compose.activity))
        compose.onNodeWithTag("profile-trending-switch").performClick()
        assertTrue(GlobalTrending.enabled(compose.activity))
        compose.onNodeWithTag("profile-trending-switch").performClick()
        assertTrue(!GlobalTrending.enabled(compose.activity))
        compose.onNodeWithText("Pustaka saya").performScrollTo().performClick()
        compose.onNodeWithTag("local-library").assertIsDisplayed()
        compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithTag("guest-profile").assertIsDisplayed()
        compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitUntil(timeoutMillis=15000) { compose.onAllNodesWithTag("cinema-home").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Jelajah",substring=false).performClick()
        compose.waitUntil(timeoutMillis=30000) { compose.onAllNodesWithText("NetShort · ",substring=true).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("NetShort · ",substring=true).performClick()
        compose.onNodeWithTag("platform-picker-list").performScrollToNode(hasText("ReelShort",substring=false))
        compose.onNodeWithText("ReelShort",substring=false).assertIsDisplayed()
        compose.onNodeWithText("ShortMax",substring=false).assertIsDisplayed()
        compose.onAllNodesWithText("Arsip · ShortMax",substring=false).assertCountEquals(0)
    }
    @Test fun navigationPersistsAcrossProvidersAndProfile() {
        compose.waitUntil(timeoutMillis=15000) { compose.onAllNodesWithTag("cinema-home").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Profil",substring=false).performClick()
        compose.onNodeWithTag("persistent-navigation").assertIsDisplayed()
        compose.onNodeWithTag("profile-donation").performScrollTo().assertIsDisplayed()
        val donationWidth=compose.onNodeWithTag("profile-donation").fetchSemanticsNode().size.width
        val screenWidth=compose.onRoot().fetchSemanticsNode().size.width
        assertTrue("Donation artwork should be smaller than the profile screen",donationWidth<screenWidth*.8f)
        compose.onNodeWithTag("profile-donation").performClick()
        compose.onNodeWithText("Donasi CINVO").assertIsDisplayed()
        compose.onNodeWithText("✕").performClick()
        compose.onNodeWithTag("profile-providers").performScrollTo()
        compose.onNodeWithTag("profile-provider-reelshort").performScrollTo().performClick()
        compose.waitUntil(timeoutMillis=60000) { compose.onAllNodesWithText("ReelShort · ",substring=true).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("persistent-navigation").assertIsDisplayed()
        compose.onNodeWithText("ReelShort · ",substring=true).performClick()
        compose.onNodeWithTag("platform-picker-list").performScrollToNode(hasText("WeTV",substring=false))
        compose.onNodeWithText("WeTV",substring=false).performClick()
        compose.waitUntil(timeoutMillis=60000) { compose.onAllNodesWithTag("wetv-channels").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("persistent-navigation").assertIsDisplayed()
        compose.onNodeWithText("Profil",substring=false).performClick()
        compose.onNodeWithTag("guest-profile").assertIsDisplayed()
    }
    @Test fun homeShowsBrandAndCatalog() {
        compose.waitUntil(timeoutMillis = 10000) { compose.onAllNodesWithText("CIN").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("CIN", substring = false).assertIsDisplayed()
        compose.onNodeWithText("VO", substring = false).assertIsDisplayed()
        compose.onNodeWithText("STORIES BEYOND LIMITS.").assertIsDisplayed()
    }
    @Test fun languageToggleChangesInterface() {
        compose.waitUntil(timeoutMillis = 15000) { compose.onAllNodesWithText("ID  /  EN").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("ID  /  EN").performClick()
        compose.onNodeWithText("Stories for every mood").assertIsDisplayed()
        compose.onNodeWithText("Explore", substring=false).performClick()
        compose.waitUntil(timeoutMillis = 30000) { compose.onAllNodesWithText("NetShort · ", substring=true).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Search titles...").performTextInput("Goblin")
        compose.onNodeWithTag("catalog-list").performScrollToNode(hasText("From Goblin to God", substring=true))
        compose.onAllNodesWithText("From Goblin to God", substring=true)[0].assertIsDisplayed()
        compose.onNodeWithTag("catalog-list").performScrollToNode(hasText("EN  /  ID"))
        compose.onNodeWithText("EN  /  ID").performClick()
        compose.waitUntil(timeoutMillis = 30000) { compose.onAllNodesWithText("NetShort · ", substring=true).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("catalog-list").performScrollToNode(hasText("Dari Goblin Menjadi Dewa Abadi", substring=true))
        compose.onAllNodesWithText("Dari Goblin Menjadi Dewa Abadi", substring=true)[0].assertIsDisplayed()
    }
    @Test fun homeHasProviderShelvesAndBrandedShortNavigation() {
        compose.waitUntil(timeoutMillis = 15000) { compose.onAllNodesWithTag("cinema-home").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("home-hero").assertIsDisplayed()
        compose.onNodeWithTag("nav-short").assertIsDisplayed()
        compose.waitUntil(timeoutMillis = 30000) {
            try { compose.onNodeWithTag("cinema-home").performScrollToNode(hasTestTag("shelf-netshort-1")); true }
            catch (_: AssertionError) { false }
        }
        compose.onNodeWithTag("shelf-netshort-1").assertIsDisplayed()
    }
    @Test fun shortmaxEnglishSnapshotIsNotTruncated() {
        compose.waitUntil(timeoutMillis = 15000) { compose.onAllNodesWithTag("cinema-home").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("ID  /  EN").performClick()
        compose.onNodeWithText("Explore", substring=false).performClick()
        compose.waitUntil(timeoutMillis = 30000) { compose.onAllNodesWithText("NetShort · ", substring=true).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("NetShort · ", substring=true).performClick()
        compose.onNodeWithText("Archive · ShortMax", substring=false).performClick()
        compose.waitUntil(timeoutMillis = 60000) {
            compose.onAllNodesWithText("ShortMax · ", substring=true).fetchSemanticsNodes().any { node ->
                val text=node.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text }.orEmpty()
                val count=text.substringAfter("·", "").trim().takeWhile { it.isDigit() }.toIntOrNull() ?: 0
                count >= 7375
            }
        }
    }
    @Test fun moboreelsAndSerealCatalogsAppearAndOpenDetails() {
        openNetshort()
        var selectedProvider = "NetShort"
        for ((provider, label) in listOf("MoboReels" to "MOBOREELS · SHORT DRAMA", "Sereal+" to "SEREAL+ · SHORT DRAMA")) {
            compose.onNodeWithText(selectedProvider + " · ", substring=true).performClick()
            compose.onNodeWithTag("platform-picker-list").performScrollToNode(hasText(provider, substring=false))
            compose.onNodeWithText(provider, substring=false).performClick()
            compose.waitUntil(timeoutMillis = 45000) { compose.onAllNodesWithText(provider + " · ", substring=true).fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithTag("catalog-list").performScrollToNode(hasText(label))
            compose.onAllNodesWithText(label)[0].performClick()
            compose.waitUntil(timeoutMillis = 45000) { compose.onAllNodesWithText("Episode 1", substring=false).fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Episode 1", substring=false).assertIsDisplayed()
            if (provider == "MoboReels") {
                compose.onNodeWithText("Versi Indonesia dari MoboReels").assertIsDisplayed()
            }
            compose.onNodeWithText("‹  Kembali").performClick()
            selectedProvider = provider
        }
    }
    @Test fun wetvCatalogOpensOfficialEpisodeInApp() {
        val local=EpisodeHistory(compose.activity)
        local.record("wetv","test-series","episode-173")
        assertTrue(EpisodeHistory(compose.activity).started("wetv","test-series").contains("episode-173"))
        assertTrue(EpisodeHistory(compose.activity).started("netshort","test-series").isEmpty())
        assertTrue(EpisodeHistory(compose.activity).last("wetv","test-series")=="episode-173")
        openNetshort()
        compose.onNodeWithText("NetShort · ", substring=true).performClick()
        compose.onNodeWithTag("platform-picker-list").performScrollToNode(hasText("WeTV", substring=false))
        compose.onNodeWithText("WeTV", substring=false).performClick()
        compose.waitUntil(timeoutMillis=60000) { compose.onAllNodesWithTag("wetv-featured").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("catalog-list").performScrollToNode(hasTestTag("wetv-see-all-anime"))
        compose.onNodeWithTag("wetv-see-all-anime").performClick()
        compose.waitUntil(timeoutMillis=45000) { compose.onAllNodesWithTag("wetv-load-more").fetchSemanticsNodes().isNotEmpty() || compose.onAllNodesWithText("Penakluk Bintang",substring=true).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("catalog-list").performScrollToNode(hasTestTag("wetv-load-more"))
        compose.onNodeWithTag("wetv-load-more").performClick()
        compose.waitUntil(timeoutMillis=45000) {
            try { compose.onNodeWithTag("catalog-list").performScrollToNode(hasText("Pembantai Dewa",substring=true));true }
            catch (_:AssertionError) { try { compose.onNodeWithTag("catalog-list").performScrollToNode(hasText("Slay The Gods",substring=true));true } catch (_:AssertionError) {false} }
        }
        compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitUntil(timeoutMillis=60000) {
            try { compose.onNodeWithTag("catalog-list").performScrollToNode(hasTestTag("wetv-collection-Mini Series"));true } catch (_: AssertionError) { false }
        }
        compose.onNodeWithTag("wetv-collection-Mini Series").performClick()
        compose.waitUntil(timeoutMillis=45000) { compose.onAllNodesWithText("WETV · MINI SERIES").fetchSemanticsNodes().isNotEmpty() }
        compose.onAllNodesWithText("WETV · MINI SERIES")[0].performClick()
        compose.waitUntil(timeoutMillis = 45000) { compose.onAllNodesWithTag("episode-row-1").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("episode-row-1").performClick()
        compose.onNodeWithTag("player-preparing").assertIsDisplayed()
        compose.waitUntil(timeoutMillis = 20000) {
            var found=false
            compose.runOnIdle { found = findWebView(compose.activity.window.decorView)?.url?.startsWith("https://wetv.vip/") == true }
            found
        }
        compose.runOnIdle {
            val webView = findWebView(compose.activity.window.decorView)
            assertTrue("WeTV WebView should open an official HTTPS episode", webView?.url?.startsWith("https://wetv.vip/") == true)
        }
        waitForWeTVAgent(true)
        var first=""
        val deadline=SystemClock.elapsedRealtime()+45000
        while (SystemClock.elapsedRealtime()<deadline) {
            first=wetvVideoState()
            if (first.isNotEmpty() && first!="missing" && first!="null") break
            Thread.sleep(1000)
        }
        if (first.contains("|true|")) compose.runOnIdle {
            findWebView(compose.activity.window.decorView)?.let { view ->
                val now=SystemClock.uptimeMillis()
                val down=MotionEvent.obtain(now,now,MotionEvent.ACTION_DOWN,view.width/2f,view.height/2f,0)
                val up=MotionEvent.obtain(now,now+50,MotionEvent.ACTION_UP,view.width/2f,view.height/2f,0)
                view.dispatchTouchEvent(down);view.dispatchTouchEvent(up);down.recycle();up.recycle()
            }
        }
        if (first.isNotEmpty() && first!="missing" && first!="null") Thread.sleep(30000)
        val last=wetvVideoState()
        Log.i("CinvoWeTVProbe", "initial=$first final=$last")
        val initial=first.split('|')
        val final=last.split('|')
        assertTrue("WeTV must expose initial and final video states",initial.size >= 5 && final.size >= 5)
        assertTrue("WeTV video must have non-zero dimensions",(final.getOrNull(0)?.toIntOrNull() ?: 0) > 0 && (final.getOrNull(1)?.toIntOrNull() ?: 0) > 0)
        assertTrue("WeTV should use a 480p-class stream initially",minOf(final[0].toInt(),final[1].toInt()) <= 520)
        assertTrue("WeTV video position must advance by at least two seconds",(final.getOrNull(2)?.toDoubleOrNull() ?: 0.0) - (initial.getOrNull(2)?.toDoubleOrNull() ?: 0.0) >= 2.0)
        logPreparationState()
        compose.waitUntil(timeoutMillis=15000) { compose.onAllNodesWithTag("player-preparing").fetchSemanticsNodes().isEmpty() }
        var watchedUrl=""
        compose.runOnIdle { watchedUrl=findWebView(compose.activity.window.decorView)?.url.orEmpty() }
        val path=android.net.Uri.parse(watchedUrl).pathSegments
        val playAt=path.indexOfFirst { it=="play" || it=="fullplay" }
        assertTrue("WeTV progress should be recorded after playback starts",playAt>=0 && EpisodeHistory(compose.activity).started("wetv",path[playAt+1]).contains(path[playAt+2].substringBefore('-')))
        val snapshot=AtomicReference("")
        val done=CountDownLatch(1)
        compose.runOnIdle {
            val view=findWebView(compose.activity.window.decorView)
            if(view==null) done.countDown() else view.evaluateJavascript(WeTVEngine.snapshotScript) { value -> snapshot.set(value.orEmpty());done.countDown() }
        }
        assertTrue(done.await(5,TimeUnit.SECONDS))
        assertTrue("WeTV engine must parse the live player state",(WeTVEngine.parseSnapshot(snapshot.get())?.width ?: 0) > 0)
        val focused=AtomicReference("")
        val focusedDone=CountDownLatch(1)
        compose.runOnIdle {
            val view=findWebView(compose.activity.window.decorView)
            if(view==null) focusedDone.countDown() else view.evaluateJavascript("(() => { const p=document.querySelector('#player-wrapper');return document.documentElement.classList.contains('cinvo-focus') && p && p.getBoundingClientRect().height>=innerHeight*0.8; })()") { value -> focused.set(value.orEmpty());focusedDone.countDown() }
        }
        assertTrue(focusedDone.await(5,TimeUnit.SECONDS) && focused.get()=="true")
        val headerFocus=AtomicReference("")
        val headerFocusDone=CountDownLatch(1)
        compose.runOnIdle {
            val view=findWebView(compose.activity.window.decorView)
            if(view==null) headerFocusDone.countDown() else view.evaluateJavascript("(() => { const h=document.querySelector('header.wetv-shell-header--mobile,header[role=banner]'); return !h || h.getClientRects().length===0; })()") { value -> headerFocus.set(value.orEmpty());headerFocusDone.countDown() }
        }
        assertTrue("WeTV header should be hidden in video mode",headerFocusDone.await(5,TimeUnit.SECONDS) && headerFocus.get()=="true")
        val commentStatus=AtomicReference("")
        val commentDone=CountDownLatch(1)
        compose.runOnIdle {
            val view=findWebView(compose.activity.window.decorView)
            if(view==null) commentDone.countDown() else view.evaluateJavascript("(() => { const box=document.querySelector('[data-role=wetv-player-barrage]'); return localStorage.getItem('tvp-user-barrageswitch')==='2' && (!box || getComputedStyle(box).display==='none'); })()") { value -> commentStatus.set(value.orEmpty());commentDone.countDown() }
        }
        assertTrue("Flying comments must default to off",commentDone.await(5,TimeUnit.SECONDS) && commentStatus.get()=="true")
        assertOfficialBrandAndDonation()
        compose.onNodeWithText("Halaman / akun").performClick()
        waitForWeTVAgent(false)
        val headerAccount=AtomicReference("")
        val headerAccountDone=CountDownLatch(1)
        compose.runOnIdle {
            val view=findWebView(compose.activity.window.decorView)
            if(view==null) headerAccountDone.countDown() else view.evaluateJavascript("(() => { const h=document.querySelector('header.wetv-shell-header--mobile,header[role=banner]'); return !h || h.getClientRects().length===0; })()") { value -> headerAccount.set(value.orEmpty());headerAccountDone.countDown() }
        }
        assertTrue("WeTV header should stay hidden in page/account mode",headerAccountDone.await(5,TimeUnit.SECONDS) && headerAccount.get()=="true")
        var bannerResult=""
        val bannerDeadline=SystemClock.elapsedRealtime()+30000
        while(SystemClock.elapsedRealtime()<bannerDeadline && bannerResult!="true") {
            val bannerCheck=AtomicReference("")
            val bannerDone=CountDownLatch(1)
            compose.runOnIdle {
                val view=findWebView(compose.activity.window.decorView)
                if(view==null) bannerDone.countDown() else view.evaluateJavascript("(() => { if(!document.getElementById('cinvo-wetv-clean-style'))return false;const host=document.createElement('div');host.className='wetv-m-play';host.innerHTML='<a class=\"play-toapp\" dt-params=\"mod_id=open_app\" href=\"https://example.com/?af_channel=msite_vip_play_only\">Join VIP</a><a href=\"/vip\">VIP</a>';document.body.appendChild(host);const a=getComputedStyle(host.firstElementChild).display==='none';const b=getComputedStyle(host.lastElementChild).display!=='none';host.remove();return a && b; })()") { value -> bannerCheck.set(value.orEmpty());bannerDone.countDown() }
            }
            bannerDone.await(5,TimeUnit.SECONDS);bannerResult=bannerCheck.get()
            if(bannerResult!="true")Thread.sleep(300)
        }
        assertTrue("Only the app promotion banner should be hidden; VIP access links remain visible, result=$bannerResult",bannerResult=="true")
        val footerHidden=AtomicReference("")
        val footerDone=CountDownLatch(1)
        compose.runOnIdle {
            val view=findWebView(compose.activity.window.decorView)
            if(view==null) footerDone.countDown() else view.evaluateJavascript("Array.from(document.querySelectorAll('.footerForMobile,.wetv-shell-footer--mobile,footer')).every(e => e.getClientRects().length === 0)") { value -> footerHidden.set(value.orEmpty());footerDone.countDown() }
        }
        assertTrue("WeTV footer should be hidden",footerDone.await(5,TimeUnit.SECONDS) && footerHidden.get()=="true")
        compose.onNodeWithText("Layar video").performClick()
        waitForWeTVAgent(true)
        compose.waitUntil(timeoutMillis=60000) { compose.onAllNodesWithTag("player-preparing").fetchSemanticsNodes().isEmpty() }
        compose.onNodeWithTag("wetv-quality").performClick()
        compose.onNodeWithText("720p",substring=false).performClick()
        val preference=AtomicReference("")
        val prefDone=CountDownLatch(1)
        compose.runOnIdle {
            val view=findWebView(compose.activity.window.decorView)
            if(view==null) prefDone.countDown() else view.evaluateJavascript("localStorage.getItem('txp-history-definition')") { value -> preference.set(value.orEmpty());prefDone.countDown() }
        }
        assertTrue("The selected 720p preference must be stored",prefDone.await(5,TimeUnit.SECONDS) && preference.get()=="\"shd\"")
        compose.onNodeWithTag("wetv-quality").performClick()
        compose.onNodeWithText("144p",substring=false).performClick()
        val lowPreference=AtomicReference("")
        val lowPrefDone=CountDownLatch(1)
        compose.runOnIdle {
            val view=findWebView(compose.activity.window.decorView)
            if(view==null) lowPrefDone.countDown() else view.evaluateJavascript("localStorage.getItem('txp-history-definition')") { value -> lowPreference.set(value.orEmpty());lowPrefDone.countDown() }
        }
        assertTrue("The selected 144p preference must be stored",lowPrefDone.await(5,TimeUnit.SECONDS) && lowPreference.get()=="\"ld\"")
        compose.onNodeWithTag("wetv-webview").performTouchInput { swipeUp(startY=height * 0.75f,endY=height * 0.25f) }
        compose.waitUntil(timeoutMillis=15000) { compose.onAllNodesWithTag("player-preparing").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("player-preparing").assertIsDisplayed()
        compose.waitUntil(timeoutMillis=60000) { compose.onAllNodesWithTag("player-preparing").fetchSemanticsNodes().isEmpty() }
        val next=AtomicReference("")
        val nextDone=CountDownLatch(1)
        compose.runOnIdle {
            val view=findWebView(compose.activity.window.decorView)
            if(view==null) nextDone.countDown() else view.evaluateJavascript("(() => !!document.querySelector('video') && /EP02|t4102tkc4gf/i.test(location.pathname) && !document.querySelector('video').paused && document.documentElement.classList.contains('cinvo-focus'))()") { value -> next.set(value.orEmpty());nextDone.countDown() }
        }
        assertTrue("WeTV episode 2 should play in focus",nextDone.await(5,TimeUnit.SECONDS) && next.get()=="true")
        val second=wetvVideoState().split('|')
        assertTrue("The next WeTV episode should use 144p-class video",second.size>=2 && minOf(second[0].toIntOrNull() ?: 9999,second[1].toIntOrNull() ?: 9999) in 1..180)
        val simulated=CountDownLatch(1)
        compose.runOnIdle {
            val view=findWebView(compose.activity.window.decorView)
            if(view==null) simulated.countDown() else view.evaluateJavascript("(() => { const p=document.querySelector('header [dt-eid=profile_button]'); if(!p)return false; window.__cinvoTestProfile=p.getAttribute('dt-params');p.setAttribute('dt-params','mod_id=navbar&is_login=1');return true; })()") { simulated.countDown() }
        }
        assertTrue(simulated.await(5,TimeUnit.SECONDS))
        compose.onNodeWithTag("wetv-account").performClick()
        Thread.sleep(500)
        waitForWeTVAgent(true)
        compose.onAllNodesWithText("Buka login WeTV").assertCountEquals(0)
        val restored=CountDownLatch(1)
        compose.runOnIdle {
            val view=findWebView(compose.activity.window.decorView)
            if(view==null) restored.countDown() else view.evaluateJavascript("(() => { const p=document.querySelector('header [dt-eid=profile_button]'); if(p) p.setAttribute('dt-params','mod_id=navbar'); })()") { restored.countDown() }
        }
        assertTrue(restored.await(5,TimeUnit.SECONDS))
        compose.onNodeWithTag("wetv-account").performClick()
        val loginDeadline=SystemClock.elapsedRealtime()+20000
        var loginVisible=false
        while(SystemClock.elapsedRealtime()<loginDeadline && !loginVisible) {
            val loginResult=AtomicReference("")
            val loginDone=CountDownLatch(1)
            compose.runOnIdle {
                val view=findWebView(compose.activity.window.decorView)
                if(view==null) loginDone.countDown() else view.evaluateJavascript("Array.from(document.querySelectorAll('input[type=password]')).some(e => e.getClientRects().length>0)") { value -> loginResult.set(value.orEmpty());loginDone.countDown() }
            }
            loginDone.await(5,TimeUnit.SECONDS)
            loginVisible=loginResult.get()=="true"
            if(!loginVisible) Thread.sleep(500)
        }
        assertTrue("Official WeTV sign-in form should open even when initial account state is unknown, without entering credentials",loginVisible)
        compose.runOnIdle { findWebView(compose.activity.window.decorView)?.evaluateJavascript("document.querySelector('[class^=login_] [class*=modal__close]')?.click()",null) }

    }
    @Test fun longWeTVEpisodeRangesSurviveReturningFromPlayer() {
        val parsed=GlobalTrending.parse("""{"items":[{"provider":"wetv","originalId":"0qgqd4kcd9ajxrs","plays":3},{"provider":"netshort","originalId":"123456789","plays":2}]}""")
        assertTrue(parsed.size==2 && parsed[0].provider=="wetv" && parsed[1].provider=="netshort")
        assertTrue(!GlobalTrending.enabled(compose.activity))
        openNetshort()
        compose.onNodeWithText("NetShort · ",substring=true).performClick()
        compose.onNodeWithTag("platform-picker-list").performScrollToNode(hasText("WeTV",substring=false))
        compose.onNodeWithText("WeTV",substring=false).performClick()
        compose.waitUntil(timeoutMillis=60000) {compose.onAllNodesWithTag("wetv-featured").fetchSemanticsNodes().isNotEmpty()}
        compose.onNodeWithTag("catalog-list").performScrollToNode(hasTestTag("wetv-see-all-anime"))
        compose.onNodeWithTag("wetv-see-all-anime").performClick()
        compose.waitUntil(timeoutMillis=45000) {compose.onAllNodesWithText("Penakluk Bintang",substring=false).fetchSemanticsNodes().isNotEmpty()}
        compose.onNodeWithText("Penakluk Bintang",substring=false).performClick()
        compose.waitUntil(timeoutMillis=45000) {try {compose.onNodeWithTag("series-episode-list").performScrollToNode(hasTestTag("episode-ranges"));true} catch (_:AssertionError) {false}}
        compose.onNodeWithTag("episode-ranges").performScrollToNode(hasTestTag("episode-range-4"))
        compose.onNodeWithTag("episode-range-4").performClick()
        compose.onNodeWithTag("series-episode-list").performScrollToNode(hasTestTag("episode-row-201"))
        compose.onNodeWithTag("episode-row-201").performClick()
        compose.waitUntil(timeoutMillis=30000) {compose.onAllNodesWithTag("wetv-webview").fetchSemanticsNodes().isNotEmpty()}
        compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitUntil(timeoutMillis=45000) {try {compose.onNodeWithTag("series-episode-list").performScrollToNode(hasTestTag("episode-row-201"));true} catch (_:AssertionError) {false}}
        compose.onNodeWithTag("series-episode-list").performScrollToNode(hasTestTag("episode-row-201"))
        compose.onNodeWithTag("episode-row-201").assertIsDisplayed()
    }
    @Test fun liveCatalogOpensAnInAppDetailNotExternalBrowser() {
        openNetshort()
        compose.onNodeWithTag("catalog-list").performScrollToNode(hasText("NETSHORT · SHORT DRAMA"))
        compose.onAllNodesWithText("NETSHORT · SHORT DRAMA")[0].performClick()
        compose.onNodeWithText("Daftar episode").assertIsDisplayed()
    }
    @Test fun switchingProvidersShowsSeparateCatalog() {
        openNetshort()
        compose.onNodeWithText("NetShort · ", substring=true).performClick()
        compose.onNodeWithText("ShortMax", substring=false).performClick()
        compose.waitUntil(timeoutMillis = 30000) { compose.onAllNodesWithText("ShortMax · ", substring=true).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("catalog-list").performScrollToNode(hasText("SHORTMAX · SHORT DRAMA"))
        compose.onAllNodesWithText("SHORTMAX · SHORT DRAMA")[0].assertIsDisplayed()
    }
    private fun probeOfficialPlayer(provider: String) {
        openNetshort()
        compose.onNodeWithText("NetShort · ",substring=true).performClick()
        compose.onNodeWithTag("platform-picker-list").performScrollToNode(hasText("$provider",substring=false))
        compose.onNodeWithText("$provider",substring=false).performClick()
        compose.waitUntil(timeoutMillis=60000) { compose.onAllNodesWithText("$provider · ",substring=true).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("catalog-list").performScrollToNode(hasText("${provider.uppercase()} · SHORT DRAMA"))
        compose.onAllNodesWithText("${provider.uppercase()} · SHORT DRAMA")[0].performClick()
        compose.waitUntil(timeoutMillis=30000) { compose.onAllNodesWithTag("official-player").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("official-player").performClick()
        compose.onNodeWithTag("player-preparing").assertIsDisplayed()
        compose.waitUntil(timeoutMillis=30000) {
            var loaded=false
            compose.runOnIdle { loaded=findWebView(compose.activity.window.decorView)?.url?.startsWith("https://") == true }
            loaded
        }
        if (provider == "ReelShort") {
            SystemClock.sleep(10000)
            compose.runOnIdle { findWebView(compose.activity.window.decorView)?.evaluateJavascript("document.querySelector('a[href*=\"/episodes/\"]')?.click()",null) }
        }
        SystemClock.sleep(30000)
        val result=AtomicReference("")
        val done=CountDownLatch(1)
        compose.runOnIdle {
            val webView=findWebView(compose.activity.window.decorView)
            if(webView==null) done.countDown() else webView.evaluateJavascript("(() => { const v=document.querySelector('video');const p=document.querySelector('#player-video');const rect=p?.getBoundingClientRect();const vr=v?.getBoundingClientRect();let a=v,parents=[];for(let i=0;a&&i<6;i++,a=a.parentElement){let r=a.getBoundingClientRect();parents.push([a.tagName,String(a.className).slice(0,140),Math.round(r.width),Math.round(r.height),getComputedStyle(a).position]);}return JSON.stringify({focus:document.documentElement.classList.contains('cinvo-focus'),viewport:[innerWidth,innerHeight],parents,videoRectWidth:vr?.width||0,videoRectHeight:vr?.height||0,videos:document.querySelectorAll('video').length,width:v?.videoWidth||0,height:v?.videoHeight||0,time:v?.currentTime||0,paused:v?.paused??null,ready:v?.readyState??null,playerWidth:rect?.width||0,playerHeight:rect?.height||0,playerTop:rect?.top??null,scrollY:window.scrollY}); })()") { value -> result.set(value.orEmpty());done.countDown() }
        }
        assertTrue(done.await(5,TimeUnit.SECONDS))
        Log.i("CinvoOfficialProbe", "$provider ${result.get()}")
        assertTrue(result.get().isNotBlank())
        val parsed=org.json.JSONObject(org.json.JSONTokener(result.get()).nextValue() as String)
        if(provider=="ShortMax") assertTrue("ShortMax player container must be visible",parsed.optDouble("playerHeight") > 0)
        assertTrue("$provider video must have dimensions",parsed.optInt("width") > 0 && parsed.optInt("height") > 0 && parsed.optDouble("videoRectWidth") > 0 && parsed.optDouble("videoRectHeight") > 0)
        assertTrue("$provider video must advance",parsed.optDouble("time") >= 2)
        assertTrue("$provider player must enter focused view",parsed.optBoolean("focus"))
        assertTrue("$provider video must fill most of the screen",parsed.optDouble("videoRectHeight") >= parsed.getJSONArray("viewport").optDouble(1)*0.8)
        logPreparationState()
        compose.waitUntil(timeoutMillis=15000) { compose.onAllNodesWithTag("player-preparing").fetchSemanticsNodes().isEmpty() }
        assertOfficialBrandAndDonation()
        if(provider=="ReelShort") {
            val layout=AtomicReference("")
            val layoutDone=CountDownLatch(1)
            compose.runOnIdle {
                val view=findWebView(compose.activity.window.decorView)
                if(view==null) layoutDone.countDown() else view.evaluateJavascript("""(() => {
                    const hidden=e=>!!e && getComputedStyle(e).display==='none';
                    const nav=document.querySelector('[class*=Nav_navContainer]');
                    const promo=document.querySelector('div.sticky.bottom-0:has(img[alt="reelshort-logo"]):has(button)');
                    const footer=document.querySelector('footer[class*=Footer_footer]');
                    return !!document.getElementById('cinvo-official-layout') && hidden(nav) && hidden(promo) && hidden(footer) && !!document.querySelector('video');
                })()""") { value -> layout.set(value.orEmpty());layoutDone.countDown() }
            }
            assertTrue("ReelShort header, footer and app promo should be hidden without removing video",layoutDone.await(5,TimeUnit.SECONDS) && layout.get()=="true")
            var before=""
            compose.runOnIdle { before=android.net.Uri.parse(findWebView(compose.activity.window.decorView)?.url.orEmpty()).path.orEmpty() }
            compose.onNodeWithTag("reelshort-account").performClick()
            val limit=SystemClock.elapsedRealtime()+45000
            var loginVisible=false
            while(SystemClock.elapsedRealtime()<limit && !loginVisible) {
                val value=AtomicReference("");val latch=CountDownLatch(1)
                compose.runOnIdle {
                    val view=findWebView(compose.activity.window.decorView)
                    if(view==null) latch.countDown() else view.evaluateJavascript("location.pathname.includes('/login') && !!document.querySelector('[data-testid=mobile-login-modal]')") { result -> value.set(result.orEmpty());latch.countDown() }
                }
                latch.await(5,TimeUnit.SECONDS);loginVisible=value.get()=="true"
                if(!loginVisible) Thread.sleep(500)
            }
            assertTrue("The official ReelShort login must open in CINVO",loginVisible)
            compose.onNodeWithTag("reelshort-account").performClick()
            compose.waitUntil(timeoutMillis=45000) {
                var path=""
                compose.runOnIdle { path=android.net.Uri.parse(findWebView(compose.activity.window.decorView)?.url.orEmpty()).path.orEmpty() }
                path==before
            }
        }
    }
    @Test fun probeOfficialShortmaxPage() { probeOfficialPlayer("ShortMax") }
    @Test fun probeOfficialReelshortPage() { probeOfficialPlayer("ReelShort") }

    @Test fun shortmaxShowsEpisodeNumbersWithoutSourceEpisodeIds() {
        openNetshort()
        compose.onNodeWithText("NetShort · ", substring=true).performClick()
        compose.onNodeWithText("ShortMax", substring=false).performClick()
        compose.waitUntil(timeoutMillis = 30000) { compose.onAllNodesWithText("ShortMax · ", substring=true).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("catalog-list").performScrollToNode(hasText("SHORTMAX · SHORT DRAMA"))
        compose.onAllNodesWithText("SHORTMAX · SHORT DRAMA")[0].performClick()
        compose.waitUntil(timeoutMillis = 45000) { compose.onAllNodesWithText("Episode 1", substring=false).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Episode 1", substring=false).assertIsDisplayed()
    }
    @Test fun indonesianSourceVersionAndSubtitleAreSelected() {
        openNetshort()
        compose.onNodeWithText("Cari judul...").performTextInput("Dari Goblin Menjadi Dewa Abadi")
        compose.waitUntil(timeoutMillis = 20000) { compose.onAllNodesWithText("Dari Goblin Menjadi Dewa Abadi", substring = true).fetchSemanticsNodes().isNotEmpty() }
        compose.waitUntil(timeoutMillis = 20000) { compose.onAllNodesWithText("NETSHORT · SHORT DRAMA").fetchSemanticsNodes().isNotEmpty() }
        compose.onAllNodesWithText("NETSHORT · SHORT DRAMA")[0].performClick()
        compose.waitUntil(timeoutMillis = 45000) { compose.onAllNodesWithText("Dari Goblin Menjadi Dewa Abadi", substring = true).fetchSemanticsNodes().isNotEmpty() }
        compose.waitUntil(timeoutMillis = 45000) { compose.onAllNodesWithText("Versi Indonesia dari NetShort").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Versi Indonesia dari NetShort").assertIsDisplayed()
        compose.waitUntil(timeoutMillis = 30000) { compose.onAllNodesWithText("Episode 1", substring = false).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Episode 1", substring = false).performClick()
        compose.waitUntil(timeoutMillis = 45000) { showReelControls(); compose.onAllNodesWithText("Subtitle Bahasa Indonesia aktif").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Subtitle Bahasa Indonesia aktif").assertIsDisplayed()
        compose.onNodeWithContentDescription("Watermark CINVO").assertIsDisplayed()
        compose.onNodeWithContentDescription("Donasi untuk CINVO").assertIsDisplayed()
        val rootBounds = compose.onRoot().fetchSemanticsNode().boundsInRoot
        for (label in listOf("Watermark CINVO", "Donasi untuk CINVO")) {
            val bounds = compose.onNodeWithContentDescription(label).fetchSemanticsNode().boundsInRoot
            assertTrue("$label harus utuh di dalam layar", bounds.left >= rootBounds.left && bounds.top >= rootBounds.top && bounds.right <= rootBounds.right && bounds.bottom <= rootBounds.bottom)
        }
        compose.onNodeWithContentDescription("Donasi untuk CINVO").performClick()
        compose.onNodeWithText("Donasi CINVO").assertIsDisplayed()
        compose.onNodeWithText("✕").performClick()
        showReelControls()
        compose.onNodeWithText("CC", substring = false).performClick()
        compose.onNodeWithText("Matikan subtitle").assertIsDisplayed()
        compose.onNodeWithText("Matikan subtitle").performClick()
        compose.onNodeWithText("Subtitle belum aktif / tidak tersedia").assertIsDisplayed()
        showReelControls()
        compose.onNodeWithText("CC", substring = false).performClick()
        compose.onNodeWithText("Bahasa Indonesia", substring = true).performClick()
        compose.waitUntil(timeoutMillis = 15000) { showReelControls(); compose.onAllNodesWithText("Subtitle Bahasa Indonesia aktif").fetchSemanticsNodes().isNotEmpty() }
        showReelControls()
        compose.onNodeWithText("☷ Episode").performClick()
        compose.onNodeWithTag("reel-episode-list").performScrollToNode(hasText("Episode 2"))
        compose.onNodeWithText("Episode 2", substring = false).performClick()
        compose.waitUntil(timeoutMillis = 30000) { compose.onAllNodesWithText("NETSHORT  ·  Episode 2").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("reel-swipe-zone").performTouchInput { swipeUp() }
        compose.waitUntil(timeoutMillis = 30000) { compose.onAllNodesWithText("NETSHORT  ·  Episode 3").fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun playerControlsHideAndReturnWhenVideoTapped() {
        openNetshort()
        compose.onNodeWithText("Cari judul...").performTextInput("Dari Goblin Menjadi Dewa Abadi")
        compose.waitUntil(timeoutMillis=30000) { compose.onAllNodesWithText("NETSHORT · SHORT DRAMA").fetchSemanticsNodes().isNotEmpty() }
        compose.onAllNodesWithText("NETSHORT · SHORT DRAMA")[0].performClick()
        compose.waitUntil(timeoutMillis=45000) { compose.onAllNodesWithText("Episode 1",substring=false).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Episode 1",substring=false).performClick()
        compose.waitUntil(timeoutMillis=45000) {
            var playing=false
            compose.runOnIdle { playing=findReelPlayer(compose.activity.window.decorView)?.player?.isPlaying == true }
            playing
        }
        showReelControls()
        compose.onNodeWithTag("reel-controls-top").assertIsDisplayed()
        compose.waitUntil(timeoutMillis=20000) { compose.onAllNodesWithTag("reel-controls-top").fetchSemanticsNodes().isEmpty() }
        assertTrue(compose.onAllNodesWithTag("reel-controls-bottom").fetchSemanticsNodes().isEmpty())
        compose.onNodeWithContentDescription("Watermark CINVO").assertIsDisplayed()
        compose.onNodeWithContentDescription("Donasi untuk CINVO").assertIsDisplayed()
        compose.runOnIdle { findReelPlayer(compose.activity.window.decorView)?.performClick() }
        compose.waitUntil(timeoutMillis=5000) { compose.onAllNodesWithTag("reel-controls-top").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("reel-controls-bottom").assertIsDisplayed()
        compose.onNodeWithText("CC",substring=false).assertIsDisplayed()
    }

    @Test fun translationChoicesPersistAcrossEpisodes() {
        openNetshort()
        compose.onNodeWithText("Cari judul...").performTextInput("Dari Goblin Menjadi Dewa Abadi")
        compose.waitUntil(timeoutMillis=30000) { compose.onAllNodesWithText("NETSHORT · SHORT DRAMA").fetchSemanticsNodes().isNotEmpty() }
        compose.onAllNodesWithText("NETSHORT · SHORT DRAMA")[0].performClick()
        compose.waitUntil(timeoutMillis=45000) { compose.onAllNodesWithText("Episode 1",substring=false).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Episode 1",substring=false).performClick()
        compose.waitUntil(timeoutMillis=45000) { showReelControls();compose.onAllNodesWithText("CC",substring=false).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("CC",substring=false).performClick()
        compose.onNodeWithText("Terjemahkan teks di video").performClick()
        compose.onNodeWithText("Mulai",substring=false).performClick()
        showReelControls()
        compose.onNodeWithText("☷ Episode").performClick()
        compose.onNodeWithTag("reel-episode-list").performScrollToNode(hasText("Episode 2"))
        compose.onNodeWithText("Episode 2",substring=false).performClick()
        compose.waitUntil(timeoutMillis=45000) { showReelControls();compose.onAllNodesWithText("NETSHORT  ·  Episode 2").fetchSemanticsNodes().isNotEmpty() }
        compose.waitUntil(timeoutMillis=45000) { showReelControls();compose.onAllNodesWithText("CC",substring=false).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("CC",substring=false).performClick()
        compose.onNodeWithText("Matikan pembaca teks video").assertIsDisplayed()
        compose.waitUntil(timeoutMillis=30000) { compose.onAllNodesWithText("Terjemahkan subtitle bawaan").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Terjemahkan subtitle bawaan").performClick()
        compose.onNodeWithText("Mulai",substring=false).performClick()
        showReelControls()
        compose.onNodeWithText("☷ Episode").performClick()
        compose.onNodeWithTag("reel-episode-list").performScrollToNode(hasText("Episode 3"))
        compose.onNodeWithText("Episode 3",substring=false).performClick()
        compose.waitUntil(timeoutMillis=45000) { showReelControls();compose.onAllNodesWithText("NETSHORT  ·  Episode 3").fetchSemanticsNodes().isNotEmpty() }
        compose.waitUntil(timeoutMillis=45000) { showReelControls();compose.onAllNodesWithText("CC",substring=false).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("CC",substring=false).performClick()
        compose.onNodeWithText("Matikan terjemahan subtitle").assertIsDisplayed()
    }

    @Test fun videoEndingAutomaticallyAdvancesToNextEpisode() {
        openNetshort()
        compose.onNodeWithText("Cari judul...").performTextInput("Dari Goblin Menjadi Dewa Abadi")
        compose.waitUntil(timeoutMillis=30000) { compose.onAllNodesWithText("NETSHORT · SHORT DRAMA").fetchSemanticsNodes().isNotEmpty() }
        compose.onAllNodesWithText("NETSHORT · SHORT DRAMA")[0].performClick()
        compose.waitUntil(timeoutMillis=45000) { compose.onAllNodesWithText("Episode 1",substring=false).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Episode 1",substring=false).performClick()
        compose.waitUntil(timeoutMillis=45000) {
            var ready=false
            compose.runOnIdle { val player=findReelPlayer(compose.activity.window.decorView)?.player;ready=player?.isPlaying == true && player.duration > 3000 }
            ready
        }
        compose.waitUntil(timeoutMillis=15000) { compose.onAllNodesWithTag("player-preparing").fetchSemanticsNodes().isEmpty() }
        val original=AtomicReference<androidx.media3.common.Player?>()
        compose.runOnIdle {
            val player=findReelPlayer(compose.activity.window.decorView)?.player
            original.set(player)
            if(player!=null) player.seekTo((player.duration-1500).coerceAtLeast(0L))
        }
        compose.waitUntil(timeoutMillis=45000) {
            val screen=compose.onRoot().fetchSemanticsNode().boundsInRoot
            compose.onAllNodesWithTag("player-preparing").fetchSemanticsNodes().any { node -> val bounds=node.boundsInRoot;bounds.top<screen.bottom && bounds.bottom>screen.top && bounds.left<screen.right && bounds.right>screen.left }
        }
        compose.waitUntil(timeoutMillis=45000) {
            showReelControls()
            compose.onAllNodesWithText("NETSHORT  ·  Episode 2",substring=false).fetchSemanticsNodes().isNotEmpty()
        }
        compose.waitUntil(timeoutMillis=45000) {
            var progressing=false
            compose.runOnIdle {
                val player=findReelPlayer(compose.activity.window.decorView)?.player
                progressing=player != null && player !== original.get() && player.isPlaying && player.currentPosition > 2000
            }
            progressing
        }
        showReelControls()
        compose.onNodeWithText("NETSHORT  ·  Episode 2").assertIsDisplayed()
    }

    @Test fun flickreelsEpisodeTenPlaysInsideReel() {
        openNetshort()
        compose.onNodeWithText("NetShort · ", substring=true).performClick()
        compose.onNodeWithText("FlickReels", substring=false).performClick()
        compose.waitUntil(timeoutMillis = 30000) { compose.onAllNodesWithText("FlickReels · ", substring=true).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Cari judul...").performTextInput("Cinta Terkhianati")
        compose.waitUntil(timeoutMillis = 20000) { compose.onAllNodesWithText("Cinta Terkhianati", substring=true).fetchSemanticsNodes().size >= 2 }
        compose.onNodeWithText("FLICKREELS · SHORT DRAMA").performClick()
        compose.waitUntil(timeoutMillis = 30000) { compose.onAllNodesWithText("Episode 1", substring=false).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Episode 10"))
        compose.onNodeWithText("Episode 10", substring=false).performClick()
        compose.waitUntil(timeoutMillis = 45000) { compose.onAllNodesWithText("Memutar", substring=false).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("FLICKREELS  ·  Episode 10").assertIsDisplayed()
        showReelControls()
        compose.onNodeWithText("☷ Episode").performClick()
        compose.onNodeWithText("Daftar episode").assertIsDisplayed()
    }

    @Test fun uglyGirlEpisodeOneActuallyAdvancesInReel() {
        openNetshort()
        compose.onNodeWithText("NetShort · ", substring=true).performClick()
        compose.onNodeWithText("FlickReels", substring=false).performClick()
        compose.waitUntil(timeoutMillis = 30000) { compose.onAllNodesWithText("FlickReels · ", substring=true).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Cari judul...").performTextInput("Kebangkitan Gadis Jelek")
        compose.waitUntil(timeoutMillis = 20000) { compose.onAllNodesWithText("Kebangkitan Gadis Jelek", substring=true).fetchSemanticsNodes().size >= 2 }
        compose.onNodeWithText("FLICKREELS · SHORT DRAMA").performClick()
        compose.waitUntil(timeoutMillis = 30000) { compose.onAllNodesWithText("Episode 1", substring=false).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Episode 1", substring=false).performClick()
        compose.waitUntil(timeoutMillis = 45000) { compose.onAllNodesWithText("Memutar", substring=false).fetchSemanticsNodes().isNotEmpty() }
        fun findPlayer(view: View): PlayerView? {
            if (view is PlayerView) return view
            if (view is ViewGroup) for (i in 0 until view.childCount) { val found=findPlayer(view.getChildAt(i));if(found!=null)return found }
            return null
        }
        compose.waitUntil(timeoutMillis = 30000) {
            var position = 0L
            compose.runOnIdle { position = findPlayer(compose.activity.window.decorView)?.player?.currentPosition ?: 0L }
            position > 2000L
        }
        showReelControls()
        compose.onNodeWithText("FLICKREELS  ·  Episode 1").assertIsDisplayed()
    }

    @Test fun serealAutoTranslatedCaptionsAppearInPlayer() = verifyAutoCaption("Sereal+", "My L.A. Fireman", "SEREAL+ · SHORT DRAMA", "Inggris")
    @Test fun moboreelsAutoTranslatedCaptionsAppearInPlayer() = verifyAutoCaption("MoboReels", "Tawanan Cinta Sang Ratu Senjata", "MOBOREELS · SHORT DRAMA", "Mandarin")
    private fun verifyAutoCaption(provider: String, title: String, category: String, spokenLanguage: String) {
        openNetshort()
        compose.onNodeWithText("NetShort · ",substring=true).performClick()
        compose.onNodeWithTag("platform-picker-list").performScrollToNode(hasText(provider,substring=false))
        compose.onNodeWithText(provider,substring=false).performClick()
        compose.waitUntil(timeoutMillis=90000) { compose.onAllNodesWithText(provider + " · ",substring=true).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Cari judul...").performTextInput(title)
        compose.waitUntil(timeoutMillis=45000) { compose.onAllNodesWithText(category).fetchSemanticsNodes().isNotEmpty() }
        compose.onAllNodesWithText(category)[0].performClick()
        compose.waitUntil(timeoutMillis=45000) { compose.onAllNodesWithText("Episode 1",substring=false).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Episode 1",substring=false).performClick()
        compose.waitUntil(timeoutMillis=45000) { showReelControls(); compose.onAllNodesWithText("CC",substring=false).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("CC",substring=false).performClick()
        compose.onNodeWithText("Terjemahkan suara").performClick()
        compose.onNodeWithText(spokenLanguage + " (Vosk)", substring=true).performClick()
        compose.onNodeWithText("Mulai").performClick()

        fun findPlayer(view: View): PlayerView? {
            if (view is PlayerView) return view
            if (view is ViewGroup) for (i in 0 until view.childCount) { val found=findPlayer(view.getChildAt(i));if(found!=null)return found }
            return null
        }
        compose.runOnIdle { findPlayer(compose.activity.window.decorView)?.player?.pause() }
        compose.waitUntil(timeoutMillis=900000) {
            val ready=compose.onAllNodesWithText("Terjemahan otomatis siap.",substring=true).fetchSemanticsNodes().isNotEmpty()
            val failed=compose.onAllNodesWithText("gagal",substring=true).fetchSemanticsNodes().isNotEmpty() || compose.onAllNodesWithText("terhenti",substring=true).fetchSemanticsNodes().isNotEmpty() || compose.onAllNodesWithText("Tidak ada ucapan yang dikenali.",substring=true).fetchSemanticsNodes().isNotEmpty()
            ready || failed
        }
        compose.onNodeWithText("Terjemahan otomatis siap.",substring=true).assertIsDisplayed()
        val tag = compose.onNodeWithText("Terjemahan otomatis siap.",substring=true).fetchSemanticsNode().config.getOrNull(SemanticsProperties.TestTag).orEmpty()
        val parts=tag.removePrefix("caption-cue-").split("-")
        assertTrue("Tidak ada waktu subtitle yang valid: $tag", parts.size==2 && parts.all { it.toLongOrNull()!=null })
        val target=(parts[0].toLong()+parts[1].toLong())/2
        compose.runOnIdle { findPlayer(compose.activity.window.decorView)?.player?.seekTo(target) }
        compose.waitUntil(timeoutMillis=30000) { compose.onAllNodesWithTag("generated-caption").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("generated-caption").assertIsDisplayed()
    }

    @Test fun libraryShowsSavedAndHistoryTabsAndVersion() {
        compose.waitUntil(timeoutMillis=15000) { compose.onAllNodesWithTag("cinema-home").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Pustaka",substring=false).performClick()
        compose.onNodeWithTag("local-library").assertIsDisplayed()
        compose.onNodeWithText("Riwayat tonton",substring=true).performClick()
        compose.onNodeWithText("CINVO Beta  v0.3.0").assertIsDisplayed()
    }

    @Test fun reelshortRemainsSearchableOnlyInArchive() {
        openNetshort()
        compose.onNodeWithText("NetShort · ",substring=true).performClick()
        compose.onNodeWithTag("platform-picker-list").performScrollToNode(hasText("ReelShort",substring=false))
        compose.onNodeWithText("ReelShort",substring=false).performClick()
        compose.waitUntil(timeoutMillis=60000) { compose.onAllNodesWithText("ReelShort · ",substring=true).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("catalog-list").performScrollToNode(hasText("REELSHORT · SHORT DRAMA"))
        compose.onAllNodesWithText("REELSHORT · SHORT DRAMA")[0].assertIsDisplayed()
    }

}
