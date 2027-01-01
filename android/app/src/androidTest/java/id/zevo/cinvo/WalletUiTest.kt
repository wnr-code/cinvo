package id.zevo.cinvo

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onNode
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
}
