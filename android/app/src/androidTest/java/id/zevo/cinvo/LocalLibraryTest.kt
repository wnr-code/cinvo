package id.zevo.cinvo

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LocalLibraryTest {
    @Test fun storesAndDeletesPerProviderWithoutVideoUrls() {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val prefs=context.getSharedPreferences("cinvo_library",0)
        prefs.edit().clear().commit()
        try {
            val store=LocalLibrary(context)
            val a=LibraryEntry("netshort","1","Judul","https://netshort.com/episode/example-1",null)
            val b=LibraryEntry("moboreels","1","Judul","https://www.moboreels.com/drama/example-1",null,3)
            store.add("saved",a);store.add("saved",b);store.add("saved",a)
            assertEquals(listOf("netshort","moboreels"),store.read("saved").map{it.provider})
            store.add("history",b);assertEquals(3,LocalLibrary(context).read("history").single().episode)
            store.remove("saved","netshort","1");assertEquals("moboreels",store.read("saved").single().provider)
            assertFalse(prefs.getString("history","")!!.contains("playbackUrl"))
        } finally { prefs.edit().clear().commit() }
    }
}
