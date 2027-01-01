package com.example.nothingisland

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.drawable.AdaptiveIconDrawable
import android.os.Build
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val slots=listOf("shortcut_left","shortcut_right")
private data class Choice(val pkg:String,val name:String)
private fun choices(pm:PackageManager):List<Choice> {
 val intent=Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
 return pm.queryIntentActivities(intent,0).filter{it.activityInfo.exported}
  .distinctBy{it.activityInfo.packageName}.map{
   val pkg=it.activityInfo.packageName
   Choice(pkg,runCatching{it.loadLabel(pm).toString()}.getOrDefault(pkg))
  }.sortedBy{it.name.lowercase()}
}

@Composable
internal fun StandbySettings(prefs:SharedPreferences,ja:Boolean,refresh:()->Unit){
 val pm=LocalContext.current.packageManager
 fun tr(j:String,e:String)=if(ja)j else e
 var picker by rememberSaveable{mutableStateOf<String?>(null)}
 @Composable fun option(key:String,label:String,default:Boolean=false):Boolean{
  var value by remember(key){mutableStateOf(prefs.getBoolean(key,default))}
  Row(Modifier.fillMaxWidth().heightIn(min=60.dp).toggleable(value,role=Role.Switch){
   value=it;prefs.edit().putBoolean(key,it).apply();refresh()
  }.padding(horizontal=16.dp),verticalAlignment=Alignment.CenterVertically){
   Text(label,Modifier.weight(1f),fontSize=17.sp)
   Switch(value,null)
  }
  return value
 }
 Card(shape=androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
      colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface)){
  val always=option("always_island",tr("Islandを常に表示","Always show Island"))
  Column {
   Column {
    val idle=always && option("standby_shortcuts",tr("待機中にショートカットを表示","Show shortcuts while idle"))
    val hold=option("hold_shortcuts",tr("長押しでショートカットを表示","Hold for shortcuts"),true)
    val show=idle || hold
    if(show)Row(Modifier.fillMaxWidth().padding(start=12.dp,end=12.dp,bottom=12.dp),
     horizontalArrangement=Arrangement.spacedBy(10.dp)){
     slots.forEachIndexed { i,key->
      val title=if(i==0)tr("左のアプリ","Left app") else tr("右のアプリ","Right app")
      val pkg=prefs.getString(key,null)
      val name=remember(pkg,picker){if(pkg==null)tr("未設定","Not set") else runCatching{
       pm.getApplicationLabel(pm.getApplicationInfo(pkg,0)).toString()
      }.getOrDefault(tr("利用できません","Unavailable"))}
      val enabledKey=key+"_enabled"
      var enabled by remember(pkg,picker){mutableStateOf(pkg!=null && prefs.getBoolean(enabledKey,true))}
      Surface(Modifier.weight(1f),shape=androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
       color=MaterialTheme.colorScheme.surfaceVariant.copy(alpha=.45f)){
       Column(horizontalAlignment=Alignment.CenterHorizontally){
        Column(Modifier.fillMaxWidth().clickable{picker=key}.padding(start=6.dp,end=6.dp,top=12.dp,bottom=4.dp),
         horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(6.dp)){
         Text(title,fontSize=14.sp,color=MaterialTheme.colorScheme.onSurfaceVariant)
         AppIcon(pm,pkg,40)
         Text(name,fontSize=15.sp,maxLines=1,overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        }
        Switch(enabled,{on->
         if(pkg==null)picker=key else{
          enabled=on;prefs.edit().putBoolean(enabledKey,on).apply();refresh()
         }
        },modifier=Modifier.semantics{contentDescription=title})
       }
      }
     }
    }
   }
  }
 }
 picker?.let{key->
  var search by rememberSaveable(key){mutableStateOf("")}
  val apps by produceState<List<Choice>?>(null,key){value=withContext(Dispatchers.IO){choices(pm)}}
  fun select(pkg:String?){
   prefs.edit().putString(key,pkg).putBoolean(key+"_enabled",pkg!=null).apply()
   picker=null;refresh()
  }
  AlertDialog(onDismissRequest={picker=null},
   title={Text(if(key==slots.first())tr("左のアプリ","Left app") else tr("右のアプリ","Right app"))},
   text={Column{
    OutlinedTextField(search,{search=it},label={Text(tr("アプリ名で検索","Search apps"))},singleLine=true)
    val visible=apps?.filter{it.name.contains(search.trim(),true)||it.pkg.contains(search.trim(),true)}
    if(visible==null)LinearProgressIndicator(Modifier.fillMaxWidth())
    else if(visible.isEmpty())Text(tr("一致するアプリはありません","No matching apps"))
    else LazyColumn(Modifier.heightIn(max=360.dp)){
     items(visible,key={it.pkg}){app->
      Row(Modifier.fillMaxWidth().clickable{select(app.pkg)}.padding(vertical=10.dp),verticalAlignment=Alignment.CenterVertically){
       AppIcon(pm,app.pkg,32)
       Spacer(Modifier.width(12.dp));Text(app.name)
      }
     }
    }
   }},
   confirmButton={TextButton(onClick={picker=null}){Text(tr("キャンセル","Cancel"))}},
   dismissButton={TextButton(onClick={select(null)}){Text(tr("割り当てを解除","Clear selection"))}})
 }
}

@Composable
private fun AppIcon(pm:PackageManager,pkg:String?,size:Int){
 val icon by produceState<Bitmap?>(null,pkg){
  value=null
  if(pkg!=null)value=withContext(Dispatchers.IO){runCatching{
   val d=pm.getApplicationIcon(pkg)
   Bitmap.createBitmap(128,128,Bitmap.Config.ARGB_8888).also{d.setBounds(0,0,128,128);d.draw(Canvas(it))}
  }.getOrNull()}
 }
 Box(Modifier.size(size.dp),contentAlignment=Alignment.Center){
  icon?.let{Image(it.asImageBitmap(),null,Modifier.fillMaxSize())}
   ?:Text(if(pkg==null)"＋" else "…",fontSize=22.sp)
 }
}

internal fun standbyApps(prefs:SharedPreferences,temporary:Boolean=false)=slots.map{key->
 if((if(temporary)prefs.getBoolean("hold_shortcuts",true) else prefs.getBoolean("standby_shortcuts",false)) && prefs.getBoolean(key+"_enabled",true))prefs.getString(key,null) else null
}

internal fun FrameLayout.addStandbyApp(pkg:String,left:Int,widthPx:Int,iconSize:Int,launch:()->Unit,design:()->Boolean){
 val pm=context.packageManager
 val icon=runCatching{pm.getApplicationIcon(pkg)}.getOrNull()?:return
 val mono=if(Build.VERSION.SDK_INT>=33 && icon is AdaptiveIconDrawable)icon.monochrome else null
 val button=ImageView(context).apply{
  contentDescription=runCatching{pm.getApplicationLabel(pm.getApplicationInfo(pkg,0))}.getOrDefault(pkg)
  scaleType=ImageView.ScaleType.FIT_CENTER
  setImageDrawable(mono?:icon)
  if(mono!=null)setColorFilter(android.graphics.Color.WHITE)
  else colorFilter=ColorMatrixColorFilter(ColorMatrix().apply{setSaturation(0f)})
  val size=minOf(widthPx,if(mono!=null)iconSize*3/2 else iconSize)
  val pad=(widthPx-size)/2
  setPadding(pad,0,pad,0)
  setOnClickListener{launch()}
  setOnLongClickListener{design()}
 }
 addView(button,FrameLayout.LayoutParams(widthPx,-1,Gravity.LEFT).apply{leftMargin=left})
}
