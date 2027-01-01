package id.zevo.cinvo

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import java.text.NumberFormat
import java.util.Locale

/** Presentation-only draft. A displayed QR is never modified or overlaid. */
@Composable internal fun CoinCheckoutSheet(
    indonesian:Boolean,coins:Int,price:Int,qr:Bitmap?,status:String,expiryLabel:String?,busy:Boolean,qrAmount:Int?=null,canChange:Boolean=true,
    onSave:()->Unit,onCheck:()->Unit,onChange:()->Unit,onClose:()->Unit
) {
    fun t(a:String,b:String)=if(indonesian)a else b
    val gold=Color(0xFFFFD58B);val muted=Color(0xFFBCB0D0)
    val amount="Rp"+NumberFormat.getNumberInstance(Locale("id","ID")).format(price)
    Dialog(onDismissRequest={if(!busy)onClose()}) {
        Column(Modifier.fillMaxWidth().background(Color(0xFF181329),RoundedCornerShape(28.dp))
            .border(1.dp,Color(0xFF62517E),RoundedCornerShape(28.dp))
            .verticalScroll(rememberScrollState()).padding(20.dp).testTag("coin-checkout-sheet"),
            horizontalAlignment=Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("CINVO  /  QRIS",fontSize=10.sp,letterSpacing=1.2.sp,color=Color(0xFFCBB5F4),fontWeight=FontWeight.Bold)
                    Text(t("Selesaikan pembayaran","Complete payment"),fontSize=19.sp,color=Color.White,fontWeight=FontWeight.Black)
                }
                TextButton(onClick=onClose,enabled=!busy){Text("✕",color=muted,fontSize=19.sp)}
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth().background(Brush.horizontalGradient(listOf(Color(0xFF3E2D68),Color(0xFF25203F))),RoundedCornerShape(16.dp)).padding(14.dp),verticalAlignment=Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(t("PAKET COIN","COIN PACKAGE"),color=muted,fontSize=9.sp,letterSpacing=1.sp,fontWeight=FontWeight.Bold)
                    Text("✦  $coins Coin",color=Color.White,fontSize=18.sp,fontWeight=FontWeight.Black)
                }
                Column(horizontalAlignment=Alignment.End) {
                    Text(t("Harga paket","Pack price"),color=muted,fontSize=10.sp)
                    Text(amount,color=gold,fontSize=18.sp,fontWeight=FontWeight.Bold,modifier=Modifier.testTag("checkout-price"))
                }
            }
            Spacer(Modifier.height(15.dp))
            if(qr!=null) {
                Box(Modifier.fillMaxWidth(.88f).background(Color.White,RoundedCornerShape(16.dp)).padding(12.dp),contentAlignment=Alignment.Center) {
                    Image(qr.asImageBitmap(),contentDescription=t("QR pembayaran QRIS","QRIS payment code"),modifier=Modifier.fillMaxWidth().aspectRatio(1f).testTag("checkout-qr"))
                }
                Spacer(Modifier.height(10.dp))
                Text(t("Pindai QR atau simpan untuk aplikasi pembayaran","Scan the QR or save it for your payment app"),color=Color.White,fontSize=12.sp,textAlign=TextAlign.Center)
            } else {
                Box(Modifier.fillMaxWidth().height(100.dp).background(Color(0xFF25203B),RoundedCornerShape(16.dp)),contentAlignment=Alignment.Center) {Text(t("Menyiapkan QR…","Preparing QR…"),color=muted)}
            }
            Spacer(Modifier.height(12.dp))
            Column(Modifier.fillMaxWidth().background(Color(0xFF262039),RoundedCornerShape(14.dp)).padding(12.dp)) {
                Text("●  "+status,color=gold,fontSize=12.sp,fontWeight=FontWeight.SemiBold,modifier=Modifier.testTag("checkout-status"))
                if(expiryLabel!=null)Text(expiryLabel,color=muted,fontSize=11.sp)
                if(qrAmount!=null)Text(t("Nominal QR: ","QR amount: ")+"Rp"+NumberFormat.getNumberInstance(Locale("id","ID")).format(qrAmount),color=Color.White,fontSize=11.sp)
                Text(t("Periksa jumlah akhir dan biaya di aplikasi pembayaran.","Check the final total and fees in your payment app."),color=muted,fontSize=11.sp,lineHeight=16.sp)
            }
            if(busy){Spacer(Modifier.height(8.dp));LinearProgressIndicator(Modifier.fillMaxWidth())}
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick=onSave,enabled=!busy&&qr!=null,modifier=Modifier.weight(1f)){Text(t("Simpan QR","Save QR"),fontSize=11.sp)}
                Button(onClick=onCheck,enabled=!busy,modifier=Modifier.weight(1f),colors=ButtonDefaults.buttonColors(containerColor=Color(0xFF7654BA))){Text(t("Periksa status","Check status"),fontSize=11.sp)}
            }
            TextButton(onClick=onChange,enabled=!busy&&canChange,modifier=Modifier.testTag("checkout-change")){Text(t("Batalkan / ganti transaksi","Leave / change transaction"),color=muted,fontSize=12.sp)}
        }
    }
}
