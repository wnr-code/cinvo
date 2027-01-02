package id.zevo.cinvo

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class AppUpdateUiTest {
    @get:Rule val compose=createComposeRule()
    private val info=AvailableUpdate(11,"0.3.9",10485760,"a".repeat(64),"Perbaikan","/unused")
    @Test fun requiredHasAnimationAndCannotBeDismissedByLater() {
        var confirm=false
        compose.setContent { AppUpdateDialog(info.copy(required=true),true,false,0f,"",false,onDismiss={},onConfirm={confirm=true}) }
        compose.onNodeWithTag("app-update-animation").assertIsDisplayed()
        compose.onNodeWithText("PEMBARUAN DIPERLUKAN").assertIsDisplayed()
        compose.onNodeWithTag("app-update-later").assertDoesNotExist()
        compose.onNodeWithTag("app-update-confirm").performScrollTo().performClick()
        compose.runOnIdle { assertTrue(confirm) }
    }
    @Test fun optionalCanBeDismissedAndShowsVersion() {
        var dismissed=false
        compose.setContent { AppUpdateDialog(info,true,false,0f,"",false,onDismiss={dismissed=true},onConfirm={}) }
        compose.onNodeWithText("Versi 0.3.9  •  10.0 MiB").assertIsDisplayed()
        compose.onNodeWithTag("app-update-later").performScrollTo().performClick()
        compose.runOnIdle { assertTrue(dismissed) }
    }
    @Test fun downloadProgressAndErrorRemainVisible() {
        compose.setContent { AppUpdateDialog(info.copy(required=true),true,true,.5f,"Koneksi gagal",false,onDismiss={},onConfirm={}) }
        compose.onNodeWithTag("app-update-progress").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Menyiapkan pembaruan").assertIsDisplayed()
        compose.onNodeWithText("50%").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Koneksi gagal").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("app-update-confirm").performScrollTo().assertIsNotEnabled()
    }
    @Test fun installGuideIsClearlyIllustrativeAndRequiresExplicitChoice() {
        var continued=false;var closed=false
        compose.setContent { InstallPermissionGuide(true,true,onClose={closed=true},onContinue={continued=true}) }
        compose.onNodeWithTag("install-guide-example").assertIsDisplayed()
        compose.onNodeWithText("CONTOH ILUSTRASI • BUKAN LAYAR SISTEM").assertIsDisplayed()
        compose.onNodeWithTag("install-guide-settings").performScrollTo().performClick()
        compose.runOnIdle { assertTrue(continued);assertFalse(closed) }
    }
    @Test fun practiceDoesNotOpenSystemSettings() {
        var continued=false
        compose.setContent { InstallPermissionGuide(true,true,onClose={},onContinue={continued=true}) }
        compose.onNodeWithTag("install-guide-practice").performScrollTo().performClick()
        compose.onNodeWithTag("install-practice-continue").performScrollTo().performClick()
        compose.onNodeWithTag("install-practice-result").performScrollTo().assertIsDisplayed()
        compose.runOnIdle { assertFalse(continued) }
    }
    @Test fun installGuideCanBeCancelled() {
        var continued=false;var closed=false
        compose.setContent { InstallPermissionGuide(true,true,onClose={closed=true},onContinue={continued=true}) }
        compose.onNodeWithTag("install-guide-close").performScrollTo().performClick()
        compose.runOnIdle { assertTrue(closed);assertFalse(continued) }
    }
    @Test fun offlineCheckBlocksAndOffersRetry() {
        var retry=false
        compose.setContent { UpdateCheckGate(true,false,false,onRetry={retry=true}) }
        compose.onNodeWithTag("update-check-gate").assertIsDisplayed()
        compose.onNodeWithText("Belum bisa memeriksa update").assertIsDisplayed()
        compose.onNodeWithTag("update-check-retry").performClick()
        compose.runOnIdle { assertTrue(retry) }
    }
    @Test fun requiredFlagCannotBypassMetadataValidation() {
        val root="/api/v1/updates/android/stable-github/arm64-v8a"
        val json=JSONObject().put("available",true).put("versionCode",11).put("versionName","0.3.9")
            .put("size",123).put("sha256","a".repeat(64)).put("notes","").put("downloadPath","$root/11/apk")
        assertFalse(AppUpdate.parse(json.toString(),10,root)!!.required)
        json.put("required",true)
        assertTrue(AppUpdate.parse(json.toString(),10,root)!!.required)
        json.put("downloadPath","https://evil.example/apk")
        assertNull(AppUpdate.parse(json.toString(),10,root))
    }
}
