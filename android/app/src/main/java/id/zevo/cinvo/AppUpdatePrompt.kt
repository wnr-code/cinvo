package id.zevo.cinvo

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

/** The APK is verified in-app; installation always requires Android's system installer. */
@Composable internal fun AppUpdatePrompt(indonesian:Boolean) {
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    var update by remember { mutableStateOf<AvailableUpdate?>(null) }
    var downloaded by remember { mutableStateOf<File?>(null) }
    var downloading by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(0f) }
    var error by remember { mutableStateOf("") }
    var job by remember { mutableStateOf<Job?>(null) }
    var showInstallGuide by remember { mutableStateOf(false) }
    var guideFromInstall by remember { mutableStateOf(false) }
    fun text(id:String,en:String)=if(indonesian)id else en
    fun dismiss() { job?.cancel();job=null;downloading=false;downloaded?.delete();downloaded=null;update=null;error="" }
    fun openSystemInstaller(file:File) {
        try {
            val uri=FileProvider.getUriForFile(context,context.packageName+".updates",file)
            context.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri,"application/vnd.android.package-archive").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
            error=""
        } catch (_:ActivityNotFoundException) { error=text("Penginstal Android tidak tersedia.","Android installer is unavailable.") }
          catch (_:Exception) { error=text("Penginstal tidak dapat dibuka. Coba lagi.","Could not open the installer. Try again.") }
    }
    val permission=rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        val file=downloaded
        if(file!=null && file.isFile && (Build.VERSION.SDK_INT<26 || context.packageManager.canRequestPackageInstalls())) {
            openSystemInstaller(file)
        } else {
            error=text("Izin belum diberikan. Berikan izin jika Anda percaya sumbernya, lalu ketuk Instal pembaruan.","Permission was not granted. Allow it only if you trust the source, then tap Install update.")
        }
    }
    fun install(file:File) {
        try {
            if(Build.VERSION.SDK_INT>=26 && !context.packageManager.canRequestPackageInstalls()) {
                error=""
                guideFromInstall=true
                showInstallGuide=true
            } else openSystemInstaller(file)
        } catch (_:ActivityNotFoundException) { error=text("Pengaturan instalasi Android tidak tersedia.","Android installation settings are unavailable.") }
          catch (_:Exception) { error=text("Penginstal tidak dapat dibuka. Coba lagi.","Could not open the installer. Try again.") }
    }
    var checking by remember { mutableStateOf(true) }
    var retry by remember { mutableIntStateOf(0) }
    var checkFailure by remember { mutableStateOf<UpdateCheck?>(null) }
    LaunchedEffect(retry) {
        checking=true;checkFailure=null
        when(val result=AppUpdate.check()) {
            is UpdateCheck.Success -> update=result.update
            UpdateCheck.Failure, UpdateCheck.Unsupported -> checkFailure=result
        }
        checking=false
    }
    if(checking || checkFailure!=null) {
        UpdateCheckGate(indonesian,checking,checkFailure==UpdateCheck.Unsupported,onRetry={retry++})
        return
    }
    val info=update ?: return
    AppUpdateDialog(info,indonesian,downloading,progress,error,downloaded!=null,onDismiss={dismiss()},onGuide={guideFromInstall=false;showInstallGuide=true},onConfirm={
                val file=downloaded
                if(file!=null && file.isFile) install(file) else {
                    error="";progress=0f;downloading=true
                    job=scope.launch {
                        try {
                            val saved=AppUpdate.download(context,info) { current,total -> scope.launch { progress=(current.toFloat()/total.toFloat()).coerceIn(0f,1f) } }
                            downloaded=saved;downloading=false;install(saved)
                        } catch(cancelled:CancellationException) { throw cancelled }
                          catch (_:Exception) { downloading=false;error=text("Unduhan atau verifikasi gagal. Periksa koneksi dan coba lagi.","Download or verification failed. Check your connection and retry.") }
                    }
                }
    })
    if(showInstallGuide) InstallPermissionGuide(indonesian,guideFromInstall,onClose={showInstallGuide=false},onContinue={
        showInstallGuide=false
        try {
            permission.launch(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:${context.packageName}")))
        } catch (_:ActivityNotFoundException) { error=text("Pengaturan instalasi Android tidak tersedia.","Android installation settings are unavailable.") }
          catch (_:Exception) { error=text("Pengaturan instalasi tidak dapat dibuka. Coba lagi.","Could not open installation settings. Try again.") }
    })
}

/** Presentation separated from transport so required and optional states are testable. */
@Composable internal fun AppUpdateDialog(info:AvailableUpdate,indonesian:Boolean,downloading:Boolean,progress:Float,error:String,downloaded:Boolean,onDismiss:()->Unit,onGuide:()->Unit={},onConfirm:()->Unit) {
    fun text(id:String,en:String)=if(indonesian)id else en
    val motion=rememberInfiniteTransition(label="updateGlow")
    val pulse by motion.animateFloat(initialValue=.94f,targetValue=1.06f,animationSpec=infiniteRepeatable(tween(1700,easing=FastOutSlowInEasing),RepeatMode.Reverse),label="updatePulse")
    Dialog(onDismissRequest={ if(!info.required && !downloading)onDismiss() },properties=DialogProperties(dismissOnBackPress=!info.required && !downloading,dismissOnClickOutside=!info.required && !downloading)) {
        Column(Modifier.fillMaxWidth().heightIn(max=600.dp).testTag("app-update-dialog")
            .border(1.dp,Color(0xFF51406E),RoundedCornerShape(28.dp))
            .background(Brush.verticalGradient(listOf(Color(0xFF2E204A),Color(0xFF151020),Color(0xFF100D1B))),RoundedCornerShape(28.dp))
            .verticalScroll(rememberScrollState()).padding(24.dp),horizontalAlignment=Alignment.CenterHorizontally) {
            Box(Modifier.size(76.dp).scale(pulse).background(Brush.linearGradient(listOf(Color(0xFFFFA55E),Color(0xFFB65BFC))),RoundedCornerShape(24.dp)),contentAlignment=Alignment.Center) {
                Text("✦",fontSize=42.sp,color=Color.White,modifier=Modifier.testTag("app-update-animation"))
            }
            Spacer(Modifier.height(18.dp))
            Text(if(info.required) text("PEMBARUAN DIPERLUKAN","UPDATE REQUIRED") else text("VERSI BARU","NEW VERSION"),color=Color(0xFFFFBB88),fontSize=11.sp,fontWeight=FontWeight.Bold,letterSpacing=1.5.sp)
            Spacer(Modifier.height(8.dp))
            Text(text("CINVO makin seru!","CINVO just got better!"),color=Color.White,fontSize=24.sp,fontWeight=FontWeight.Bold,textAlign=TextAlign.Center)
            Spacer(Modifier.height(8.dp))
            Text(text("Versi ","Version ")+info.versionName+"  •  "+String.format(Locale.ROOT,"%.1f MiB",info.size/1048576.0),color=Color(0xFFCABDDC),fontSize=13.sp)
            if(info.notes.isNotBlank()) { Spacer(Modifier.height(16.dp)); Text(info.notes,color=Color(0xFFEEE6F7),fontSize=14.sp,textAlign=TextAlign.Center) }
            Spacer(Modifier.height(14.dp))
            Text(if(info.required) text("Perbarui CINVO untuk melanjutkan.","Update CINVO to continue.") else text("Siap menikmati pengalaman terbaru?","Ready for the latest experience?"),color=Color(0xFFDDD3EA),fontSize=14.sp,textAlign=TextAlign.Center)
            Spacer(Modifier.height(8.dp))
            Text(text("Android akan meminta persetujuan pemasangan. Setelah selesai, ketuk Buka jika aplikasi belum terbuka.","Android will ask for installation approval. When finished, tap Open if the app has not reopened."),color=Color(0xFFAFA1BF),fontSize=12.sp,textAlign=TextAlign.Center)
            if(downloading) {
                Spacer(Modifier.height(16.dp))
                Column(Modifier.fillMaxWidth().background(Color(0xFF241A34),RoundedCornerShape(18.dp)).padding(16.dp).testTag("app-update-progress")) {
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) {
                        Text(text("Menyiapkan pembaruan","Preparing update"),color=Color.White,fontWeight=FontWeight.SemiBold,fontSize=14.sp)
                        Text("${(progress.coerceIn(0f,1f)*100).toInt()}%",color=Color(0xFFFFBB88),fontWeight=FontWeight.Bold,fontSize=16.sp)
                    }
                    Spacer(Modifier.height(10.dp))
                    LinearProgressIndicator(progress={progress.coerceIn(0f,1f)},modifier=Modifier.fillMaxWidth().height(8.dp),color=Color(0xFFFFA66D),trackColor=Color(0xFF4A3A5B))
                    Spacer(Modifier.height(8.dp))
                    Text(text("Mengunduh dan memeriksa keamanan APK…","Downloading and verifying the APK…"),color=Color(0xFFCABDDC),fontSize=12.sp)
                }
            }
            if(error.isNotEmpty()) { Spacer(Modifier.height(12.dp));Text(error,color=Color(0xFFFFB4AB),fontSize=13.sp,textAlign=TextAlign.Center) }
            Spacer(Modifier.height(20.dp))
            Button(onClick=onConfirm,enabled=!downloading,modifier=Modifier.fillMaxWidth().height(52.dp).testTag("app-update-confirm"),shape=RoundedCornerShape(16.dp),colors=ButtonDefaults.buttonColors(containerColor=Color(0xFFFFA66D),contentColor=Color(0xFF241324))) {
                Text(if(downloaded) text("Instal pembaruan","Install update") else if(downloading) text("Mengunduh…","Downloading…") else text("Perbarui sekarang","Update now"),fontWeight=FontWeight.Bold)
            }
            TextButton(onClick=onGuide,enabled=!downloading,modifier=Modifier.testTag("app-update-help")) { Text(text("Panduan pemasangan","Installation guide"),color=Color(0xFFCABDDC)) }
            if(!info.required) TextButton(onClick=onDismiss,modifier=Modifier.testTag("app-update-later")) { Text(if(downloading)text("Batalkan unduhan","Cancel download") else text("Nanti","Later"),color=Color(0xFFCABDDC)) }
        }
    }
}

/** Illustration only: Android and manufacturer screens can look different. */
@Composable internal fun InstallPermissionGuide(indonesian:Boolean,canContinueToSettings:Boolean,onClose:()->Unit,onContinue:()->Unit) {
    fun t(id:String,en:String)=if(indonesian)id else en
    var practice by remember { mutableStateOf(false) }
    var practiceResult by remember { mutableStateOf<String?>(null) }
    Dialog(onDismissRequest=onClose) {
        Column(Modifier.fillMaxWidth().heightIn(max=650.dp).testTag("install-guide")
            .background(Brush.verticalGradient(listOf(Color(0xFF302047),Color(0xFF151020))),RoundedCornerShape(28.dp))
            .verticalScroll(rememberScrollState()).padding(22.dp)) {
            Text(t("Panduan pemasangan","Installation guide"),color=Color.White,fontSize=22.sp,fontWeight=FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Text(t("Android dapat menampilkan peringatan karena APK dipasang di luar Play Store. Tampilan dan istilah dapat berbeda di setiap ponsel.","Android may show a warning because the APK is installed outside the Play Store. Screens and wording vary by device."),color=Color(0xFFDDD3EA),fontSize=13.sp)
            Spacer(Modifier.height(14.dp))
            Column(Modifier.fillMaxWidth().background(Color(0xFF251A32),RoundedCornerShape(16.dp)).border(1.dp,Color(0xFF665175),RoundedCornerShape(16.dp)).padding(14.dp).testTag("install-guide-example")) {
                Text(t("CONTOH ILUSTRASI • BUKAN LAYAR SISTEM","ILLUSTRATION • NOT A SYSTEM SCREEN"),color=Color(0xFFFFBB88),fontSize=10.sp,fontWeight=FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                Text(t("⚠  Peringatan pemasangan","⚠  Installation warning"),color=Color.White,fontWeight=FontWeight.Bold,fontSize=15.sp)
                Text(t("Sebagian ponsel Xiaomi menampilkan peringatan dan mungkin meminta Anda menunggu.","Some Xiaomi phones show a warning and may ask you to wait."),color=Color(0xFFCABDDC),fontSize=12.sp)
                if(!practice) TextButton(onClick={practice=true;practiceResult=null},modifier=Modifier.testTag("install-guide-practice")) { Text(t("Coba simulasi","Try simulation"),color=Color(0xFFFFBB88)) }
                if(practice) {
                    Spacer(Modifier.height(8.dp))
                    Text(t("SIMULASI: baca peringatan dan pilih sesuai keputusan Anda. Tombol ini tidak mengubah pengaturan ponsel.","SIMULATION: read the warning and choose for yourself. These buttons do not change device settings."),color=Color.White,fontSize=12.sp)
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick={practiceResult=t("Simulasi dibatalkan. Tidak ada izin yang diberikan.","Simulation cancelled. No permission was granted.")},modifier=Modifier.weight(1f).testTag("install-practice-cancel")){Text(t("Batal","Cancel"),color=Color(0xFFCABDDC))}
                        TextButton(onClick={practiceResult=t("Simulasi selesai. Pada layar asli, lanjutkan hanya jika Anda percaya sumber dan memahami risikonya.","Simulation complete. On the real screen, continue only if you trust the source and understand the risks.")},modifier=Modifier.weight(1f).testTag("install-practice-continue")){Text(t("Lanjut","Continue"),color=Color(0xFFFFBB88))}
                    }
                    if(practiceResult!=null)Text(practiceResult!!,color=Color(0xFFCABDDC),fontSize=12.sp,modifier=Modifier.testTag("install-practice-result"))
                }
            }
            Spacer(Modifier.height(14.dp))
            Text(t("1. Pastikan pembaruan dimulai dari CINVO dan Anda percaya sumbernya.","1. Make sure the update started in CINVO and you trust its source."),color=Color.White,fontSize=13.sp)
            Spacer(Modifier.height(8.dp))
            Text(t("2. Di pengaturan, pilih izin memasang aplikasi dari CINVO. Baca peringatan; lanjutkan hanya jika Anda memahami risikonya. Anda bisa membatalkan.","2. In settings, choose whether to allow installations from CINVO. Read the warning; continue only if you understand the risks. You can cancel."),color=Color.White,fontSize=13.sp)
            Spacer(Modifier.height(8.dp))
            Text(t("3. Kembali ke CINVO. Di penginstal Android, pilih Perbarui atau Instal. Setelah selesai, ketuk Buka jika diperlukan.","3. Return to CINVO. In the Android installer, choose Update or Install. When finished, tap Open if needed."),color=Color.White,fontSize=13.sp)
            Spacer(Modifier.height(10.dp))
            Text(t("CINVO memeriksa ukuran, hash, identitas aplikasi dan sertifikat APK sebelum membuka penginstal. Pemeriksaan ini tidak menggantikan penilaian keamanan Android. Izin bisa dimatikan lagi di pengaturan.","CINVO checks the APK size, hash, app identity and signing certificate before opening the installer. These checks do not replace Android's security assessment. You can turn the permission off later in settings."),color=Color(0xFFCABDDC),fontSize=12.sp)
            Spacer(Modifier.height(16.dp))
            if(canContinueToSettings) Button(onClick=onContinue,modifier=Modifier.fillMaxWidth().testTag("install-guide-settings"),colors=ButtonDefaults.buttonColors(containerColor=Color(0xFFFFA66D),contentColor=Color(0xFF241324))){Text(t("Lanjut ke pengaturan","Continue to settings"),fontWeight=FontWeight.Bold)}
            TextButton(onClick=onClose,modifier=Modifier.fillMaxWidth().testTag("install-guide-close")) { Text(if(canContinueToSettings)t("Batal","Cancel") else t("Saya mengerti","Got it"),color=Color(0xFFCABDDC)) }
        }
    }
}

/** Fail-closed startup gate: unavailable policy is not treated as current. */
@Composable internal fun UpdateCheckGate(indonesian:Boolean,checking:Boolean,unsupported:Boolean,onRetry:()->Unit) {
    fun text(id:String,en:String)=if(indonesian)id else en
    Dialog(onDismissRequest={},properties=DialogProperties(dismissOnBackPress=false,dismissOnClickOutside=false)) {
        Column(Modifier.fillMaxWidth().testTag("update-check-gate").background(Brush.verticalGradient(listOf(Color(0xFF302047),Color(0xFF151020))),RoundedCornerShape(28.dp)).padding(24.dp),horizontalAlignment=Alignment.CenterHorizontally) {
            Text("✦",fontSize=36.sp,color=Color(0xFFFFB17E));Spacer(Modifier.height(12.dp))
            Text(if(checking) text("Menyiapkan CINVO","Preparing CINVO") else text("Belum bisa memeriksa update","Can't check for updates"),fontSize=20.sp,fontWeight=FontWeight.Bold,color=Color.White,textAlign=TextAlign.Center)
            Spacer(Modifier.height(10.dp))
            Text(if(checking) text("Memastikan versi aplikasi aman dan terbaru…","Checking for a safe, current version…") else if(unsupported) text("Pembaruan tersedia untuk perangkat ARM64. Perangkat ini belum didukung.","Updates are available for ARM64 devices. This device is not supported yet.") else text("Hubungkan internet atau tunggu server CINVO kembali tersedia, lalu coba lagi.","Connect to the internet or wait for CINVO to come back online, then try again."),color=Color(0xFFDDD3EA),fontSize=14.sp,textAlign=TextAlign.Center)
            Spacer(Modifier.height(18.dp))
            if(checking) LinearProgressIndicator(modifier=Modifier.fillMaxWidth(),color=Color(0xFFFFA66D)) else Button(onClick=onRetry,modifier=Modifier.fillMaxWidth().testTag("update-check-retry"),colors=ButtonDefaults.buttonColors(containerColor=Color(0xFFFFA66D),contentColor=Color(0xFF241324))){Text(text("Coba lagi","Retry"),fontWeight=FontWeight.Bold)}
        }
    }
}
