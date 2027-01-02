package id.zevo.cinvo
import android.graphics.Bitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class CinvoModerationUiTest {
 @get:Rule val compose=createComposeRule()
 @Test fun rejectedCommentRequiresConfirmationAndRefundMessage() {
  var calls=0;var decision:Boolean?=null
  val api=object:ModerationTransport {
   override suspend fun isModerator(token:String)=true
   override suspend fun pending(token:String,avatar:Boolean,published:Boolean)=if(avatar) emptyList() else listOf(ModerationItem("12345678-1234-4234-8234-123456789abc","Nadia","Komentar uji","moboreels · cerita",false))
   override suspend fun preview(token:String,id:String):Bitmap?=null
   override suspend fun decide(token:String,item:ModerationItem,approve:Boolean){calls++;decision=approve}
  }
  compose.setContent{CinvoModerationScreen(true,"a".repeat(43),{},api)}
  compose.waitUntil(15000){compose.onAllNodes(hasText("Tolak + refund")).fetchSemanticsNodes().isNotEmpty()}
  compose.onNodeWithText("Tolak + refund").performScrollTo().performClick()
  compose.onNodeWithText("Komentar ditolak sebelum tayang. 10 Coin dikembalikan otomatis.").assertIsDisplayed()
  compose.runOnIdle{assertEquals(0,calls)}
  compose.onNodeWithText("Konfirmasi").performClick()
  compose.waitUntil(15000){calls==1};compose.runOnIdle{assertEquals(false,decision)}
 }
}
