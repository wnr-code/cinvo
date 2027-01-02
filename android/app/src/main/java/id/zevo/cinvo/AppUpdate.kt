package id.zevo.cinvo

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlin.coroutines.coroutineContext

internal sealed interface UpdateCheck { data class Success(val update:AvailableUpdate?):UpdateCheck; data object Failure:UpdateCheck; data object Unsupported:UpdateCheck }

internal data class AvailableUpdate(val versionCode:Long,val versionName:String,val size:Long,val sha256:String,val notes:String,val path:String,val required:Boolean = false)

/** ARM64 sideload updates only. Metadata and downloads stay on CINVO's HTTPS origin. */
internal object AppUpdate {
    private const val origin="https://cinvo.zevo.biz.id"
    private const val maxApk=250_000_000L
    private val channel get()=if(BuildConfig.DEBUG) "beta-debug" else "stable-github"
    private val root get()="/api/v1/updates/android/$channel/arm64-v8a"

    fun parse(json:String, currentVersion:Long, expectedRoot:String):AvailableUpdate? {
        if(json.length>4096)return null
        return try {
            val o=JSONObject(json)
            if(!o.optBoolean("available",false))return null
            val code=o.getLong("versionCode")
            val name=o.getString("versionName")
            val size=o.getLong("size")
            val hash=o.getString("sha256")
            val notes=o.getString("notes")
            val path=o.getString("downloadPath")
            if(code<=currentVersion || code>2_100_000_000L || !name.matches(Regex("^[0-9]{1,4}(?:\\.[0-9]{1,4}){1,3}(?:[-+][A-Za-z0-9.-]{1,20})?$")) || size !in 1..maxApk || !hash.matches(Regex("[a-f0-9]{64}")) || notes.length>500 || notes.any { it.code<32 && it !in "\n\r\t" } || path!="$expectedRoot/$code/apk")return null
            AvailableUpdate(code,name,size,hash,notes,path,o.optBoolean("required",false))
        } catch (_:Exception) { null }
    }
    private fun connection(path:String)= (URL(origin+path).openConnection() as HttpURLConnection).apply {
        connectTimeout=10000;readTimeout=30000;instanceFollowRedirects=false;useCaches=false
    }
    suspend fun check():UpdateCheck = withContext(Dispatchers.IO) {
        if(!Build.SUPPORTED_ABIS.contains("arm64-v8a"))return@withContext UpdateCheck.Unsupported
        var c:HttpURLConnection?=null
        try {
            c=connection(root);if(c.responseCode!=200)return@withContext UpdateCheck.Failure
            val bytes=c.inputStream.use { input ->
                val out=java.io.ByteArrayOutputStream();val buf=ByteArray(1024)
                while(true) { coroutineContext.ensureActive();val n=input.read(buf);if(n<0)break;if(out.size()+n>4096)return@withContext UpdateCheck.Failure;out.write(buf,0,n) }
                out.toByteArray()
            }
            val raw=bytes.toString(Charsets.UTF_8)
            val json=JSONObject(raw)
            // Only an explicitly valid publication proves that the update
            // policy service is ready. A missing/disabled manifest fails closed.
            if(json.opt("policyReady")!=true)return@withContext UpdateCheck.Failure
            val published=parse(raw,0,root) ?: return@withContext UpdateCheck.Failure
            UpdateCheck.Success(published.takeIf { it.versionCode>BuildConfig.VERSION_CODE.toLong() })
        } catch (cancelled:kotlinx.coroutines.CancellationException) { throw cancelled }
          catch (_:Exception) { UpdateCheck.Failure } finally { c?.disconnect() }
    }
    suspend fun download(context:Context, update:AvailableUpdate, progress:(Long,Long)->Unit):File = withContext(Dispatchers.IO) {
        require(update.path=="$root/${update.versionCode}/apk" && update.size in 1..maxApk)
        val dir=File(context.cacheDir,"cinvo-updates").apply { mkdirs() }
        val partial=File(dir,"update.partial");val complete=File(dir,"cinvo-update.apk")
        partial.delete();complete.delete()
        var c:HttpURLConnection?=null
        try {
            c=connection(update.path);check(c.responseCode==200) { "download_failed" }
            val length=c.contentLengthLong
            check(length<0 || length==update.size) { "size_mismatch" }
            val digest=MessageDigest.getInstance("SHA-256");var count=0L;var reported=0L
            c.inputStream.use { input -> partial.outputStream().use { out ->
                val buf=ByteArray(32768)
                while(true) {
                    coroutineContext.ensureActive();val n=input.read(buf);if(n<0)break
                    count+=n;check(count<=update.size && count<=maxApk) { "too_large" }
                    digest.update(buf,0,n);out.write(buf,0,n)
                    if(count-reported>=262144 || count==update.size) { progress(count,update.size);reported=count }
                }
            } }
            check(count==update.size) { "size_mismatch" }
            val hash=digest.digest().joinToString("") { "%02x".format(it.toInt() and 255) }
            check(hash==update.sha256) { "checksum_mismatch" }
            verifyPackage(context,partial,update.versionCode)
            check(partial.renameTo(complete)) { "save_failed" }
            complete
        } finally { c?.disconnect();partial.delete() }
    }
    @Suppress("DEPRECATION")
    private fun verifyPackage(context:Context,file:File,version:Long) {
        val pm=context.packageManager
        val flag=if(Build.VERSION.SDK_INT>=28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
        val candidate=pm.getPackageArchiveInfo(file.absolutePath,flag) ?: error("invalid_apk")
        val installed=pm.getPackageInfo(context.packageName,flag)
        val candidateCode=if(Build.VERSION.SDK_INT>=28)candidate.longVersionCode else candidate.versionCode.toLong()
        check(candidate.packageName==context.packageName && candidateCode==version && candidateCode>BuildConfig.VERSION_CODE) { "wrong_package_or_version" }
        fun signers(info:PackageInfo):Set<String> {
            val list=if(Build.VERSION.SDK_INT>=28)info.signingInfo?.apkContentsSigners else info.signatures
            return list.orEmpty().map { sig -> sig.toByteArray().joinToString("") { "%02x".format(it.toInt() and 255) } }.toSet()
        }
        val current=signers(installed);val next=signers(candidate)
        check(current.isNotEmpty() && current==next) { "signer_mismatch" }
        // Android's package installer independently checks the APK signature during installation.
    }
}
