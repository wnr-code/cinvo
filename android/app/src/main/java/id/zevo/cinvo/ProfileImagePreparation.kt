package id.zevo.cinvo

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

/**
 * Local-only image preparation; no upload occurs here. Re-encoding removes EXIF
 * and other metadata. The server must independently validate uploaded bytes.
 */
internal suspend fun prepareProfileImage(resolver:ContentResolver,uri:Uri):ByteArray = withContext(Dispatchers.IO) {
    require(uri.scheme==ContentResolver.SCHEME_CONTENT) { "Unsupported image source" }
    val source=resolver.openInputStream(uri)?.use { input ->
        val output=ByteArrayOutputStream();val buffer=ByteArray(16*1024)
        while(true){val n=input.read(buffer);if(n<0)break;require(output.size()+n<=10*1024*1024){"Image is too large"};output.write(buffer,0,n)}
        output.toByteArray()
    } ?: error("Image unavailable")
    val bounds=BitmapFactory.Options().apply {inJustDecodeBounds=true}
    BitmapFactory.decodeByteArray(source,0,source.size,bounds)
    require(bounds.outWidth in 1..20000 && bounds.outHeight in 1..20000) { "Invalid image dimensions" }
    var sample=1
    while(bounds.outWidth/sample>1024 || bounds.outHeight/sample>1024)sample*=2
    val decoded=BitmapFactory.decodeByteArray(source,0,source.size,BitmapFactory.Options().apply {inSampleSize=sample}) ?: error("Invalid image")
    val orientation=try {ExifInterface(ByteArrayInputStream(source)).getAttributeInt(ExifInterface.TAG_ORIENTATION,ExifInterface.ORIENTATION_NORMAL)}catch(_:Exception){ExifInterface.ORIENTATION_NORMAL}
    val matrix=Matrix().apply {
        when(orientation){
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> setScale(-1f,1f)
            ExifInterface.ORIENTATION_ROTATE_180 -> setRotate(180f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> setScale(1f,-1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {setRotate(90f);postScale(-1f,1f)}
            ExifInterface.ORIENTATION_ROTATE_90 -> setRotate(90f)
            ExifInterface.ORIENTATION_TRANSVERSE -> {setRotate(-90f);postScale(-1f,1f)}
            ExifInterface.ORIENTATION_ROTATE_270 -> setRotate(-90f)
        }
    }
    val oriented=Bitmap.createBitmap(decoded,0,0,decoded.width,decoded.height,matrix,true)
    val scale=minOf(1f,512f/maxOf(oriented.width,oriented.height))
    val image=if(scale<1f)Bitmap.createScaledBitmap(oriented,maxOf(1,(oriented.width*scale).toInt()),maxOf(1,(oriented.height*scale).toInt()),true) else oriented
    var result:ByteArray?=null
    for(quality in listOf(88,78,68,58,48)) {
        val out=ByteArrayOutputStream();check(image.compress(Bitmap.CompressFormat.JPEG,quality,out))
        if(out.size()<=256*1024){result=out.toByteArray();break}
    }
    requireNotNull(result) { "Unable to prepare image" }
}
