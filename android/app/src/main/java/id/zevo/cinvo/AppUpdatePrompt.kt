package id.zevo.cinvo

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

/** User-visible prompt; installation is always handed to the Android system installer. */
@Composable internal fun AppUpdatePrompt(indonesian:Boolean) {
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    var update by remember { mutableStateOf<AvailableUpdate?>(null) }
    var downloaded by remember { mutableStateOf<File?>(null) }
    var downloading by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(0f) }
    var error by remember { mutableStateOf("") }
    var job by remember { mutableStateOf<Job?>(null) }
    val permission=rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { }
    fun text(id:String,en:String)=if(indonesian)id else en
    fun dismiss() { job?.cancel();job=null;downloading=false;downloaded?.delete();downloaded=null;update=null;error="" }
    fun install(file:File) {
        try {
            if(Build.VERSION.SDK_INT>=26 && !context.packageManager.canRequestPackageInstalls()) {
                error=text("Izinkan CINVO menginstal aplikasi di pengaturan, lalu kembali dan ketuk Instal lagi.","Allow CINVO to install apps in settings, then return and tap Install again.")
                permission.launch(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:${context.packageName}")))
            } else {
                val uri=FileProvider.getUriForFile(context,context.packageName+".updates",file)
                val intent=Intent(Intent.ACTION_VIEW).setDataAndType(uri,"application/vnd.android.package-archive").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                context.startActivity(intent)
            }
        } catch (_:ActivityNotFoundException) { error=text("Penginstal Android tidak tersedia.","Android installer is unavailable.") }
          catch (_:Exception) { error=text("Penginstal tidak dapat dibuka. Coba lagi.","Could not open the installer. Try again.") }
    }
    LaunchedEffect(Unit) {
        delay(4000)
        update=AppUpdate.check()
    }
    val info=update ?: return
    AlertDialog(
        modifier=Modifier.testTag("app-update-dialog"),
        onDismissRequest={ if(!downloading)dismiss() },
        title={Text(text("Pembaruan CINVO tersedia","CINVO update available"))},
        text={Column {
            Text(text("Versi ","Version ")+info.versionName+" · "+String.format(java.util.Locale.ROOT,"%.1f MiB",info.size/1048576.0))
            if(info.notes.isNotBlank()) {Spacer(Modifier.height(8.dp));Text(info.notes)}
            Spacer(Modifier.height(8.dp))
            Text(text("Unduh di CINVO. Android akan meminta persetujuan sebelum memasang pembaruan.","Download in CINVO. Android will ask for your approval before installing."))
            if(downloading) { Spacer(Modifier.height(12.dp));LinearProgressIndicator(progress={progress},modifier=Modifier.fillMaxWidth());Text("${(progress*100).toInt()}%") }
            if(error.isNotEmpty()) {Spacer(Modifier.height(8.dp));Text(error)}
        }},
        confirmButton={
            if(!downloading) TextButton(onClick={
                val file=downloaded
                if(file!=null && file.isFile) install(file) else {
                    error="";progress=0f;downloading=true
                    job=scope.launch {
                        try {
                            val saved=AppUpdate.download(context,info) { current,total -> scope.launch { progress=(current.toFloat()/total.toFloat()).coerceIn(0f,1f) } }
                            downloaded=saved;downloading=false;install(saved)
                        } catch(cancelled:CancellationException) { throw cancelled }
                          catch (_:Exception) { downloading=false;error=text("Unduhan atau verifikasi gagal. Pastikan koneksi dan tanda tangan APK sesuai, lalu coba lagi.","Download or verification failed. Check your connection and APK signing, then retry.") }
                    }
                }
            },modifier=Modifier.testTag("app-update-confirm")) { Text(if(downloaded!=null) text("Instal","Install") else text("Perbarui","Update")) }
        },
        dismissButton={TextButton(onClick={dismiss()}) { Text(if(downloading)text("Batalkan unduhan","Cancel download") else text("Nanti","Later")) }}
    )
}
