package com.example.nothingisland

import android.Manifest
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.ui.zIndex
import androidx.compose.ui.unit.IntOffset
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.border
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight

import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.*

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {
 private val prefs by lazy { getSharedPreferences("island", MODE_PRIVATE) }
 private val headingFont by lazy { FontFamily(IslandFonts.type()) }
 private var phoneAllowed by mutableStateOf(false)
 private var btAllowed by mutableStateOf(false)
 private var overlayAllowed by mutableStateOf(false)
 private var touchAllowed by mutableStateOf(false)
 private var listenerAllowed by mutableStateOf(false)
 private fun refreshPermissions(){
  val phone=checkSelfPermission(Manifest.permission.READ_PHONE_STATE)==android.content.pm.PackageManager.PERMISSION_GRANTED
  val bt=Build.VERSION.SDK_INT<31||checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)==android.content.pm.PackageManager.PERMISSION_GRANTED
  val changed=phone!=phoneAllowed||bt!=btAllowed
  phoneAllowed=phone
  btAllowed=bt
  overlayAllowed=Settings.canDrawOverlays(this)
  if(changed&&overlayAllowed&&IslandOverlayService.running)command("refresh")
  val component=android.content.ComponentName(this,IslandTouchService::class.java)
  touchAllowed=Settings.Secure.getString(contentResolver,Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty().split(':').any{android.content.ComponentName.unflattenFromString(it)==component}
  listenerAllowed=androidx.core.app.NotificationManagerCompat.getEnabledListenerPackages(this).contains(packageName)
 }
 private fun openSetting(action:String,uri:Uri?=null){runCatching{startActivity(Intent(action).apply{if(uri!=null)data=uri})}.onFailure{android.widget.Toast.makeText(this,"設定を開けません / Unable to open settings",0).show()}}
 override fun onResume() { super.onResume(); refreshPermissions(); btAllowed = Build.VERSION.SDK_INT<31 || checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)==android.content.pm.PackageManager.PERMISSION_GRANTED }
 override fun onRequestPermissionsResult(requestCode:Int,permissions:Array<String>,grantResults:IntArray){super.onRequestPermissionsResult(requestCode,permissions,grantResults);refreshPermissions()}
 private var swatch by mutableStateOf<android.graphics.Bitmap?>(null)
 private var loadingSwatch by mutableStateOf(false)
 private val chooseSwatch=registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.GetContent()){uri->
  if(uri!=null && !loadingSwatch){
   loadingSwatch=true
   Thread{
    val result=runCatching{GlassSource.load(applicationContext,uri)}
    runOnUiThread{
     loadingSwatch=false
     result.onSuccess{
      swatch=it
      if(IslandOverlayService.running)command("refresh")
     }.onFailure{android.widget.Toast.makeText(this,"画像を読み込めません / Cannot load image",0).show()}
    }
   }.start()
  }
 }
 private fun command(action: String, demo: String = "music") {
  val i = Intent(this, IslandOverlayService::class.java).setAction(action).putExtra("demo", demo)
  if (action == "stop") {if(IslandOverlayService.running)startService(i) else stopService(i)} else if (Settings.canDrawOverlays(this)) startForegroundService(i)
 }
 private var openUpdates by mutableStateOf(false)
 private var showDesign by mutableStateOf(false)
 override fun onNewIntent(intent:Intent){
  super.onNewIntent(intent)
  openUpdates=intent.action==UpdateAlerts.OPEN
  showDesign=intent.action=="open_design"
 }
 override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState)
  UpdateAlerts.restore(this)
  openUpdates=savedInstanceState==null && intent.action==UpdateAlerts.OPEN
  showDesign=savedInstanceState==null && intent.action=="open_design"
  if(!prefs.contains("boost_notifications"))prefs.edit().putBoolean("boost_notifications",
    prefs.getBoolean("boost_line",true) && prefs.getBoolean("boost_discord",true)).apply()
  swatch=GlassSource.selected(this); refreshPermissions(); if(!prefs.getBoolean("clock46",false)) prefs.edit().putBoolean("clock46",true).putBoolean("alarm",true).apply(); setContent { Screen() } }
 @Composable private fun Screen() {
  var page by rememberSaveable(key="publicPage") { mutableStateOf(if(prefs.getBoolean("setup_completed",false)||(overlayAllowed&&touchAllowed&&listenerAllowed)) "home" else "setup") }; 
  if(openUpdates) LaunchedEffect(Unit){page="updates";openUpdates=false}
  if(showDesign) LaunchedEffect(Unit){page="design";showDesign=false}
  if(page in setOf("enrollment","reviewSetup","tester","seekTest")){
   LaunchedEffect(page){page="home"}
   return
  }
  var setupStep by rememberSaveable { mutableStateOf(0) };  var enabled by remember { mutableStateOf(IslandOverlayService.running) }
  var lang by remember { mutableStateOf(prefs.getString("lang", "system") ?: "system") }
  var theme by remember { mutableStateOf(prefs.getString("theme", "system") ?: "system") }
  val locale = if(lang=="system") java.util.Locale.getDefault().toLanguageTag() else lang
  val ja = locale.startsWith("ja")
  fun tr(j:String,e:String)=if(ja)j else IslandLanguages.translate(locale,e)
  val dark = theme == "dark" || (theme == "system" && isSystemInDarkTheme())
  val fg=if(dark)Color.White else Color.Black
  val base=if(dark)darkColorScheme() else lightColorScheme()
  val colors=base.copy(primary=fg,onPrimary=if(dark)Color.Black else Color.White,primaryContainer=if(dark)Color(0xff333333)else Color(0xffdddddd),onPrimaryContainer=fg,secondary=fg,onSecondary=if(dark)Color.Black else Color.White,secondaryContainer=if(dark)Color(0xff333333)else Color(0xffdddddd),onSecondaryContainer=fg,tertiary=fg,onTertiary=if(dark)Color.Black else Color.White,tertiaryContainer=if(dark)Color(0xff333333)else Color(0xffdddddd),onTertiaryContainer=fg,background=if(dark)Color(0xff101010)else Color(0xffefefef),onBackground=fg,surface=if(dark)Color(0xff202020)else Color.White,onSurface=fg,surfaceVariant=if(dark)Color(0xff292929)else Color(0xffe8e8e8),onSurfaceVariant=if(dark)Color(0xffcccccc)else Color(0xff444444),outline=Color.Gray,outlineVariant=Color(0xff999999),surfaceTint=Color.Transparent,surfaceContainer=if(dark)Color(0xff202020)else Color.White,surfaceContainerHigh=if(dark)Color(0xff252525)else Color.White,surfaceContainerHighest=if(dark)Color(0xff303030)else Color(0xffeeeeee),inverseSurface=if(dark)Color.White else Color.Black,inverseOnSurface=if(dark)Color.Black else Color.White,inversePrimary=if(dark)Color.Black else Color.White,error=fg)
  val sections = listOf("quickUpdates" to tr("ソフトウェアアップデート","Software update"),"updates" to tr("ソフトウェアアップデート","Software update"),"history" to tr("変更履歴","Change history"),"setup" to tr("初回セットアップ","Setup"),"design" to tr("デザイン","Design"),"events" to tr("表示アプリ","Displayed apps"),"lock" to tr("ロック画面","Lock screen"),"general" to tr("システム設定","System settings"),"appearance" to tr("位置・サイズ調節","Position & size"),"motion" to tr("アニメーション設定","Animation"),"diagnostics" to tr("通知と権限","Notifications & permissions"),"about" to tr("アプリ情報","App info"),"feedback" to tr("フィードバック","Feedback"),"support" to tr("サポート情報","Support"),"apps" to tr("対応アプリ一覧","Supported apps"),"priority" to tr("表示の優先順位","Display priority"),"language" to tr("言語","Language"),"theme" to tr("テーマ","Theme"),"licenses" to tr("オープンソースライセンス","Open source licenses"))
  var feedbackOrigin by rememberSaveable{mutableStateOf("support")}
  val inSetup=page=="setup"
  fun back(){page=when(page){"appearance","motion"->"design";"updates","about","diagnostics","language","theme"->"general";"apps","priority"->"events";"feedback"->feedbackOrigin;"support","licenses","history"->"about";else->"home"}}
  BackHandler(page!="home"){if(inSetup&&setupStep>0)setupStep-- else back()}
  MaterialTheme(colorScheme=colors) { Surface(Modifier.fillMaxSize(),color=colors.background) {
   UpdateWelcome(ja,inSetup){page="updates"}
   SideEffect { androidx.core.view.WindowCompat.getInsetsController(window,window.decorView).isAppearanceLightStatusBars=!dark; androidx.core.view.WindowCompat.getInsetsController(window,window.decorView).isAppearanceLightNavigationBars=!dark }
   Column(Modifier.fillMaxSize().systemBarsPadding().padding(horizontal=16.dp)) {
    if(page!="home"&&!inSetup) Row(Modifier.fillMaxWidth().heightIn(min=60.dp),verticalAlignment=Alignment.CenterVertically) {
     IconButton(onClick={back()},modifier=Modifier.semantics{contentDescription=tr("戻る","Back")}){Text("←",fontSize=26.sp)}
     Text(sections.first{it.first==page}.second,Modifier.weight(1f).semantics{heading()},fontSize=22.sp,lineHeight=28.sp,fontFamily=headingFont)
    }
    if(inSetup) { SetupWizard(setupStep,{setupStep=it},locale,overlayAllowed,listenerAllowed,touchAllowed,btAllowed,phoneAllowed,{requestPermissions(arrayOf(Manifest.permission.BLUETOOTH_CONNECT),10)},{requestPermissions(arrayOf(Manifest.permission.READ_PHONE_STATE),12)},{openSetting(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:$packageName"))},{openSetting(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)},{openSetting(Settings.ACTION_ACCESSIBILITY_SETTINGS)},{setupStep=0;run{prefs.edit().putBoolean("setup_completed",true).apply();page="home"}}) } else key(page) {
    val scroll=rememberScrollState()
    val body:@Composable ()->Unit={
    Column(Modifier.fillMaxSize().verticalScroll(scroll),verticalArrangement=Arrangement.spacedBy(2.dp)) {
    if(page=="home")Text("Dot Island",Modifier.padding(start=6.dp,top=34.dp,bottom=22.dp).semantics{heading()},fontSize=36.sp,fontFamily=headingFont)
    when(page) {
     "home" -> {
      if(!overlayAllowed||!touchAllowed||!listenerAllowed) Menu(tr("権限の設定を確認","Check permissions")){page="setup"}
      Card(shape=groupShape(0,3),colors=CardDefaults.cardColors(containerColor=colors.surface)){Row(Modifier.fillMaxWidth().heightIn(min=68.dp).padding(horizontal=16.dp,vertical=10.dp),verticalAlignment=Alignment.CenterVertically){Text(tr("Dot Islandを起動","Enable Dot Island"),Modifier.weight(1f),fontSize=18.sp);Switch(enabled,{v->if(v&&(!overlayAllowed||!touchAllowed||!listenerAllowed)){page="setup"}else{enabled=v;command(if(v)"start" else "stop")}})}}
      Menu(tr("ユーザー補助設定","Accessibility settings"),index=1,count=3,
       sub=if(touchAllowed)tr("オン","On") else tr("オフ","Off")){
       openSetting(Settings.ACTION_ACCESSIBILITY_SETTINGS)
      }
      Menu(tr("アップデートを確認","Check for updates"),index=2,count=3,
       sub=tr("現在のバージョン","Current version")+" "+BuildConfig.VERSION_NAME){
       page="quickUpdates"
      }
      Spacer(Modifier.height(24.dp))
      val tabs=sections.filter{it.first in listOf("design","events","lock","general")}
      val details=mapOf("design" to tr("外観、位置、アニメーション","Style, position and motion"),
       "events" to tr("通知するアプリ、優先順位、音楽","Notifications, priority and music"),
       "lock" to tr("プレーヤーと背景","Player and background"),
       "general" to tr("言語、テーマ、権限","Language, theme and permissions"))
      tabs.forEachIndexed{index,(id,label)->Menu(label,index=index,count=tabs.size,sub=details[id].orEmpty(),minHeight=68){page=id}}
      Spacer(Modifier.height(24.dp))
      Menu(tr("フィードバック","Feedback"),sub=tr("ご要望や不具合をメールで送信","Send using your email app")){feedbackOrigin="home";page="feedback"}
      Spacer(Modifier.height(48.dp))

     }
     "appearance" -> {
      SettingSlider(tr("幅","Width"),"width",151,76..240);SettingSlider(tr("高さ","Height"),"height",43,26..60);SettingSlider(tr("上部位置","Top offset"),"top",0,0..80);SettingSlider(tr("間隔","Gap"),"gap",6,2..16)
      CameraPosition(ja)
     }
     "design" -> {
      if(ChoiceGroup(tr("拡大時のデザイン","Expanded style"),"glass",tr("ブラック","Black"),"Liquid Glass")){
       GlassControls(ja)
      }
      Spacer(Modifier.height(14.dp))
      StandbySettings(prefs,ja){if(IslandOverlayService.running)command("refresh")}
      Text(tr("縮小中のIslandを長押しすると、左右のアプリを最大10秒間表示します。アプリを開くと元の表示に戻ります。常時表示がオフでも使えます。","Hold a compact Island to show shortcuts for up to 10 seconds, even when Always show Island is off. Opening an app restores the previous view."),Modifier.padding(horizontal=16.dp,vertical=10.dp),fontSize=14.sp,lineHeight=20.sp,color=colors.onSurfaceVariant)
      Toggle(tr("画面焼け対策","Screen protection"),"screen_care",true)
      Menu(tr("位置・サイズ調節","Position & size"),index=0,count=2){page="appearance"}; Menu(tr("アニメーション設定","Animation"),index=1,count=2){page="motion"}
      ChoiceGroup(tr("音楽プレーヤーのサイズ","Music player size"),"dynamic_music",tr("コンパクトサイズ","Compact size"),tr("Dynamicサイズ","Dynamic size")) {
       var integrated by remember { mutableStateOf(!prefs.getBoolean("compact_detached",false)) }
       Row(Modifier.fillMaxWidth().heightIn(min=54.dp).toggleable(integrated,role=Role.Switch){
        integrated=it
        prefs.edit().putBoolean("compact_detached",!it).apply()
        if(IslandOverlayService.running)command("refresh")
       }.padding(start=28.dp,end=16.dp),verticalAlignment=Alignment.CenterVertically){
        Text(tr("カメラと一体化","Integrate with camera"),Modifier.weight(1f),fontSize=16.sp)
        Switch(integrated,null)
       }
      }
      ChoiceGroup(tr("サブアイコンの形状","Secondary icon shape"),"round_sub_icons",tr("角丸四角","Rounded square"),tr("丸型","Circle")) }
     "motion" -> {
      Toggle(tr("表示切り替えアニメーション","Animate content switches"),"motion_swap",true)
      SettingSlider(tr("アニメーション時間","Animation duration"),"motionDuration",400,200..600,"ms");SettingSlider(tr("弾力","Bounce"),"bounce",20,0..20,"%");SettingSlider(tr("波形サイズ","Wave size"),"waveScale",95,50..120,"%");SettingSlider(tr("波形更新間隔","Wave interval"),"waveSpeed",220,120..500,"ms")
     }
     "events" -> {
      Menu(tr("対応アプリ一覧","Supported apps"),index=0,count=2,sub=tr("アプリごとの通知のオン・オフ","Choose which apps appear")){page="apps"}
      Menu(tr("表示の優先順位","Display priority"),index=1,count=2,sub=tr("通話や音楽などの表示順を変更","Reorder calls, music and other events")){page="priority"}
      SectionTitle(tr("切り替え時の表示","Show changes"))
      Toggle(tr("消音・バイブ・着信音","Ringer mode"),"ringer",true,0,2)
      Toggle(tr("ライトの点灯・消灯","Flashlight on/off"),"torch",true,1,2)
      SectionTitle(tr("音楽の一時停止後","When music is paused"))
      var keepMusic by remember{mutableStateOf(prefs.getBoolean("music_keep_paused",false))}
      var hideAfter by remember{mutableIntStateOf(prefs.getInt("music_hide_sec",30).coerceIn(0,300))}
      fun savePauseDelay(n:Int){
       hideAfter=n.coerceIn(0,300)
       prefs.edit().putInt("music_hide_sec",hideAfter).apply()
       if(IslandOverlayService.running)command("pausePolicy")
      }
      Card(Modifier.fillMaxWidth(),colors=CardDefaults.cardColors(containerColor=colors.surface),shape=groupShape(0,if(keepMusic)1 else 2)){
       Row(Modifier.fillMaxWidth().heightIn(min=60.dp).padding(horizontal=16.dp),verticalAlignment=Alignment.CenterVertically){
        Text(tr("常に表示","Always show"),Modifier.weight(1f),fontSize=18.sp)
        Switch(keepMusic,{keepMusic=it;prefs.edit().putBoolean("music_keep_paused",it).apply();if(IslandOverlayService.running)command("pausePolicy")},colors=SwitchDefaults.colors(checkedThumbColor=Color.White,checkedTrackColor=if(dark)Color(0xff666666)else Color.Black))
       }
      }
      if(!keepMusic){
       Card(Modifier.fillMaxWidth(),colors=CardDefaults.cardColors(containerColor=colors.surface),shape=groupShape(1,2)){
        Column(Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=12.dp)){
         Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
          Text(tr("非表示までの時間","Hide after"),Modifier.weight(1f),fontSize=16.sp)
          Text(if(hideAfter==0)tr("すぐに","Immediately") else if(hideAfter%60==0)tr("${hideAfter/60}分","${hideAfter/60} min") else tr("${hideAfter}秒","${hideAfter} s"),fontSize=16.sp)
         }
         Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
          IconButton(onClick={savePauseDelay(hideAfter-1)},enabled=hideAfter>0){Text("−",fontSize=24.sp)}
          Slider(value=hideAfter.toFloat(),onValueChange={hideAfter=it.roundToInt()},valueRange=0f..300f,onValueChangeFinished={savePauseDelay(hideAfter)},modifier=Modifier.weight(1f))
          IconButton(onClick={savePauseDelay(hideAfter+1)},enabled=hideAfter<300){Text("+",fontSize=24.sp)}
         }
        }
       }
      }
      Text(if(keepMusic)tr("音楽アプリから再生情報を取得できる間、Islandに表示します。","Keep the player on the Island while the media session is available.") else tr("0秒から5分まで。再生すると再び表示されます。","Choose 0–300 seconds. Playback brings the player back."),Modifier.padding(horizontal=12.dp,vertical=8.dp),fontSize=13.sp,color=colors.onSurfaceVariant)
      SectionTitle(tr("一時的に優先する項目","Temporary priority"))
      SettingSlider(tr("表示時間","Duration"),"boost_seconds",3,1..10,"s")
      Spacer(Modifier.height(6.dp))
      val temporary=listOf("bluetooth" to "Bluetooth","charging" to tr("充電","Charging"),"notifications" to tr("通知","Notifications"),"quickshare" to "Quick Share")
      temporary.forEachIndexed{i,(id,label)->Toggle(label,"boost_"+id,true,i,temporary.size)}
     }
     "priority" -> {
      Text(tr("上の項目ほど優先されます。左の三本線をドラッグして並べ替えます。","Higher items take priority. Drag the handles to reorder."),Modifier.padding(horizontal=8.dp,vertical=12.dp),fontSize=14.sp,lineHeight=20.sp,color=colors.onSurfaceVariant)
      val labels=mapOf("call" to tr("通話","Calls"),"unlock" to tr("ロック解除演出","Unlock animation"),"alarm" to tr("アラーム","Alarm"),"download" to tr("ダウンロード","Downloads"),"music" to tr("音楽","Music"),"charging" to tr("充電","Charging"),"bluetooth" to "Bluetooth")
      var order by remember{mutableStateOf(ChatPolicy.visibleOrder(prefs.getString("priority_order",null)))}
      val rowHeight=with(LocalDensity.current){maxOf(60.dp,44.sp.toDp()+12.dp)}; val rowStep=with(LocalDensity.current){(rowHeight+2.dp).toPx()}; var dragged by remember { mutableStateOf<String?>(null) }; var dragY by remember { mutableFloatStateOf(0f) }
      order.forEachIndexed { index,item -> key(item) {
       var checked by remember { mutableStateOf(prefs.getBoolean(item,true)) }
       val displaced=remember { Animatable(0f) }; var lastIndex by remember { mutableIntStateOf(index) }
       LaunchedEffect(index) { val previous=lastIndex; lastIndex=index; if(dragged!=item && previous!=index){displaced.snapTo(displaced.value+(previous-index)*rowStep);displaced.animateTo(0f,tween(150))}else displaced.snapTo(0f) }
       Card(modifier=Modifier.zIndex(if(dragged==item) 1f else 0f).offset { IntOffset(0,if(dragged==item) dragY.roundToInt() else displaced.value.roundToInt()) },colors=CardDefaults.cardColors(containerColor=colors.surface),shape=groupShape(index,order.size)) {
        Row(Modifier.fillMaxWidth().height(rowHeight).padding(horizontal=12.dp),verticalAlignment=Alignment.CenterVertically){
         Canvas(Modifier.size(48.dp).semantics{
          contentDescription=labels[item].orEmpty()
          customActions=listOf(-1,1).mapNotNull{step->
           if(index+step !in order.indices)null else CustomAccessibilityAction(if(step<0)tr("上へ","Move up") else tr("下へ","Move down")){
            val next=order.toMutableList();next.add(index+step,next.removeAt(index));order=next
            prefs.edit().putString("priority_order",ChatPolicy.saveOrder(prefs.getString("priority_order",null),order)).apply()
            if(IslandOverlayService.running)command("refresh")
            true
           }
          }
         }.pointerInput(item,rowStep){var total=0f;var startIndex=0;detectDragGestures(onDragStart={total=0f;startIndex=order.indexOf(item);dragged=item;dragY=0f},onDragEnd={dragged=null;dragY=0f;prefs.edit().putString("priority_order",ChatPolicy.saveOrder(prefs.getString("priority_order",null),order)).apply();if(IslandOverlayService.running)command("refresh")},onDragCancel={dragged=null;dragY=0f;prefs.edit().putString("priority_order",ChatPolicy.saveOrder(prefs.getString("priority_order",null),order)).apply();if(IslandOverlayService.running)command("refresh")}){change,amount->change.consume();total=(total+amount.y).coerceIn(-startIndex*rowStep,(order.lastIndex-startIndex)*rowStep);val from=order.indexOf(item);val to=(startIndex+ (total/rowStep).roundToInt()).coerceIn(order.indices);if(from>=0&&to!=from){val next=order.toMutableList();next.removeAt(from);next.add(to,item);order=next};dragY=total-(to-startIndex)*rowStep}}){for(y in listOf(.35f,.5f,.65f))drawLine(colors.onSurfaceVariant,Offset(size.width*.3f,size.height*y),Offset(size.width*.7f,size.height*y),strokeWidth=2.dp.toPx())}
         Text(labels[item]?:item,Modifier.weight(1f),fontSize=17.sp,maxLines=2,lineHeight=20.sp)
         Switch(checked,{checked=it;prefs.edit().putBoolean(item,it).apply();if(IslandOverlayService.running)command("refresh")},colors=SwitchDefaults.colors(checkedThumbColor=Color.White,checkedTrackColor=if(dark)Color(0xff666666)else Color.Black,uncheckedThumbColor=Color.White,uncheckedTrackColor=Color(0xffaaaaaa),uncheckedBorderColor=Color.Transparent))
        }
       }
      }}
     }
     "lock" -> {Toggle(tr("ロック画面プレーヤー（試験版）","Lock screen player (experimental)"),"lock_player",false);Text(tr("音楽再生中の画面点灯時に自動表示を試みます。端末の制限で表示されない場合があります。","Attempts to open on screen wake during playback. Device restrictions may prevent launch."));var bg by remember { mutableStateOf(prefs.getString("lock_background",if(prefs.getBoolean("lock_blur",false))"blur" else "black") ?: "black") }; Spacer(Modifier.height(22.dp));Text(tr("背景スタイル","Background"),fontSize=18.sp,modifier=Modifier.padding(horizontal=8.dp)); listOf("black" to tr("ブラック","Black"),"blur" to tr("アルバムブラー","Album blur"),"white" to tr("ホワイト","White")).forEachIndexed{index,(id,label)->val choose={bg=id;prefs.edit().putString("lock_background",id).putBoolean("lock_blur",id=="blur").apply();Unit};Card(colors=CardDefaults.cardColors(containerColor=colors.surface),shape=groupShape(index,3)){Row(Modifier.fillMaxWidth().heightIn(min=60.dp).clickable{choose()}.padding(horizontal=16.dp),verticalAlignment=Alignment.CenterVertically){Text(label,Modifier.weight(1f),fontSize=18.sp);RadioButton(bg==id,{choose()})}}};Spacer(Modifier.height(22.dp));SettingSlider(tr("全体の位置","Vertical offset"),"lock_offset",140,72..180);if(bg=="blur"){SettingSlider(tr("ぼかしの強さ","Blur strength"),"lock_blur_radius",40,8..80);SettingSlider(tr("背景の明るさ","Background brightness"),"lock_brightness",55,15..100,"%")}}
     "updates","quickUpdates" -> UpdatePanel(ja,checkOnOpen=page=="quickUpdates")
     "general" -> {
      Menu(tr("言語","Language"),index=0,count=2,sub=IslandLanguages.names[lang] ?: tr("システムに従う","System")){page="language"};Menu(tr("テーマ","Theme"),index=1,count=2,sub=when(theme){"light"->tr("ライト","Light");"dark"->tr("ダーク","Dark");else->tr("システムに従う","System")}){page="theme"};Spacer(Modifier.height(20.dp));Menu(tr("通知と権限","Notifications & permissions"),index=0,count=3){page="diagnostics"};Menu(tr("ソフトウェアアップデート","Software update"),index=1,count=3){page="updates"};Menu(tr("アプリ情報","App info"),index=2,count=3){page="about"}}
     "language","theme" -> {val options=if(page=="language") listOf("system" to tr("システムに従う","System"))+IslandLanguages.names.toList() else listOf("system" to tr("システムに従う","System"),"light" to tr("ライト","Light"),"dark" to tr("ダーク","Dark"));options.forEach{(id,label)->val selected=if(page=="language")lang==id else theme==id;val choose={if(page=="language"){lang=id;prefs.edit().putString("lang",id).apply()}else{theme=id;prefs.edit().putString("theme",id).apply()}};Card(colors=CardDefaults.cardColors(containerColor=colors.surface)){Row(Modifier.fillMaxWidth().clickable{choose()}.padding(horizontal=16.dp),verticalAlignment=Alignment.CenterVertically){Text(label,Modifier.weight(1f),fontSize=18.sp);RadioButton(selected,{choose()})}}}}
     "apps" -> {
      var search by rememberSaveable{mutableStateOf("")}
      OutlinedTextField(search,{search=it},Modifier.fillMaxWidth(),singleLine=true,shape=RoundedCornerShape(18.dp),
       label={Text(tr("アプリ名で検索","Search apps"))},
       trailingIcon={if(search.isNotEmpty())TextButton(onClick={search=""}){Text(tr("消去","Clear"))}})
      Text(tr("Islandの表示だけが変わります。端末の通知設定はそのままです。","These switches only affect the Island."),Modifier.padding(horizontal=8.dp,vertical=10.dp),fontSize=14.sp,lineHeight=20.sp,color=colors.onSurfaceVariant)
      val lineSummary=IslandNotificationListener.lineSummary
      val messages=mutableListOf(
       AppSetting("LINE",ActivityHints.LINE,if(lineSummary.isBlank())tr("通話・新着通知","Calls and notifications") else tr("直近の着信","Last call")+" · "+lineSummary,"line"),
       AppSetting("Instagram",ActivityHints.INSTAGRAM,tr("DM・通話","DMs and calls"),"instagram"),
       AppSetting("Discord",ActivityHints.DISCORD,tr("通話・新着通知","Calls and notifications"),"discord"))
      val device=listOf(AppSetting(tr("Google 時計","Google Clock"),ActivityHints.CLOCK,tr("アラーム","Alarm"),"alarm","Google Clock"),
       AppSetting("Quick Share","com.google.android.gms",tr("送受信・転送の進捗","Transfer progress"),"quickshare"),
       AppSetting(tr("電話","Phone"),"com.google.android.dialer",tr("端末の電話アプリ","System dialer"),"dialer_alerts","Google Phone"))
      val music=listOf("Apple Music" to "com.apple.android.music","Spotify" to "com.spotify.music","SoundCloud" to MusicRemote.SOUNDCLOUD,"YouTube Music" to "com.google.android.apps.youtube.music",
       "LINE MUSIC" to "jp.linecorp.linemusic.android","Amazon Music" to "com.amazon.mp3").map{(name,pkg)->
       AppSetting(name,pkg,tr("再生中の表示","Now playing"),ChatPolicy.mediaKey(pkg),notificationKey=ChatPolicy.byPackage[pkg]?.kind)}
      val musicPackages=music.map{it.pkg}.toSet()
      ChatPolicy.apps.forEach{app->
       if(app.pkg !in musicPackages)messages.add(AppSetting(app.name(ja),app.pkg,if(app.dmOnly)tr("DMのみ","DMs only") else tr("通知","Notifications"),app.kind,app.name(!ja)))
      }
      val groups=listOf(tr("メッセージ・通知","Messages and notifications") to messages,tr("端末の機能","System apps") to device,tr("音楽","Music") to music)
      val query=search.trim()
      val matches=groups.map{(name,rows)->name to rows.filter{it.name.contains(query,true)||it.alias.contains(query,true)}}.filter{it.second.isNotEmpty()}
      if(matches.isEmpty())Text(tr("一致するアプリはありません","No matching apps"),Modifier.padding(16.dp))
      matches.forEach{(name,rows)->
       SectionTitle(name)
       rows.forEachIndexed{i,app->key(app.setting){AppRow(app.name,app.pkg,app.status,app.setting,i,rows.size,app.notificationKey,tr("通知","Notifications"))}}
      }
     }
     "diagnostics" -> {
      val allowed=tr("許可済み","Allowed")
      fun details(){openSetting(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:$packageName"))}
      if(Build.VERSION.SDK_INT>=31)Menu(tr("付近のデバイス","Nearby devices"),sub=if(btAllowed)allowed else tr("イヤホンの接続を検出（任意）","Detect headset connections (optional)")){if(btAllowed)details() else requestPermissions(arrayOf(Manifest.permission.BLUETOOTH_CONNECT),10)}
      Menu(tr("電話の状態","Phone state"),sub=if(phoneAllowed)allowed else tr("通常電話の着信と応答を検出（任意）","Detect incoming and answered calls (optional)")){if(phoneAllowed)details() else requestPermissions(arrayOf(Manifest.permission.READ_PHONE_STATE),12)}
      Menu(tr("アプリの権限を管理","Manage app permissions")){details()}
      val count=if(Build.VERSION.SDK_INT>=33)3 else 2;Menu(tr("ユーザー補助設定","Accessibility settings"),index=0,count=count){startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))};Menu(tr("通知アクセス設定","Notification access"),index=1,count=count){startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))};if(Build.VERSION.SDK_INT>=33)Menu(tr("通知権限","Notification permission"),index=2,count=count){requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS),11)}}
     "about" -> {
      AboutTiles()
      Spacer(Modifier.height(10.dp))
      Menu(tr("変更履歴","Change history")){page="history"};Menu(tr("サポート・不具合報告","Support & feedback")){page="support"};Menu(tr("オープンソースライセンス","Open source licenses")){page="licenses"}
     }
     "history" -> { HistoryPanel(ja) }
     "feedback" -> { FeedbackPanel(ja){page=feedbackOrigin} }

     "support" -> {Info(tr("サポート情報","Support"),tr("非公式アプリです。Nothingとの提携はありません。通知情報は端末内で処理します。","Unofficial app. Not affiliated with Nothing. Notification data is processed locally."));Menu(tr("フィードバック","Feedback")){feedbackOrigin="support";page="feedback"};Menu(tr("通知と権限","Notifications & permissions")){page="diagnostics"}}
     "licenses" -> {Text("AndroidX / Jetpack Compose — Apache License 2.0");TextButton(onClick={startActivity(Intent(Intent.ACTION_VIEW,Uri.parse("https://www.apache.org/licenses/LICENSE-2.0")))}){Text("Apache License 2.0")}}

    }
    Spacer(Modifier.height(28.dp))
    } }
    body()
   } }
  } }
 }
 @Composable internal fun Info(title:String,body:String){Card(colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface),shape=RoundedCornerShape(12.dp)){Column(Modifier.fillMaxWidth().padding(16.dp)){Text(title,fontSize=18.sp);Spacer(Modifier.height(6.dp));Text(body,fontSize=13.sp,color=MaterialTheme.colorScheme.onSurfaceVariant)}}}
 private fun groupShape(index:Int,count:Int)=RoundedCornerShape(topStart=if(index==0)20.dp else 4.dp,topEnd=if(index==0)20.dp else 4.dp,bottomStart=if(index==count-1)20.dp else 4.dp,bottomEnd=if(index==count-1)20.dp else 4.dp)
 @Composable internal fun Menu(label:String,icon:String="",index:Int=0,count:Int=1,sub:String="",minHeight:Int=60,action:()->Unit){val shape=groupShape(index,count);Card(shape=shape,colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface)){Row(Modifier.fillMaxWidth().heightIn(min=minHeight.dp).clickable(onClick=action).padding(horizontal=16.dp,vertical=8.dp),verticalAlignment=Alignment.CenterVertically){if(icon.isNotEmpty()){Text(icon,fontSize=22.sp);Spacer(Modifier.width(14.dp))};Column(Modifier.weight(1f)){Text(label,fontSize=17.sp,lineHeight=23.sp);if(sub.isNotEmpty())Text(sub,fontSize=14.sp,lineHeight=20.sp,color=MaterialTheme.colorScheme.onSurfaceVariant)}
 val ink=MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha=.72f)
 Canvas(Modifier.padding(start=12.dp).size(8.dp,14.dp)){
  drawLine(ink,Offset.Zero,Offset(size.width,size.height/2),2.dp.toPx())
  drawLine(ink,Offset(size.width,size.height/2),Offset(0f,size.height),2.dp.toPx())
 }
 }
 }}
 @Composable private fun AboutTiles(){val c=MaterialTheme.colorScheme.surface;BoxWithConstraints(Modifier.fillMaxWidth()){val side=(maxWidth-4.dp)/2;Box(Modifier.fillMaxWidth().height(side*2+4.dp)){Canvas(Modifier.fillMaxSize()){val w=(size.width-4.dp.toPx())/2;val g=4.dp.toPx();val r=14.dp.toPx();drawRoundRect(c,Offset.Zero,Size(w,w),CornerRadius(r));drawRoundRect(c,Offset(0f,w+g),Size(w,w),CornerRadius(r));drawRoundRect(c,Offset(w+g,0f),Size(w,2*w+g),CornerRadius(r));drawRoundRect(c,Offset(w*.33f,w-r),Size(w*.34f,g+2*r),CornerRadius(r/2));drawRoundRect(c,Offset(w-r,w*.33f),Size(g+2*r,w*.34f),CornerRadius(r/2))};Row(horizontalArrangement=Arrangement.spacedBy(4.dp)){Column(Modifier.width(side)){Column(Modifier.size(side).padding(14.dp)){Text("Dot Island",fontFamily=androidx.compose.ui.text.font.FontFamily.Monospace,fontSize=13.sp);Text(BuildConfig.VERSION_NAME,fontFamily=FontFamily(IslandFonts.dot()),fontSize=18.sp);Text("Build ${BuildConfig.VERSION_CODE}",fontSize=14.sp)};Spacer(Modifier.height(4.dp));Column(Modifier.size(side).padding(14.dp),verticalArrangement=Arrangement.Bottom){Text("CHANNEL",fontSize=14.sp);Text("Standard",fontSize=20.sp)}};Box(Modifier.width(side).height(side*2+4.dp).padding(14.dp)){androidx.compose.foundation.Image(painter=androidx.compose.ui.res.painterResource(R.drawable.island_icon),contentDescription="Dot Island",modifier=Modifier.align(Alignment.Center).fillMaxWidth(.85f).aspectRatio(1f).border(1.dp,MaterialTheme.colorScheme.outlineVariant,RoundedCornerShape(18.dp)));Text("Dot Island",Modifier.align(Alignment.BottomCenter),fontSize=18.sp)}}}}}
 private data class AppSetting(val name:String,val pkg:String,val status:String,val setting:String,val alias:String="",val notificationKey:String?=null)
 @Composable internal fun SectionTitle(title:String){
  Text(title,Modifier.padding(start=8.dp,end=8.dp,top=20.dp,bottom=7.dp).semantics{heading()},fontSize=16.sp,lineHeight=22.sp,fontWeight=FontWeight.Medium,color=MaterialTheme.colorScheme.onSurfaceVariant)
 }
 @Composable private fun AppRow(name:String,pkg:String,status:String,setting:String,index:Int,count:Int,notificationKey:String?,notificationLabel:String){
  var checked by remember(setting){mutableStateOf(prefs.getBoolean(setting,true))}
  fun change(on:Boolean){
   checked=on
   prefs.edit().putBoolean(setting,on).apply()
   if(IslandOverlayService.running)command(if(setting.startsWith("music_app_"))"mediaSettings" else "refresh")
  }
  val bitmap=remember(pkg){try{val d=packageManager.getApplicationIcon(pkg);val b=android.graphics.Bitmap.createBitmap(96,96,android.graphics.Bitmap.Config.ARGB_8888);d.setBounds(0,0,96,96);d.draw(android.graphics.Canvas(b));b.asImageBitmap()}catch(e:Exception){null}};Card(shape=groupShape(index,count),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface)){Row(Modifier.fillMaxWidth().toggleable(value=checked,role=Role.Switch,onValueChange={change(it)}).padding(12.dp),verticalAlignment=Alignment.CenterVertically){if(bitmap!=null)androidx.compose.foundation.Image(bitmap,null,Modifier.size(36.dp))else Box(Modifier.size(36.dp).background(MaterialTheme.colorScheme.surfaceVariant,RoundedCornerShape(8.dp)),contentAlignment=Alignment.Center){Text(name.take(1))};Spacer(Modifier.width(12.dp));Column(Modifier.weight(1f).padding(end=8.dp)){Text(name,fontSize=17.sp);Text(status,fontSize=14.sp,color=MaterialTheme.colorScheme.onSurfaceVariant)};Switch(checked,onCheckedChange=null)}
   if(notificationKey!=null){
    var notifications by remember(notificationKey){mutableStateOf(prefs.getBoolean(notificationKey,true))}
    Row(Modifier.fillMaxWidth().toggleable(value=notifications,role=Role.Switch){on->
     notifications=on
     prefs.edit().putBoolean(notificationKey,on).apply()
     if(IslandOverlayService.running)command("refresh")
    }.padding(start=60.dp,end=12.dp,bottom=8.dp),verticalAlignment=Alignment.CenterVertically){
     Text(notificationLabel,Modifier.weight(1f),fontSize=14.sp,color=MaterialTheme.colorScheme.onSurfaceVariant)
     Switch(notifications,onCheckedChange=null)
    }
   }
  }
 }
 @Composable private fun GlassControls(ja:Boolean){
  var alpha by remember{mutableStateOf(prefs.getInt("glass_alpha_classic",GlassOptics.transparency))}
  var blur by remember{mutableStateOf(prefs.getInt("glass_blur",GlassOptics.blur))}
  val texture=remember(blur){glassPreview(blur)}
  val density=LocalDensity.current.density
  val preview=remember(alpha,texture,density,swatch){GlassSurface(38*density,density,alpha,if(swatch==null)texture else null,art=swatch,blur=blur)}
  Box(Modifier.padding(vertical=10.dp).fillMaxWidth(),contentAlignment=Alignment.Center){
   androidx.compose.ui.viewinterop.AndroidView(
    factory={android.view.View(it)},modifier=Modifier.fillMaxWidth().height(76.dp),
    update={v->
     v.background=preview
     v.setOnTouchListener{_,ev->
      if(ev.actionMasked==android.view.MotionEvent.ACTION_DOWN)preview.press(ev.x,ev.y)
      true
     }
    })
   Text("Dot Island",color=Color.White,fontSize=18.sp)
  }
  fun commit(){
   prefs.edit().putInt("glass_alpha_classic",alpha).putInt("glass_blur",blur).apply()
   if(IslandOverlayService.running)command("refresh")
  }
  @Composable fun control(label:String,n:Int,change:(Int)->Unit){
   Column(Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=4.dp)){
    Row(verticalAlignment=Alignment.CenterVertically){
     Text(label,Modifier.weight(1f),fontSize=18.sp)
     Text("$n%",fontSize=14.sp)
    }
    Slider(value=n.toFloat(),onValueChange={change(it.roundToInt())},valueRange=0f..100f,onValueChangeFinished={commit()})
   }
  }
  control(if(ja)"透明度" else "Transparency",alpha){alpha=it}
  control(if(ja)"ぼかし" else "Blur",blur){blur=it}
  Toggle(if(ja)"ジャケットをガラスに映す" else "Reflect album art","glass_album",true)
  if(!loadingSwatch){
   Menu(if(ja)"反射に使う画像を選択" else "Choose reflection image",sub=if(ja)"画像の上部だけを端末に保存し、Islandとサブアイコンの縁に映します。ジャケットが有効ならそちらを優先します。" else "A local crop colors the Island and sub-icon rims. Enabled album art takes priority."){chooseSwatch.launch("image/*")}
   if(swatch!=null)Menu(if(ja)"反射用の画像を削除" else "Remove reflection image"){
    GlassSource.remove(this@MainActivity);swatch=null
    if(IslandOverlayService.running)command("refresh")
   }
  }else LinearProgressIndicator(Modifier.fillMaxWidth())
 }
 @Composable private fun CameraPosition(ja:Boolean){
  val key="camera_layout"
  var selected by remember{mutableStateOf(prefs.getString(key,null)?:if(prefs.getBoolean("auto",true))"auto" else "center")}
  SectionTitle(if(ja)"カメラの位置" else "Camera position")
  fun applyChoice(value:String){
   selected=value
   prefs.edit().putString(key,value).apply()
   if(IslandOverlayService.running)command("refresh")
  }
  listOf("auto" to (if(ja)"自動検出" else "Automatic"),"center" to (if(ja)"中央" else "Center"),"left" to (if(ja)"左上" else "Top left")).forEachIndexed{index,(value,label)->
   val choose={applyChoice(value)}
   Card(colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface),shape=groupShape(index,3)){Row(Modifier.fillMaxWidth().heightIn(min=60.dp).clickable{choose()}.padding(horizontal=16.dp),verticalAlignment=Alignment.CenterVertically){Text(label,Modifier.weight(1f),fontSize=18.sp);RadioButton(selected==value,{choose()})}}
  }
 }
 @Composable private fun ChoiceGroup(title:String,key:String,off:String,on:String,offDetails:(@Composable ()->Unit)?=null):Boolean{
  var selected by remember(key){mutableStateOf(prefs.getBoolean(key,false))}
  SectionTitle(title)
  fun applyChoice(value:Boolean){
   if(selected==value)return
   selected=value
   prefs.edit().putBoolean(key,value).apply()
   if(IslandOverlayService.running)command("refresh")
  }
  listOf(false to off,true to on).forEachIndexed{index,(value,label)->
   val choose={applyChoice(value)}
   Card(colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface),shape=groupShape(index,2)){
    Column {
     Row(Modifier.fillMaxWidth().heightIn(min=60.dp).clickable{choose()}.padding(horizontal=16.dp),verticalAlignment=Alignment.CenterVertically){Text(label,Modifier.weight(1f),fontSize=18.sp);RadioButton(selected==value,{choose()})}
     if(!value && offDetails!=null){
      androidx.compose.animation.AnimatedVisibility(visible=!selected){offDetails()}
     }
    }
   }
  }
  return selected
 }
 @Composable private fun Toggle(label:String,key:String,default:Boolean,index:Int=0,count:Int=1){var value by remember(key){mutableStateOf(prefs.getBoolean(key,default))};Card(colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface),shape=groupShape(index,count)){Row(Modifier.fillMaxWidth().heightIn(min=60.dp).toggleable(value,role=Role.Switch){value=it;prefs.edit().putBoolean(key,it).apply();if(IslandOverlayService.running)command("refresh")}.padding(horizontal=16.dp),verticalAlignment=Alignment.CenterVertically){Text(label,Modifier.weight(1f),fontSize=17.sp);Switch(value,null)}}}
 @Composable private fun SettingSlider(label:String,key:String,default:Int,range:IntRange,unit:String="dp"){
  var value by remember(key){mutableStateOf(prefs.getInt(key,default).coerceIn(range).toFloat())}
  Card(colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface),shape=groupShape(0,1)){
   Column(Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=8.dp)){
    Row{Text(label,Modifier.weight(1f),fontSize=18.sp);Text("${value.roundToInt()} $unit",fontSize=14.sp)}
    Slider(value,{value=it;prefs.edit().putInt(key,it.roundToInt()).apply();if(IslandOverlayService.running)command("refresh")},valueRange=range.first.toFloat()..range.last.toFloat())
   }
  }
 }
}
