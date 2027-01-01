package id.zevo.cinvo

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.test.platform.app.InstrumentationRegistry
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import org.junit.Assert.assertTrue
import java.util.concurrent.atomic.AtomicInteger
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class WalletUiTest {
    @get:Rule val compose=createComposeRule()
    @Test fun walletShowsVerifiedBalanceAndSeparateBadges() {
        var picked:String?=null
        compose.setContent {
            CinvoWalletScreen(true,WalletViewState(balance=50,packages=listOf(WalletPack("mini",10000,50)),hasCoinCrown=true,donationTier="silver",salesAvailable=true),onBack={},onSelectPack={picked=it.id},onResumeOrder={},onRetry={})
        }
        compose.onNodeWithTag("wallet-balance").assertIsDisplayed()
        compose.onNodeWithText("Aktif · identitas pembeli Coin").assertIsDisplayed()
        compose.onNode(hasScrollAction()).performScrollToNode(hasTestTag("donation-badge"))
        compose.onNodeWithTag("donation-badge").assertIsDisplayed()
        compose.onNode(hasScrollAction()).performScrollToNode(hasTestTag("wallet-pack-mini"))
        compose.onNodeWithTag("wallet-pack-mini").performClick()
        compose.runOnIdle{assertEquals("mini",picked)}
    }
    @Test fun coverChoiceUpdatesWithoutPretendingToUpload() {
        var selected="aurora"
        compose.setContent {
            var state by androidx.compose.runtime.remember { mutableStateOf(ProfileEditorState(displayName="Nama")) }
            CinvoProfileEditor(true,state,onBack={},onName={state=state.copy(displayName=it)},onCover={selected=it;state=state.copy(coverId=it)},onChooseAvatar={},onSave={})
        }
        compose.onNodeWithTag("profile-cover-ocean").performScrollTo().performClick()
        compose.runOnIdle{assertEquals("ocean",selected)}
    }
    @Test fun walletReactsToSessionCreatedWhileLoginDialogIsOpen() {
        val session=CinvoSessionState()
        val account=CinvoAccount(InstrumentationRegistry.getInstrumentation().targetContext,session)
        compose.setContent { CinvoWalletRoute(true,account,onBack={},onLogin={}) }
        compose.onNodeWithText("Masuk ke CINVO untuk melihat saldo dan transaksi.").assertIsDisplayed()
        compose.runOnIdle { session.token="a".repeat(43) }
        compose.waitUntil(timeoutMillis=10000) { compose.onAllNodesWithText("Masuk ke CINVO untuk melihat saldo dan transaksi.").fetchSemanticsNodes().isEmpty() }
        compose.onNodeWithText("Dompet Coin").assertIsDisplayed()
    }

    @Test fun pendingOrderWatcherKeepsCheckingWithoutQrDialogAndResumes() {
        lateinit var owner:LifecycleOwner
        lateinit var lifecycle:LifecycleRegistry
        val checks=AtomicInteger(0)
        compose.runOnIdle {
            owner=object:LifecycleOwner { override val lifecycle:Lifecycle get()=lifecycleRegistry }
            lifecycle=LifecycleRegistry(owner)
            lifecycleRegistry=lifecycle
            lifecycle.currentState=Lifecycle.State.STARTED
        }
        compose.setContent { ObservePendingCoinOrder("session","order",owner,50) { checks.incrementAndGet() } }
        compose.waitUntil(5000) { checks.get()>=2 }
        compose.runOnIdle { lifecycle.currentState=Lifecycle.State.CREATED }
        val stopped=checks.get()
        Thread.sleep(200)
        compose.runOnIdle { assertEquals(stopped,checks.get());lifecycle.currentState=Lifecycle.State.STARTED }
        compose.waitUntil(5000) { checks.get()>stopped }
        compose.runOnIdle { assertTrue(checks.get()>stopped) }
    }
    private lateinit var lifecycleRegistry:LifecycleRegistry

    @Test fun checkoutDraftShowsAccuratePackAndUnmodifiedQr() {
        val qr=createQrisBitmap("0002010102122668001234567890",250)
        var changed=false
        compose.setContent { CoinCheckoutSheet(true,10,2000,qr,"Menunggu pembayaran",null,false,onSave={},onCheck={},onChange={changed=true},onClose={}) }
        compose.onNodeWithTag("checkout-price").assertIsDisplayed()
        compose.onNodeWithText("Rp2.000").assertIsDisplayed()
        compose.onNodeWithTag("checkout-qr").assertIsDisplayed()
        compose.onNodeWithTag("checkout-change").performScrollTo().performClick()
        compose.runOnIdle { assertTrue(changed) }
    }

    @Test fun expiryTimeIsNotGuessedFromInvalidProviderValue() {
        assertTrue(formatCheckoutExpiry("2027-01-01T12:30:00.000Z",true)?.startsWith("Batas bayar: ")==true)
        assertEquals(null,formatCheckoutExpiry("invalid",true))
        assertEquals(null,formatCheckoutExpiry("2027-99-99T99:99:99Z",true))
    }

}
