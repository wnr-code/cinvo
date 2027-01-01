package id.zevo.cinvo

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.NumberFormat
import java.util.Locale

internal data class WalletPack(val id:String,val amount:Int,val coins:Int)
internal data class WalletEntry(val title:String,val detail:String,val amount:String)
internal data class WalletViewState(
    val balance:Int?=null,
    val packages:List<WalletPack> = emptyList(),
    val history:List<WalletEntry> = emptyList(),
    val loading:Boolean=false,
    val error:String?=null,
    val hasCoinCrown:Boolean=false,
    val donationTier:String?=null,
    val pendingOrder:Boolean=false,
    val salesAvailable:Boolean=false
)
private val walletBackground=Color(0xFF0D0B16)
private val walletCard=Color(0xFF1B1728)
private val walletMuted=Color(0xFFB9AFC8)
private val walletGold=Color(0xFFFFD58B)
private fun walletText(id:Boolean,a:String,b:String)=if(id)a else b
private fun rupiah(amount:Int):String="Rp"+NumberFormat.getNumberInstance(Locale("id","ID")).format(amount)

/** Presentation only. Values and eligibility must come from the verified backend. */
@Composable internal fun CinvoWalletScreen(
    indonesian:Boolean,
    state:WalletViewState,
    onBack:()->Unit,
    onSelectPack:(WalletPack)->Unit,
    onResumeOrder:()->Unit,
    onRetry:()->Unit
) {
    val t:@Composable (String,String)->String = { a,b -> walletText(indonesian,a,b) }
    Surface(Modifier.fillMaxSize().testTag("cinvo-wallet"),color=walletBackground) {
        LazyColumn(Modifier.fillMaxSize().statusBarsPadding(),contentPadding=PaddingValues(start=20.dp,end=20.dp,bottom=32.dp),verticalArrangement=Arrangement.spacedBy(16.dp)) {
            item {
                Row(Modifier.fillMaxWidth().padding(top=8.dp),verticalAlignment=Alignment.CenterVertically) {
                    TextButton(onClick=onBack,contentPadding=PaddingValues(horizontal=4.dp)) {Text("‹",fontSize=28.sp,color=Color.White)}
                    Spacer(Modifier.width(8.dp));Column(Modifier.weight(1f)) {
                        Text("CINVO  /  WALLET",color=Color(0xFFBD9BFA),fontSize=10.sp,letterSpacing=1.4.sp,fontWeight=FontWeight.Black)
                        Text(t("Dompet Coin","Coin wallet"),color=Color.White,fontSize=22.sp,fontWeight=FontWeight.Black)
                    }
                    Text("✦",color=walletGold,fontSize=24.sp)
                }
            }
            item {
                Column(Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(Color(0xFF433078),Color(0xFF231C42),Color(0xFF181526))),RoundedCornerShape(26.dp)).border(1.dp,Color(0xFF705D9F),RoundedCornerShape(26.dp)).padding(22.dp)) {
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                        Text(t("SALDO TERSEDIA","AVAILABLE BALANCE"),modifier=Modifier.weight(1f),color=Color(0xFFD1C3E9),fontSize=10.sp,letterSpacing=1.1.sp,fontWeight=FontWeight.Bold)
                        Text("✦  CINVO COIN",color=walletGold,fontSize=10.sp,fontWeight=FontWeight.Black)
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment=Alignment.Bottom) {
                        Text(state.balance?.let{NumberFormat.getNumberInstance(Locale("id","ID")).format(it)} ?: "—",color=Color.White,fontSize=38.sp,lineHeight=42.sp,fontWeight=FontWeight.Black,modifier=Modifier.testTag("wallet-balance"))
                        Spacer(Modifier.width(7.dp));Text("Coin",color=Color(0xFFD8C7F2),fontSize=14.sp,modifier=Modifier.padding(bottom=5.dp))
                    }
                    Spacer(Modifier.height(10.dp));Text(t("Gunakan Coin untuk ikut berdiskusi.","Use Coins to join the discussion."),color=Color(0xFFD6CBE6),fontSize=12.sp)
                }
            }
            item {
                Row(Modifier.fillMaxWidth().background(walletCard,RoundedCornerShape(18.dp)).border(1.dp,Color(0xFF3C344E),RoundedCornerShape(18.dp)).padding(15.dp),verticalAlignment=Alignment.CenterVertically) {
                    Text("♛",color=if(state.hasCoinCrown)walletGold else walletMuted,fontSize=29.sp)
                    Spacer(Modifier.width(12.dp));Column(Modifier.weight(1f)) {
                        Text(t("Mahkota Coin","Coin crown"),color=Color.White,fontSize=14.sp,fontWeight=FontWeight.Bold)
                        Text(if(state.hasCoinCrown)t("Aktif · identitas pembeli Coin","Active · Coin purchaser identity") else t("Terbuka setelah pembelian Coin terverifikasi","Unlocked after a verified Coin purchase"),color=walletMuted,fontSize=11.sp,lineHeight=16.sp)
                    }
                }
            }
            if(state.donationTier!=null) item {
                Text(t("Lencana donasi:","Donation badge:")+" "+state.donationTier,color=Color(0xFFFFB4C5),fontSize=12.sp,modifier=Modifier.testTag("donation-badge"))
            }
            if(state.pendingOrder) item {
                Row(Modifier.fillMaxWidth().background(Color(0xFF332B42),RoundedCornerShape(16.dp)).padding(14.dp),verticalAlignment=Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {Text(t("Transaksi belum selesai","Unfinished order"),color=Color.White,fontWeight=FontWeight.Bold,fontSize=13.sp);Text(t("Periksa status atau tampilkan QR kembali.","Check status or show the QR again."),color=walletMuted,fontSize=11.sp)}
                    TextButton(onClick=onResumeOrder,enabled=!state.loading){Text(t("Lihat","View"),color=walletGold)}
                }
            }
            if(!state.salesAvailable && !state.loading && state.balance!=null) item {Text(t("Isi Coin sedang tidak tersedia. Saldo tetap aman dan bisa dilihat.","Top-ups are currently unavailable. Your balance remains visible."),color=walletMuted,fontSize=12.sp)}
            item {
                Column {
                    Text(t("Isi Coin","Top up Coins"),color=Color.White,fontSize=19.sp,fontWeight=FontWeight.Black)
                    Spacer(Modifier.height(4.dp));Text(t("Pilih paket. Periksa jumlah akhir dan biaya sebelum membayar.","Choose a pack. Review the final amount and fees before paying."),color=walletMuted,fontSize=12.sp,lineHeight=18.sp)
                }
            }
            if(state.loading) item {LinearProgressIndicator(Modifier.fillMaxWidth())}
            if(state.error!=null) item {
                Row(Modifier.fillMaxWidth().background(Color(0xFF35202A),RoundedCornerShape(16.dp)).padding(14.dp),verticalAlignment=Alignment.CenterVertically) {
                    Text(state.error,color=Color(0xFFFFD5D8),fontSize=12.sp,modifier=Modifier.weight(1f));TextButton(onClick=onRetry){Text(t("Coba lagi","Retry"),color=walletGold)}
                }
            }
            items(state.packages,key={it.id}) { pack ->
                Row(Modifier.fillMaxWidth().background(walletCard,RoundedCornerShape(18.dp)).border(1.dp,Color(0xFF3C344E),RoundedCornerShape(18.dp)).clickable(enabled=!state.loading&&state.salesAvailable&&!state.pendingOrder){onSelectPack(pack)}.testTag("wallet-pack-"+pack.id).padding(16.dp),verticalAlignment=Alignment.CenterVertically) {
                    Box(Modifier.size(42.dp).background(Color(0xFF45325C),RoundedCornerShape(14.dp)),contentAlignment=Alignment.Center){Text("✦",color=walletGold,fontSize=23.sp)}
                    Spacer(Modifier.width(13.dp));Column(Modifier.weight(1f)) {
                        Text("${pack.coins} Coin",color=Color.White,fontSize=16.sp,fontWeight=FontWeight.Black)
                        Text(t("Pembelian aman melalui Zevo Pay","Secure checkout through Zevo Pay"),color=walletMuted,fontSize=10.sp)
                    }
                    Text(rupiah(pack.amount),color=walletGold,fontSize=14.sp,fontWeight=FontWeight.Bold);Spacer(Modifier.width(8.dp));Text("›",color=walletMuted,fontSize=22.sp)
                }
            }
            item {
                Column {
                    Text(t("Riwayat aktivitas","Activity"),color=Color.White,fontSize=19.sp,fontWeight=FontWeight.Black)
                    Spacer(Modifier.height(5.dp))
                    if(state.history.isEmpty()) Text(t("Aktivitas yang tersedia akan muncul di sini.","Available activity will appear here."),color=walletMuted,fontSize=12.sp)
                }
            }
            items(state.history) {entry -> Row(Modifier.fillMaxWidth().background(walletCard,RoundedCornerShape(16.dp)).padding(14.dp),verticalAlignment=Alignment.CenterVertically) {
                Column(Modifier.weight(1f)){Text(entry.title,color=Color.White,fontWeight=FontWeight.SemiBold,fontSize=13.sp);Text(entry.detail,color=walletMuted,fontSize=11.sp)}
                Text(entry.amount,color=walletGold,fontWeight=FontWeight.Bold,fontSize=13.sp)
            } }
        }
    }
}
