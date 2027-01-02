package id.zevo.cinvo

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

/** Kept inside the existing player composition so opening comments never recreates the player. */
@Composable internal fun BoxScope.PlayerDiscussionOverlay(
    indonesian:Boolean,account:CinvoAccount,provider:String,titleKey:String,title:String,
    onClose:()->Unit,onLogin:()->Unit,transport:DiscussionTransport?=null
) {
    var walletOpen by remember { mutableStateOf(false) }
    BackHandler { if(walletOpen) walletOpen=false else onClose() }
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha=.45f)).clickable {onClose()}.testTag("player-discussion-scrim"))
    Surface(Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(.72f).testTag("player-discussion-sheet"),shape=RoundedCornerShape(topStart=24.dp,topEnd=24.dp),color=Color(0xFF0D0B16)) {
        if(walletOpen) CinvoWalletRoute(indonesian,account,onBack={walletOpen=false},onLogin=onLogin)
        else if(transport==null) CinvoDiscussionScreen(indonesian,account,provider,titleKey,title,onBack=onClose,onLogin=onLogin,onTopUp={walletOpen=true})
        else CinvoDiscussionScreen(indonesian,account,provider,titleKey,title,onBack=onClose,onLogin=onLogin,onTopUp={walletOpen=true},transport=transport)
    }
}
