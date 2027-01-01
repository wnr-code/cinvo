package id.zevo.cinvo

import android.graphics.Bitmap
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter

/** Render only a bounded QRIS payload returned by the CINVO backend. */
internal fun createQrisBitmap(payload:String,size:Int=600):Bitmap {
    require(size in 200..1200)
    require(payload.length in 20..2000 && payload.startsWith("000201") && payload.all {it.code in 0x20..0x7e})
    val matrix=QRCodeWriter().encode(payload,BarcodeFormat.QR_CODE,size,size,mapOf(EncodeHintType.MARGIN to 4))
    val pixels=IntArray(matrix.width*matrix.height){index ->if(matrix[index%matrix.width,index/matrix.width])android.graphics.Color.BLACK else android.graphics.Color.WHITE}
    return Bitmap.createBitmap(matrix.width,matrix.height,Bitmap.Config.ARGB_8888).apply{setPixels(pixels,0,matrix.width,0,0,matrix.width,matrix.height)}
}
