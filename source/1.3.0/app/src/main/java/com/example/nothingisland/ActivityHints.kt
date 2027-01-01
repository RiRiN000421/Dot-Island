package com.example.nothingisland

internal data class ActivityHint(
 val kind:String,val title:String,val detail:String,val compact:String,
 val glyph:String=kind,val temporary:Boolean=false,val call:Boolean=false,val epoch:Long=0,val paused:Boolean=false,val buttons:List<String> = emptyList(),val ringing:Boolean=false,val posted:Long=0L,val dialer:Boolean=false,val openOnPost:Boolean=false
)
internal object ActivityHints {
 // Disabled until requested again. Preserve saved priorities and the parsers.
 const val EXTRA_CLOCK=false
 const val MAP_GUIDANCE=false
 fun available(kind:String)=when(kind){
  "timer","stopwatch"->EXTRA_CLOCK
  "navigation","maps_nav"->MAP_GUIDANCE
  else->true
 }
 const val INSTAGRAM="com.instagram.android"
 const val LINE="jp.naver.line.android"
 const val DISCORD="com.discord"
 const val CLOCK="com.google.android.deskclock"
 const val MAPS="com.google.android.apps.maps"
 private val shareHosts=setOf("com.google.android.gms","com.google.android.quickshare","com.samsung.android.app.sharelive","com.google.android.nearby.sharing","com.android.systemui","android")
 fun handles(pkg:String)=pkg in ChatPolicy.byPackage||pkg==CLOCK||pkg==LINE||pkg==DISCORD||pkg==INSTAGRAM||pkg==MAPS||pkg in shareHosts
 fun download(pkg:String,channel:String,ongoing:Boolean,title:String,body:String,
              progress:Int,max:Int,indeterminate:Boolean,ja:Boolean):ActivityHint?{
  val source=pkg=="com.android.providers.downloads"||pkg=="com.android.providers.downloads.ui"
  val label=(channel+" "+body+" "+title).lowercase()
  if(label.contains("upload")||label.contains("アップロード")||label.contains("quick share"))return null
  val explicit=label.contains("download")||label.contains("ダウンロード")
  if(!source&&!explicit)return null
  val percentValue=if(!indeterminate&&max>0&&progress in 0..max)
    (progress.toLong()*100/max).toInt()
   else if(!indeterminate)percent.find(body)?.groupValues?.get(1)?.toIntOrNull() else null
  if(!ongoing&&percentValue==null)return null
  if(!source&&!indeterminate&&percentValue==null)return null
  val done=percentValue==100
  val status=if(done){if(ja)"ダウンロード完了" else "Downloaded"}else if(ja)"ダウンロード中" else "Downloading"
  val value=percentValue?.let{"$it%"}?:"…"
  return ActivityHint("download",title.trim().take(120).ifEmpty{status},"$status  $value",value,temporary=done)
 }
 private val distance=Regex("""(?<![\d.,])\d{1,5}(?:[.,]\d{1,3})?\s*(?:km|mi|ft|yd|m)(?![a-z])""",RegexOption.IGNORE_CASE)
 private val percent=Regex("""(?<!\d)(100|[1-9]?\d)\s*%""")
 private val shareId=Regex("""quick[ _.-]*share|nearby[ _.-]*shar(?:e|ing)|クイック共有|ニアバイシェア""",RegexOption.IGNORE_CASE)
 fun classify(pkg:String,category:String?,channel:String,ongoing:Boolean,title:String,body:String,sub:String,
              progress:Int,max:Int,ja:Boolean,mapExtra:String="",conversation:Boolean=false):ActivityHint? {
  fun tr(j:String,e:String)=if(ja)j else e
  ChatPolicy.byPackage[pkg]?.let{app->
   if(!ChatPolicy.accepts(app,category,channel,ongoing,conversation))return null
   val detail=if(app.dmOnly)tr("新着DM","New DM") else tr("新着通知","New notification")
   return ActivityHint(app.kind,app.name(ja),detail,"",temporary=true)
  }
  val raw=java.text.Normalizer.normalize(listOf(mapExtra,title,body,sub).joinToString(" "),java.text.Normalizer.Form.NFKC)
   .replace(Regex("""[\s\p{Z}\p{Cf}]+""")," ").trim()
  val text=raw.lowercase()
  fun has(vararg keys:String)=keys.any{text.contains(it)}
  if(pkg==LINE||pkg==DISCORD||pkg==INSTAGRAM){
   val kind=when(pkg){LINE->"line";INSTAGRAM->"instagram";else->"discord"}
   val name=when(pkg){LINE->"LINE";INSTAGRAM->"Instagram";else->"Discord"}
   if(category=="transport")return null
   val callChannel=channel.lowercase().let{it.contains("call")||it.contains("voice")}
   val missed=category=="missed_call"
   val call=!missed&&(category=="call" || (category!="msg" && ongoing && (callChannel||has("通話中","着信中","音声通話","ボイスチャンネル","voice connected","incoming call","ongoing call","in a call"))))
   if(call){
    val incoming=has("着信","incoming","calling you")||channel.contains("incoming",true)
    return ActivityHint(kind,name,if(incoming)tr("着信中","Incoming call") else tr("音声・ビデオ通話","Voice or video call"),"","call",call=true,ringing=incoming)
   }
   val dm=pkg==INSTAGRAM && (category=="msg"||channel.contains("direct",true)||channel.contains("message",true))
   if(pkg==INSTAGRAM&&!missed&&!dm)return null
   if(dm)return ActivityHint(kind,name,if(missed)tr("不在着信","Missed call") else tr("新着DM","New DM"),"",temporary=true)
   if(ongoing && category!="msg")return null
   return ActivityHint(kind,name,when{missed->tr("不在着信","Missed call");category=="msg"->tr("新着メッセージ","New message");else->tr("新着通知","New notification")},"",temporary=true)
  }
  if(pkg==MAPS){
   val metric=raw.replace(Regex("""キロ\s*メー[ト夕]ル|kilomet(?:er|re)s?""",RegexOption.IGNORE_CASE),"km")
    .replace(Regex("""メートル|met(?:er|re)s?""",RegexOption.IGNORE_CASE),"m")
    .replace("キロ","km").replace(Regex("""(?<=\d),(?=\d{3}\s*m(?![a-z]))"""),"")
   val meters=distance.find(metric)?.value?.replace(" ","")?.lowercase()?.let{rawDistance->
    val unit=rawDistance.dropWhile{it.isDigit()||it=='.'||it==','}
    val amount=rawDistance.removeSuffix(unit).replace(',','.').toDoubleOrNull()
    val factor=when(unit){"km"->1000.0;"mi"->1609.344;"yd"->0.9144;"ft"->0.3048;else->1.0}
    if(amount==null)rawDistance else "${Math.round(amount*factor)}m"
   }.orEmpty()
   if(category!="navigation" && !(ongoing && (channel.contains("navigat",true)||meters.isNotEmpty()||has("ナビ","経路案内","navigation","到着予定"))))return null
   val icon=when{
    has("↰","←","↖","左に","左手","左に進","左側","左斜め","左折","左方向","左に曲","左へ","turn left","keep left","bear left","slight left","sharp left")->"nav_left"
    has("↱","→","↗","右に","右手","右に進","右側","右斜め","右折","右方向","右に曲","右へ","turn right","keep right","bear right","slight right","sharp right")->"nav_right"
    has("↑","⬆","道なり","そのまま","直進","直ぐ進","まっすぐ","真っ直ぐ","進み続け","を進","に進む","へ進","straight","continue on","head north","head south","head east","head west")->"nav_straight"
    else->"navigation"
   }
   val lines=listOf(title,body,sub).map{it.replace('\n',' ').trim()}.filter{it.isNotEmpty()}.distinct()
   return ActivityHint("navigation",lines.firstOrNull()?:tr("Google マップ","Google Maps"),
    lines.drop(1).joinToString(" · ").ifEmpty{tr("Google マップでナビ中","Google Maps navigation")}.take(160),meters,icon)
  }
  if(pkg !in shareHosts)return null
  val dedicated=pkg=="com.samsung.android.app.sharelive"||pkg=="com.google.android.quickshare"||pkg=="com.google.android.nearby.sharing"
  if(!dedicated && !shareId.containsMatchIn(channel+" "+raw))return null
  val pct=if(max>0 && progress>=0)(progress.toLong()*100/max).coerceIn(0,100).toInt() else percent.find(text)?.groupValues?.get(1)?.toIntOrNull()
  val failed=has("失敗","キャンセル","拒否","failed","cancelled","canceled","declined")
  val done=has("完了","送信しました","受信しました","received a file","files received","file received","transfer complete","sent successfully","file sent","files sent")
  val receive=has("受信","receiving","incoming","共有しよう","wants to share")
  val sending=has("送信","sending","transferring","転送")
  if(!failed&&!done&&!receive&&!sending&&pct==null&&!has("共有中","sharing","接続中","connecting"))return null
  val state=when{
   failed->tr("転送できませんでした","Transfer stopped")
   done->tr("転送完了","Transfer complete")
   receive->tr("受信","Receiving")
   sending->tr("送信","Sending")
   else->tr("共有","Sharing")
  }
  val short=when{failed->"×";done->"✓";pct!=null->"$pct%";else->"…"}
  return ActivityHint("quickshare","Quick Share",if(pct!=null&&!done&&!failed)"$state · $short" else state,short,temporary=failed||done||(!ongoing&&pct==null))
 }
}
