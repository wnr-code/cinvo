package id.zevo.cinvo

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.json.JSONObject
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReportQueueTest {
    @Test fun reportPayloadContainsOnlyValidJsonFields() {
        val payload=JSONObject(String(Diagnostics.reportPayload("android_wetv_video_failure","login","0.3.0"),Charsets.UTF_8))
        assertEquals("android_wetv_video_failure",payload.getString("event"))
        assertEquals("0.3.0",payload.getString("version"))
        assertEquals("login",payload.getString("stage"))
        assertEquals(3,payload.length())
        val withoutStage=JSONObject(String(Diagnostics.reportPayload("android_crash",null,"0.3.0"),Charsets.UTF_8))
        assertEquals(2,withoutStage.length())
        assertFalse(withoutStage.has("stage"))
    }
    @Test fun versionsIdentifyBuildAndLegacyQueueIsNotMisattributed() {
        assertEquals("0.3.0-debug",Diagnostics.reportVersion("0.3.0",true))
        assertEquals("0.3.0-release",Diagnostics.reportVersion("0.3.0",false))
        assertEquals("0.3.0-beta.debug",Diagnostics.reportVersion("0.3.0-beta",true))
        assertEquals("0.0-unknown",Diagnostics.reportVersion("not-a-version",true))
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val prefs=context.getSharedPreferences("cinvo_diagnostics",0)
        val backup=prefs.all
        try {
            prefs.edit().clear().putStringSet("pending",setOf("android_image_failure")).commit()
            assertEquals("0.0-unknown",Diagnostics.pendingVersion(context,"android_image_failure"))
            prefs.edit().putString("version_android_image_failure","0.3.0-debug").commit()
            assertEquals("0.3.0-debug",Diagnostics.pendingVersion(context,"android_image_failure"))
            Diagnostics.delivered(context,"android_image_failure")
            assertFalse(prefs.contains("version_android_image_failure"))
        } finally {
            val edit=prefs.edit().clear()
            for((k,v) in backup) when(v) { is Boolean->edit.putBoolean(k,v);is Long->edit.putLong(k,v);is String->edit.putString(k,v);is Set<*>->edit.putStringSet(k,v.filterIsInstance<String>().toSet()) }
            edit.commit()
        }
    }
    @Test fun queueStoresOnlyCategoriesAndRemovesOnlyDeliveredItem() {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val prefs=context.getSharedPreferences("cinvo_diagnostics",0)
        val backup=prefs.all
        try {
            prefs.edit().clear().putBoolean("pending_crash",true).putStringSet("pending",setOf("android_crash","android_caption_failure","untrusted_value")).commit()
            assertEquals(setOf("android_crash","android_caption_failure"),Diagnostics.pending(context))
            Diagnostics.delivered(context,"android_crash")
            assertEquals(setOf("android_caption_failure"),Diagnostics.pending(context))
            assertFalse(prefs.getBoolean("pending_crash",false))
            assertTrue(prefs.getLong("last_android_crash",0)>0)
        } finally {
            val edit=prefs.edit().clear()
            for((k,v) in backup) when(v) { is Boolean->edit.putBoolean(k,v);is Long->edit.putLong(k,v);is String->edit.putString(k,v);is Set<*>->edit.putStringSet(k,v.filterIsInstance<String>().toSet()) }
            edit.commit()
        }
    }
}
