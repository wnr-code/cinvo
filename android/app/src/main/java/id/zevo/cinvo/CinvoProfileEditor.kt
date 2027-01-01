package id.zevo.cinvo

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal data class ProfileEditorState(
    val displayName:String="",
    val coverId:String="aurora",
    val avatar:ImageBitmap?=null,
    val coinCrown:Boolean=false,
    val donationTier:String?=null,
    val busy:Boolean=false,
    val error:String?=null
)
private val profileBg=Color(0xFF0D0B16)
private val profilePanel=Color(0xFF1C182A)
private val profileMuted=Color(0xFFB8AEC7)
private val coinColor=Color(0xFFFFD589)
private fun coverFile(id:String):String=when(id){"ocean"->"cinvo-cover-ocean.jpg";"sunset"->"cinvo-cover-sunset.jpg";else->"cinvo-cover-aurora.jpg"}
@Composable private fun coverImage(id:String):ImageBitmap? {
    val context=LocalContext.current
    return remember(context,id){try{context.assets.open(coverFile(id)).use{BitmapFactory.decodeStream(it)?.asImageBitmap()}}catch(_:Exception){null}}
}
private fun badgeColor(tier:String?):Color=when(tier){"gold"->Color(0xFFFFC66C);"silver"->Color(0xFFD8E6F7);"bronze"->Color(0xFFE7A47D);else->Color(0xFF756C83)}

/** Draft presentation: caller owns persistence, upload, validation and consent. */
@Composable internal fun CinvoProfileEditor(
    indonesian:Boolean,state:ProfileEditorState,
    onBack:()->Unit,onName:(String)->Unit,onCover:(String)->Unit,
    onChooseAvatar:()->Unit,onSave:()->Unit
) {
    fun t(a:String,b:String)=if(indonesian)a else b
    val cover=coverImage(state.coverId)
    Surface(Modifier.fillMaxSize().testTag("cinvo-profile-editor"),color=profileBg) {
        Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(bottom=32.dp)) {
            Row(Modifier.fillMaxWidth().padding(horizontal=20.dp,vertical=8.dp),verticalAlignment=Alignment.CenterVertically){
                TextButton(onClick=onBack,enabled=!state.busy,contentPadding=PaddingValues(horizontal=4.dp)){Text("‹",color=Color.White,fontSize=28.sp)}
                Spacer(Modifier.width(8.dp));Column(Modifier.weight(1f)){
                    Text("CINVO  /  PROFILE",color=Color(0xFFBD9BFA),fontSize=10.sp,letterSpacing=1.3.sp,fontWeight=FontWeight.Black)
                    Text(t("Edit profil","Edit profile"),fontSize=22.sp,fontWeight=FontWeight.Black,color=Color.White)
                }
            }
            Box(Modifier.fillMaxWidth().padding(horizontal=20.dp).height(185.dp).clip(RoundedCornerShape(24.dp)).background(profilePanel)) {
                if(cover!=null)Image(cover,contentDescription=null,contentScale=ContentScale.Crop,modifier=Modifier.fillMaxSize())
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent,Color(0xD90D0B16)))))
                Row(Modifier.align(Alignment.BottomStart).padding(16.dp),verticalAlignment=Alignment.Bottom){
                    Box(Modifier.size(76.dp).background(if(state.donationTier!=null)badgeColor(state.donationTier) else Color(0xFFAD97D2),CircleShape).padding(3.dp).clip(CircleShape).background(profilePanel).clickable(enabled=!state.busy,onClick=onChooseAvatar).testTag("profile-avatar-edit"),contentAlignment=Alignment.Center){
                        if(state.avatar!=null)Image(state.avatar,contentDescription=t("Foto profil","Profile photo"),contentScale=ContentScale.Crop,modifier=Modifier.fillMaxSize().padding(2.dp))
                        else Text("✦",color=Color.White,fontSize=30.sp)
                    }
                    Spacer(Modifier.width(12.dp));Column(Modifier.weight(1f)){
                        Row(verticalAlignment=Alignment.CenterVertically){
                            Text(state.displayName.ifBlank {t("Nama Anda","Your name")},modifier=Modifier.weight(1f,fill=false),color=Color.White,fontSize=18.sp,fontWeight=FontWeight.Black,maxLines=1,overflow=TextOverflow.Ellipsis)
                            if(state.coinCrown){Spacer(Modifier.width(5.dp));Text("♛",color=coinColor,fontSize=20.sp,modifier=Modifier.testTag("profile-coin-crown"))}
                        }
                        Text(if(state.donationTier!=null)t("DONATUR ","SUPPORTER ")+state.donationTier.uppercase() else "CINVO MEMBER",color=if(state.donationTier!=null)badgeColor(state.donationTier) else Color(0xFFD5C2F1),fontSize=10.sp,fontWeight=FontWeight.Bold,letterSpacing=.6.sp)
                    }
                }
            }
            Column(Modifier.fillMaxWidth().padding(horizontal=20.dp)) {
                Spacer(Modifier.height(12.dp));TextButton(onClick=onChooseAvatar,enabled=!state.busy){Text(t("Ubah foto profil","Change profile photo"),color=Color(0xFFCCB2FF))}
                Spacer(Modifier.height(8.dp));Text(t("Nama tampilan","Display name"),color=Color.White,fontWeight=FontWeight.Bold,fontSize=14.sp)
                Spacer(Modifier.height(7.dp));OutlinedTextField(value=state.displayName,onValueChange=onName,enabled=!state.busy,modifier=Modifier.fillMaxWidth().testTag("profile-display-name"),singleLine=true,shape=RoundedCornerShape(16.dp),supportingText={Text(t("Maksimal 60 karakter","Up to 60 characters"),color=profileMuted)})
                Spacer(Modifier.height(16.dp));Text(t("Pilih sampul CINVO","Choose a CINVO cover"),color=Color.White,fontWeight=FontWeight.Bold,fontSize=14.sp)
                Text(t("Bisa diganti kapan saja","Change it whenever you like"),color=profileMuted,fontSize=11.sp)
                Spacer(Modifier.height(10.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                    listOf("aurora" to "Aurora","ocean" to "Ocean","sunset" to "Sunset").forEach { (id,label) ->
                        val image=coverImage(id);val selected=state.coverId==id
                        Column(Modifier.width(120.dp).clickable(enabled=!state.busy){onCover(id)}.testTag("profile-cover-"+id)) {
                            Box(Modifier.fillMaxWidth().height(70.dp).clip(RoundedCornerShape(14.dp)).background(profilePanel).border(if(selected)2.dp else 1.dp,if(selected)Color(0xFFC2A2FF) else Color(0xFF453A53),RoundedCornerShape(14.dp))) {
                                if(image!=null)Image(image,contentDescription=null,contentScale=ContentScale.Crop,modifier=Modifier.fillMaxSize().padding(3.dp))
                                if(selected)Text("✓",color=Color.White,fontSize=15.sp,modifier=Modifier.align(Alignment.TopEnd).background(Color(0xFF7950B4),CircleShape).padding(horizontal=6.dp))
                            }
                            Spacer(Modifier.height(5.dp));Text(label,color=if(selected)Color.White else profileMuted,fontSize=11.sp)
                        }
                    }
                }
                Spacer(Modifier.height(20.dp));Text(t("Nama, foto, dan sampul terlihat oleh pengguna lain di profil dan komentar.","Your name, photo and cover are visible to others on your profile and comments."),color=profileMuted,fontSize=12.sp,lineHeight=18.sp)
                if(state.error!=null){Spacer(Modifier.height(8.dp));Text(state.error,color=Color(0xFFFFB4B7),fontSize=12.sp)}
                Spacer(Modifier.height(16.dp));Button(onClick=onSave,enabled=!state.busy&&state.displayName.isNotBlank(),modifier=Modifier.fillMaxWidth().height(52.dp).testTag("profile-save"),shape=RoundedCornerShape(16.dp),colors=ButtonDefaults.buttonColors(containerColor=Color(0xFF8D60D8))){Text(t("Simpan profil","Save profile"),fontWeight=FontWeight.Bold)}
                if(state.busy){Spacer(Modifier.height(10.dp));LinearProgressIndicator(Modifier.fillMaxWidth())}
            }
        }
    }
}
