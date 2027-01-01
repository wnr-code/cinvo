package id.zevo.cinvo

import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import java.util.UUID
import com.google.zxing.BinaryBitmap
import com.google.zxing.MultiFormatReader
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer

class PendingStoresTest {
    @Test fun commentOutboxIsDurableIsolatedAndDoesNotOverwriteDifferentAttempt() {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val provider="test-provider";val title=UUID.randomUUID().toString()
        val first=PendingComment(UUID.randomUUID().toString(),"private pending text")
        val a=PendingCommentStore(context);val b=PendingCommentStore(context)
        assertNull(a.load(provider,title));a.save(provider,title,first)
        assertEquals(first,b.load(provider,title));assertNull(b.load(provider,title+"other"))
        try {b.save(provider,title,PendingComment(UUID.randomUUID().toString(),"different"));fail("must reject overwrite")}catch(_:IllegalStateException){}
        try {b.remove(provider,title,PendingComment(UUID.randomUUID().toString(),"other"));fail("must reject different owner")}catch(_:IllegalStateException){}
        assertEquals(first,a.load(provider,title));b.remove(provider,title,first);assertNull(a.load(provider,title))
    }
    @Test fun qrisRenderingIsBoundedAndHasQuietZone() {
        val image=createQrisBitmap("0002010102122668001234567890",250)
        assertEquals(250,image.width);assertEquals(250,image.height)
        assertEquals(android.graphics.Color.WHITE,image.getPixel(0,0))
        val pixels=IntArray(image.width*image.height)
        image.getPixels(pixels,0,image.width,0,0,image.width,image.height)
        val result=MultiFormatReader().decode(BinaryBitmap(HybridBinarizer(RGBLuminanceSource(image.width,image.height,pixels))))
        assertEquals("0002010102122668001234567890",result.text)
        try {createQrisBitmap("<svg>invalid</svg>");fail("must reject invalid QRIS")}catch(_:IllegalArgumentException){}
    }
    @Test fun coinOutboxRefusesToReplaceUnresolvedOrder() {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val a=PendingCoinOrderStore(context);val old=a.load();if(old!=null)a.remove(old)
        val first=PendingCoinOrder(UUID.randomUUID().toString(),"mini")
        a.save(first);assertEquals(first,PendingCoinOrderStore(context).load())
        try {a.save(PendingCoinOrder(UUID.randomUUID().toString(),"plus"));fail("must reject overwrite")}catch(_:IllegalStateException){}
        assertEquals(first,a.load());a.remove(first);assertNull(a.load())
    }
}
