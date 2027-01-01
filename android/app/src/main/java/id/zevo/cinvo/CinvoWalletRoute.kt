package id.zevo.cinvo

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.UUID
import java.util.Locale
import java.util.TimeZone
import java.text.ParsePosition
import java.text.SimpleDateFormat

internal fun formatCheckoutExpiry(value:String,indonesian:Boolean):String? {
    val patterns=listOf("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'","yyyy-MM-dd'T'HH:mm:ss'Z'")
    val parsed=patterns.firstNotNullOfOrNull { pattern ->
        val parser=SimpleDateFormat(pattern,Locale.US).apply{timeZone=TimeZone.getTimeZone("UTC");isLenient=false}
        val pos=ParsePosition(0);parser.parse(value,pos)?.takeIf{pos.index==value.length}
    } ?: return null
    val formatter=SimpleDateFormat("dd MMM yyyy, HH:mm",if(indonesian)Locale("id","ID") else Locale.US)
    return (if(indonesian)"Batas bayar: " else "Expires: ")+formatter.format(parsed)+(if(indonesian)" (waktu perangkat)" else " (device time)")
}

/** Watch the pending order while the wallet is visible, including after the QR dialog closes. */
@Composable internal fun ObservePendingCoinOrder(session:String?,orderId:String?,lifecycleOwner:LifecycleOwner,intervalMillis:Long=5_000,onCheck:()->Unit) {
    val currentCheck by rememberUpdatedState(onCheck)
    LaunchedEffect(session,orderId,lifecycleOwner,intervalMillis) {
        if(session==null || orderId==null)return@LaunchedEffect
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while(true) { currentCheck();delay(intervalMillis) }
        }
    }
}

/** Gated route; not reachable until checkout, support and release checks are complete. */
@Composable internal fun CinvoWalletRoute(indonesian:Boolean,account:CinvoAccount,onBack:()->Unit,onLogin:()->Unit) {
    fun t(a:String,b:String)=if(indonesian)a else b
    val context=LocalContext.current;val lifecycleOwner=LocalLifecycleOwner.current;val scope=rememberCoroutineScope();val session=account.sessionToken
    val outbox=remember(context){PendingCoinOrderStore(context)}
    var state by remember(session){mutableStateOf(WalletViewState())}
    var pending by remember(session){mutableStateOf<PendingCoinOrder?>(null)}
    var storeReady by remember(session){mutableStateOf(false)}
    var selected by remember{mutableStateOf<WalletPack?>(null)}
    var paymentOpen by remember{mutableStateOf(false)}
    var checkoutChangeAvailable by remember(session){mutableStateOf(false)}
    var confirmLeave by remember{mutableStateOf(false)}
    var expiryLabel by remember{mutableStateOf<String?>(null)}
    var qrTotal by remember{mutableStateOf<Int?>(null)}
    var paidNotice by remember(session){mutableStateOf(false)}
    var paymentMessage by remember{mutableStateOf<String?>(null)}
    var qr by remember{mutableStateOf<Bitmap?>(null)}
    var busy by remember{mutableStateOf(false)}
    var reload by remember{mutableIntStateOf(0)}
    fun description(e:Exception):String=when((e as? CommunityApiException)?.status){
        401 -> t("Sesi berakhir. Masuk kembali.","Session expired. Sign in again.")
        429 -> t("Terlalu banyak permintaan. Tunggu sebentar.","Too many requests. Please wait.")
        409 -> if((e as CommunityApiException).code=="amount_requires_rounding") t("Nominal tidak sesuai ketentuan penyedia. Tidak ada pembulatan otomatis.","The provider does not accept this amount. It was not rounded automatically.") else t("Transaksi perlu diperiksa. Gunakan akun semula atau hubungi bantuan.","This order needs review. Use the original account or contact support.")
        else -> t("Hasil belum pasti. Periksa status atau coba lagi dengan transaksi yang sama.","The result is uncertain. Check status or retry the same order.")
    }
    val saveQr=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/png")){uri ->
        val image=qr
        if(uri!=null&&image!=null)scope.launch {
            try{withContext(Dispatchers.IO){context.contentResolver.openOutputStream(uri)?.use{check(image.compress(Bitmap.CompressFormat.PNG,100,it))} ?: error("unavailable")};paymentMessage=t("QR tersimpan. Periksa penerima dan nominal di aplikasi pembayaran.","QR saved. Check the recipient and amount in your payment app.")}
            catch(c:CancellationException){throw c}catch(_:Exception){paymentMessage=t("QR belum dapat disimpan. Coba lagi.","Could not save the QR. Please try again.")}
        }
    }
    LaunchedEffect(session,reload) {
        if(session==null){state=WalletViewState();storeReady=false;return@LaunchedEffect}
        state=state.copy(loading=true,error=null)
        try{
            var saved=withContext(Dispatchers.IO){outbox.load()}
            // The server remembers a deliberate change across reinstall or devices.
            // A failed order-list request never silently clears local state.
            val list=CinvoCommunityApi.orders(session).optJSONArray("orders") ?: error("Order list unavailable")
            val local=saved
            if(local!=null){
                val match=(0 until list.length()).mapNotNull{list.optJSONObject(it)}.firstOrNull{it.optString("id")==local.id}
                if(match?.optBoolean("leftInApp")==true){withContext(Dispatchers.IO){outbox.remove(local)};saved=null}
            }
            if(saved==null){
                val now=System.currentTimeMillis()
                for(i in 0 until list.length()){
                    val candidate=list.optJSONObject(i)?:continue
                    val id=candidate.optString("id");val pack=candidate.optString("package");val age=now-candidate.optLong("createdAt",0)
                    if(!candidate.optBoolean("leftInApp") && candidate.optString("status") in listOf("CREATING","PENDING") && age in 0..(47L*3600000L) && pack in listOf("test","mini","basic","plus") && id.matches(Regex("[a-f0-9]{8}-[a-f0-9]{4}-4[a-f0-9]{3}-[89ab][a-f0-9]{3}-[a-f0-9]{12}"))){
                        val recovered=PendingCoinOrder(id,pack);withContext(Dispatchers.IO){outbox.save(recovered)};saved=recovered;break
                    }
                }
            }
            pending=saved;storeReady=true
            val wallet=CinvoCommunityApi.wallet(session);checkoutChangeAvailable=wallet.optBoolean("checkoutChangeAvailable");val arr=wallet.optJSONArray("packages")
            val packs=if(arr==null)emptyList() else (0 until arr.length()).mapNotNull { i ->
                val p=arr.optJSONObject(i)?:return@mapNotNull null;val id=p.optString("id");val amount=p.optInt("amount");val coins=p.optInt("coins")
                if(id !in listOf("test","mini","basic","plus")||amount<=0||coins<=0)null else WalletPack(id,amount,coins)
            }
            val history=try {
                val list=CinvoCommunityApi.history(session).optJSONArray("entries")
                if(list==null)emptyList() else (0 until list.length()).mapNotNull { i ->
                    val e=list.optJSONObject(i)?:return@mapNotNull null;val delta=e.optInt("delta");val kind=e.optString("kind")
                    val label=when(kind){"topup"->t("Isi Coin","Coin top-up");"comment"->t("Komentar","Comment");"comment_refund"->t("Pengembalian komentar","Comment refund");else->t("Aktivitas Coin","Coin activity")}
                    WalletEntry(label,"",(if(delta>0)"+" else "")+delta+" Coin")
                }
            }catch(c:CancellationException){throw c}catch(_:Exception){emptyList()}
            val badges=try {CinvoCommunityApi.badges(session)}catch(c:CancellationException){throw c}catch(_:Exception){JSONObject()}
            state=WalletViewState(balance=wallet.getInt("balance"),packages=packs,history=history,hasCoinCrown=wallet.optBoolean("coinCrown")||badges.optBoolean("coinCrown"),donationTier=badges.optJSONObject("donation")?.optString("tier")?.takeUnless{it.isBlank()||it=="null"},pendingOrder=saved!=null,salesAvailable=wallet.optBoolean("salesAvailable"))
        }catch(c:CancellationException){throw c}catch(e:Exception){state=state.copy(loading=false,error=description(e))}
    }
    fun refresh(){reload++}
    fun openOrder(order:PendingCoinOrder){
        val token=session?:return;busy=true;paymentOpen=true;paymentMessage=t("Menyiapkan pembayaran…","Preparing payment…");qr=null;expiryLabel=null;qrTotal=null
        scope.launch {
            try{
                // A persisted identifier is reused for every retry.
                withContext(Dispatchers.IO){outbox.save(order)}
                val result=CinvoCommunityApi.createOrder(token,order.id,order.packageId)
                if(account.sessionToken!=token)return@launch
                if(result.optString("status")=="PAID"){
                    withContext(Dispatchers.IO){outbox.remove(order)};pending=null;qr=null;paymentOpen=false;paidNotice=true;refresh();return@launch
                }
                expiryLabel=result.optString("expiresAt").takeIf{it.isNotBlank()}?.let { formatCheckoutExpiry(it,indonesian) }
                qrTotal=if(result.has("qrAmount"))result.optInt("qrAmount").takeIf{it>0} else null
                val payload=result.optString("qrString")
                if(payload.isBlank())paymentMessage=t("Pembayaran masih disiapkan. Coba tampilkan QR kembali.","Payment is still being prepared. Try showing the QR again.")
                else {qr=withContext(Dispatchers.Default){createQrisBitmap(payload)};paymentMessage=t("Pindai QR atau simpan untuk dibuka di aplikasi pembayaran. Periksa penerima dan jumlah akhir sebelum membayar.","Scan or save this QR for your payment app. Check the recipient and final amount before paying.")}
            }catch(c:CancellationException){throw c}catch(e:Exception){
                // If a different unresolved order already existed, recover its
                // identity rather than replacing or forgetting it.
                try {pending=withContext(Dispatchers.IO){outbox.load()}}catch(c:CancellationException){throw c}catch(_:Exception){}
                paymentMessage=description(e)
            }finally{busy=false}
        }
    }
    fun checkOrder(automatic:Boolean=false){
        val token=session?:return;val order=pending?:return;if(busy)return;busy=true;if(!automatic)paymentMessage=t("Memeriksa pembayaran…","Checking payment…")
        scope.launch {
            try {
                val result=CinvoCommunityApi.orderStatus(token,order.id)
                if(account.sessionToken!=token||pending?.id!=order.id)return@launch
                when(result.optString("status")){
                    "PAID"->{withContext(Dispatchers.IO){outbox.remove(order)};pending=null;qr=null;paymentOpen=false;paidNotice=true;refresh()}
                    "EXPIRED","CANCELLED","FAILED"->{withContext(Dispatchers.IO){outbox.remove(order)};pending=null;qr=null;paymentOpen=false;paymentMessage=t("Transaksi berakhir. Jangan gunakan QR lama; pembayaran yang sudah dilakukan masih perlu diverifikasi.","The transaction ended. Do not use the old QR; any payment already made still needs verification.");refresh()}
                    else->{val provider=result.optString("providerStatus");if(!automatic || provider in listOf("EXPIRED","CANCELLED","FAILED"))paymentMessage=when {
                        result.optString("verification")=="unavailable" -> t("Status belum dapat diverifikasi. Jangan membayar ulang; periksa lagi nanti.","Status cannot be verified yet. Do not pay again; check later.")
                        provider in listOf("EXPIRED","CANCELLED","FAILED") -> t("Penyedia melaporkan transaksi $provider. Hubungi bantuan jika Anda sudah membayar.","The provider reports this order as $provider. Contact support if you have paid.")
                        else -> t("Pembayaran belum terkonfirmasi. Saldo bertambah setelah verifikasi.","Payment is not confirmed. Coins are added after verification.")
                    }}
                }
            }catch(c:CancellationException){throw c}catch(e:Exception){if(!automatic)paymentMessage=description(e)}finally{busy=false}
        }
    }
    ObservePendingCoinOrder(session,pending?.id,lifecycleOwner) { if(!busy)checkOrder(automatic=true) }
    // A previously left QR may be paid later. Refresh the wallet after resume
    // and periodically while no other order is being checked.
    LaunchedEffect(session,lifecycleOwner) {
        if(session==null)return@LaunchedEffect
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while(true) { if(!busy && pending==null)refresh();delay(30_000) }
        }
    }
    if(session==null){
        AlertDialog(onDismissRequest=onBack,title={Text(t("Dompet Coin","Coin wallet"))},text={Text(t("Masuk ke CINVO untuk melihat saldo dan transaksi.","Sign in to CINVO to view your balance and orders."))},confirmButton={TextButton(onClick=onLogin){Text(t("Masuk","Sign in"))}},dismissButton={TextButton(onClick=onBack){Text(t("Kembali","Back"))}})
        return
    }
    CinvoWalletScreen(indonesian,state.copy(loading=state.loading||busy,pendingOrder=pending!=null),onBack=onBack,onSelectPack={if(storeReady&&pending==null)selected=it},onResumeOrder={pending?.let(::openOrder)},onRetry=::refresh)
    selected?.let {pack ->
        AlertDialog(onDismissRequest={selected=null},title={Text(t("Isi ${pack.coins} Coin?","Top up ${pack.coins} Coins?"))},text={Text(t("Harga paket Rp${pack.amount}. Biaya penyedia dapat berbeda; periksa jumlah akhir pada QR dan aplikasi pembayaran. Coin hanya masuk setelah pembayaran terverifikasi.","Pack price Rp${pack.amount}. Provider fees may differ; check the final amount on the QR and in your payment app. Coins are added only after verification."))},confirmButton={TextButton(onClick={selected=null;val order=PendingCoinOrder(UUID.randomUUID().toString(),pack.id);pending=order;openOrder(order)}){Text(t("Lanjutkan","Continue"))}},dismissButton={TextButton(onClick={selected=null}){Text(t("Batal","Cancel"))}})
    }
    if(paidNotice) AlertDialog(onDismissRequest={paidNotice=false},title={Text(t("Pembayaran berhasil","Payment successful"))},text={Text(t("Pembayaran sudah terverifikasi. Saldo Coin sedang diperbarui.","Your payment was verified. Your Coin balance is being refreshed."))},confirmButton={TextButton(onClick={paidNotice=false}){Text(t("Oke","OK"))}})
    if(confirmLeave && pending!=null) AlertDialog(
        onDismissRequest={if(!busy)confirmLeave=false},
        title={Text(t("Ganti transaksi?","Change transaction?"))},
        text={Text(t("QR sebelumnya mungkin masih aktif. Jangan bayar QR lama dan QR baru sekaligus karena keduanya dapat menjadi transaksi terpisah. Jika QR lama sudah dibayar, Coin tetap diproses setelah pembayaran terverifikasi.","The previous QR may still be active. Do not pay both the old and new QR because each can be a separate transaction. If the old QR was already paid, Coins are processed after verification."))},
        confirmButton={TextButton(enabled=!busy,onClick={
            val token=session;val order=pending
            if(token!=null && order!=null){busy=true;scope.launch {
                try {
                    leaveCoinCheckout(token,order.id)
                    if(account.sessionToken!=token || pending?.id!=order.id)return@launch
                    withContext(Dispatchers.IO){outbox.remove(order)};pending=null;confirmLeave=false;paymentOpen=false;qr=null;refresh()
                }catch(c:CancellationException){throw c}catch(e:Exception){
                    confirmLeave=false
                    paymentMessage=if((e as? CommunityApiException)?.code=="already_paid")t("Pembayaran sudah terverifikasi. Periksa status.","Payment was verified. Check status.") else description(e)
                }finally{busy=false}
            }}
        }){Text(t("Ya, ganti","Yes, change"))}},dismissButton={TextButton(enabled=!busy,onClick={confirmLeave=false}){Text(t("Kembali","Back"))}}
    )
    if(paymentOpen) {
        val pack=state.packages.firstOrNull{it.id==pending?.packageId}
        CoinCheckoutSheet(indonesian,pack?.coins?:0,pack?.amount?:0,qr,paymentMessage.orEmpty(),expiryLabel,busy,qrAmount=qrTotal,canChange=checkoutChangeAvailable,
            onSave={saveQr.launch("CINVO-QRIS.png")},onCheck={checkOrder()},
            onChange={if(checkoutChangeAvailable)confirmLeave=true else paymentMessage=t("Fitur ganti transaksi belum tersedia. QR lama mungkin masih aktif.","Changing the transaction is not available yet. The old QR may still be active.")},
            onClose={paymentOpen=false})
    }
}
