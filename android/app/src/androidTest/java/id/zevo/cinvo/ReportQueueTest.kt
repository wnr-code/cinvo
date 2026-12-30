package id.zevo.cinvo

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReportQueueTest {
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
