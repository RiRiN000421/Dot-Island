package com.example.nothingisland

import android.app.Notification
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import java.text.Normalizer

class IslandNotificationListener : NotificationListenerService() {
 companion object {
  @Volatile internal var mapReport="—"
  @Volatile internal var clockReport="—"
  private fun sendCallIntent(sender:android.app.PendingIntent,source:String){
   val service=checkNotNull(connected)
   if(android.os.Build.VERSION.SDK_INT>=34 && sender.isActivity && sender.creatorPackage==source){
    val options=android.app.ActivityOptions.makeBasic()
    options.setPendingIntentBackgroundActivityStartMode(android.app.ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
    sender.send(service,0,null,null,null,null,options.toBundle())
   }else sender.send()
  }
  // Resolve the current notification again so a stale button cannot act on a new call.
  fun callAction(id:String,posted:Long,role:String):Boolean=runCatching{
   val sbn=connected?.getActiveNotifications(arrayOf(id))?.singleOrNull{it.key==id&&it.postTime==posted}?:return false
   val n=sbn.notification
   val live=CallNotice.resolve(n,sbn.packageName,n.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty(),
    n.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty(),false)?:return false
   val intent=if(role=="open"){
    if(sbn.packageName==ActivityHints.LINE && live.ringing)n.fullScreenIntent?:n.contentIntent?:return false
    else n.contentIntent?:n.fullScreenIntent?:return false
   }else {
    if(!live.ringing || role !in setOf("answer","decline"))return false
    if(sbn.packageName==ActivityHints.LINE){
     CallNotice.lineIntent(connected?:return false,n,role)?:return CallNotice.lineViews(connected?:return false,n)[role]?.performClick()==true
    }else CallNotice.action(n,role)?:return false
   }
   sendCallIntent(intent,sbn.packageName)
   true
  }.getOrDefault(false)
  private fun downloadHint(sbn:StatusBarNotification,ja:Boolean):ActivityHint?{
   val n=sbn.notification
   if(n.flags and Notification.FLAG_GROUP_SUMMARY!=0 || n.category in setOf("msg","call","transport"))return null
   val ex=n.extras
   return ActivityHints.download(sbn.packageName,n.channelId.orEmpty(),sbn.isOngoing,
    ex.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty(),
    ex.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty(),
    ex.getInt(Notification.EXTRA_PROGRESS,-1),ex.getInt(Notification.EXTRA_PROGRESS_MAX,0),
    ex.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE),ja)
  }
  // Read only the current conversation, while its unlocked expanded panel is visible.
  @Suppress("DEPRECATION")
  fun preview(id:String,kind:String):String?=runCatching{
   val current=connected?.getActiveNotifications(arrayOf(id))?.singleOrNull{it.key==id&&it.packageName==ChatPolicy.appPackage(kind)}?:return null
   val extras=current.notification.extras
   val latest=extras.getParcelableArray(Notification.EXTRA_MESSAGES)?.lastOrNull() as? android.os.Bundle
   ChatPolicy.preview(latest?.getCharSequence("text"),extras.getCharSequence(Notification.EXTRA_BIG_TEXT),
    extras.getCharSequence(Notification.EXTRA_TEXT),extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.lastOrNull()) ?: extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.take(320)
  }.getOrNull()
  // Only act on the exact, still active notification tapped by the user.
  fun openChatTarget(id:String,kind:String,posted:Long):Boolean {
   val service=connected?:return false
   return runCatching {
    val sbn=service.getActiveNotifications(arrayOf(id))?.singleOrNull{it.key==id}?:return false
    val target=sbn.notification.contentIntent?:return false
    val activity=android.os.Build.VERSION.SDK_INT<31 || target.isActivity
    if(!ChatPolicy.matchesChatTarget(kind,sbn.packageName,target.creatorPackage,posted,sbn.postTime,activity))return false
    if(android.os.Build.VERSION.SDK_INT>=34){
     val opts=android.app.ActivityOptions.makeBasic()
     opts.setPendingIntentBackgroundActivityStartMode(android.app.ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
     target.send(service,0,null,null,null,null,opts.toBundle())
    }else target.send()
    true
   }.getOrDefault(false)
  }
  fun openNotice(id:String):Boolean{
   val service=connected?:return false
   return runCatching{
    val sbn=service.getActiveNotifications(arrayOf(id))?.firstOrNull{it.key==id}?:return false
    val target=sbn.notification.contentIntent?:return false
    if(!ActivityHints.handles(sbn.packageName)&&downloadHint(sbn,false)==null&&sbn.notification.category!=Notification.CATEGORY_CALL&&sbn.notification.extras.getInt(Notification.EXTRA_CALL_TYPE,0)==0)return false
    target.send()
    true
   }.getOrDefault(false)
  }
  @Volatile internal var lineSummary=""
  private var connected: IslandNotificationListener? = null
  // Keep only a current SoundCloud media notification, never unrelated messages.
  internal data class SoundCard(val key:String,val token:android.media.session.MediaSession.Token?,
    val title:String?,val artist:String?,val stamp:Long,val pictures:List<Any>)
  @Volatile internal var soundCard:SoundCard?=null
   private set
  @Suppress("DEPRECATION")
  private fun readSoundCard(sbn:StatusBarNotification){
   if(sbn.packageName!=MusicRemote.SOUNDCLOUD)return
   val n=sbn.notification
   val token=n.extras.getParcelable<android.media.session.MediaSession.Token>(Notification.EXTRA_MEDIA_SESSION)
   if(token==null && n.category!=Notification.CATEGORY_TRANSPORT &&
      n.extras.getString(Notification.EXTRA_TEMPLATE)!=Notification.MediaStyle::class.java.name)return
   val images=listOfNotNull(n.getLargeIcon(),n.extras.get(Notification.EXTRA_LARGE_ICON_BIG),
      n.extras.get(Notification.EXTRA_LARGE_ICON),n.extras.get(Notification.EXTRA_PICTURE),
      n.extras.get("android.pictureIcon"),n.largeIcon).distinct()
   soundCard=SoundCard(sbn.key,token,n.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString(),
    n.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString(),sbn.postTime,images)
  }
  fun musicTokens(pkg:String):List<android.media.session.MediaSession.Token>{
   val listener=connected?:return emptyList()
   return runCatching{
    listener.activeNotifications.orEmpty().filter{it.packageName==pkg}.sortedByDescending{it.postTime}.mapNotNull{
     @Suppress("DEPRECATION")
     it.notification.extras.getParcelable<android.media.session.MediaSession.Token>(Notification.EXTRA_MEDIA_SESSION)
    }.distinct()
   }.getOrDefault(emptyList())
  }
  fun refreshActive() {
   Handler(Looper.getMainLooper()).post { connected?.replay() }
  }
 }
 override fun onListenerConnected() {
  super.onListenerConnected()
  connected=this
  runCatching { activeNotifications.orEmpty().sortedBy{it.postTime}.forEach{readSoundCard(it)} }
  IslandOverlayService.onMusicAccess?.invoke()
  replay()
 }
 override fun onListenerDisconnected() {
  if(connected===this){soundCard=null;connected=null;IslandOverlayService.onHint?.invoke("",null,null)}
  clockHandler.removeCallbacksAndMessages(null);removals.clear()
  super.onListenerDisconnected()
 }
 override fun onDestroy() {
  if(connected===this){soundCard=null;connected=null;IslandOverlayService.onHint?.invoke("",null,null)}
  clockHandler.removeCallbacksAndMessages(null);removals.clear()
  super.onDestroy()
 }
 private fun replay() {
  runCatching { activeNotifications?.forEach { runCatching{parse(it, true)} } }
 }
 private val clockHandler=Handler(Looper.getMainLooper())
 private val removals=mutableMapOf<String,Runnable>()
 override fun onNotificationPosted(sbn: StatusBarNotification) {
  runCatching{readSoundCard(sbn)}
  removals.remove(sbn.key)?.let{clockHandler.removeCallbacks(it)}
  if(sbn.notification.extras.containsKey(Notification.EXTRA_MEDIA_SESSION) || sbn.key==soundCard?.key)
   IslandOverlayService.onMusicAccess?.invoke()
  runCatching { parse(sbn, false) }
 }
 override fun onNotificationRemoved(sbn: StatusBarNotification) {
  if(soundCard?.key==sbn.key){soundCard=null;IslandOverlayService.onMusicAccess?.invoke()}
  val key=sbn.key
  if(sbn.packageName==ActivityHints.CLOCK){
   removals.remove(key)?.let{clockHandler.removeCallbacks(it)}
   val task=Runnable{
    removals.remove(key)
    val replacement=runCatching{getActiveNotifications(arrayOf(key))?.firstOrNull{it.key==key}}.getOrNull()
    if(replacement==null)IslandOverlayService.onHint?.invoke(key,null,null)
    else runCatching{parse(replacement,true)}
   }
   removals[key]=task
   clockHandler.postDelayed(task,320)
  }else{
   IslandOverlayService.onHint?.invoke(key,null,null)
  }
 }
 private fun normalize(s:String)=Normalizer.normalize(s,Normalizer.Form.NFKC)
 private val clockPattern=Regex("(?<![0-9])([0-9]{1,3}:[0-5][0-9](?::[0-5][0-9])?)(?![0-9])")
 private val unitsPattern=Regex("(?:(\\d{1,3})\\s*(?:h(?:ours?)?|時間)\\s*)?(?:(\\d{1,3})\\s*(?:min(?:utes?)?|m|分)\\s*)?(?:(\\d{1,3})\\s*(?:sec(?:onds?)?|s|秒))?",RegexOption.IGNORE_CASE)
 private fun duration(input:String): Pair<Long,String>? {
  val text=normalize(input).replace(Regex("""[\p{Cf}]"""),"").replace(Regex("""\s*[:∶]\s*"""),":")
  if(text.trimStart().startsWith("+"))return null
  clockPattern.find(text)?.value?.let { time ->
   val ms=time.split(':').fold(0L){a,v->a*60+v.toLong()}*1000
   return ms to time
  }
  for(m in unitsPattern.findAll(text)) {
   if(m.value.isBlank() || m.groupValues.drop(1).all{it.isEmpty()}) continue
   val h=m.groupValues[1].toLongOrNull()?:0;val min=m.groupValues[2].toLongOrNull()?:0;val sec=m.groupValues[3].toLongOrNull()?:0
   if(h>0 || min>0 || sec>0 || m.groupValues[3].isNotEmpty()) return (h*3600+min*60+sec)*1000 to if(h>0) "%d:%02d:%02d".format(h,min,sec) else "%d:%02d".format(min,sec)
  }
  return null
 }
 // Some Clock builds only expose a running Chronometer in a custom RemoteViews.
 // Inspect a detached view, never mount it or trigger its actions.
 @Suppress("DEPRECATION")
 private fun customFields(n:Notification):Triple<Long?,Boolean,List<String>> {
  val texts=mutableListOf<String>()
  var epoch:Long?=null
  var down=false
  fun visit(v:android.view.View){
   if(v.visibility!=android.view.View.VISIBLE)return
   v.contentDescription?.toString()?.takeIf{it.isNotBlank()}?.let{texts.add(it.take(150))}
   when(v){
    is android.widget.Chronometer->{
     val base=v.base
     if(base>0 && epoch==null){
      epoch=System.currentTimeMillis()+base-android.os.SystemClock.elapsedRealtime()
      down=v.isCountDown
     }
    }
    is android.widget.TextView->texts.add(v.text.toString().take(128))
    is android.view.ViewGroup->for(i in 0 until v.childCount)visit(v.getChildAt(i))
   }
  }
  for(rv in listOfNotNull(n.contentView,n.bigContentView,n.headsUpContentView).distinct()){
   runCatching{visit(rv.apply(this,android.widget.FrameLayout(this)))}
   if(epoch!=null)break
  }
  return Triple(epoch,down,texts)
 }
 private fun parse(sbn:StatusBarNotification,replaying:Boolean) {
  if(sbn.packageName==packageName || sbn.packageName=="com.example.nothingisland" || sbn.packageName=="com.example.nothingisland.beta")return
  val n=sbn.notification
  val ex=n.extras
  val title=ex.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
  val body=ex.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
  val pkg=sbn.packageName
  val extraApp=ChatPolicy.byPackage[pkg]
  if(extraApp!=null && n.category!=Notification.CATEGORY_CALL &&
     ex.getInt(Notification.EXTRA_CALL_TYPE,0)==0 && !(CallNotice.action(n,"answer")!=null && CallNotice.action(n,"decline")!=null)){
   val language=getSharedPreferences("island",MODE_PRIVATE).getString("lang","system")
   val ja=if(language=="system")java.util.Locale.getDefault().language=="ja" else language?.startsWith("ja")==true
   val channelName=if(extraApp.dmOnly)runCatching{
    val rank=android.service.notification.NotificationListenerService.Ranking()
    if(currentRanking.getRanking(sbn.key,rank))rank.channel?.name?.toString().orEmpty() else ""
   }.getOrDefault("") else ""
   val conversation=extraApp.dmOnly && ex.getString(Notification.EXTRA_TEMPLATE)==Notification.MessagingStyle::class.java.name &&
    n.actions.orEmpty().any{!it.remoteInputs.isNullOrEmpty()}
   val result=if(n.flags and Notification.FLAG_GROUP_SUMMARY!=0 || ex.containsKey(Notification.EXTRA_MEDIA_SESSION))null else
    ActivityHints.classify(pkg,n.category,n.channelId.orEmpty()+" "+channelName,sbn.isOngoing,"","","",0,0,ja,conversation=conversation)
   if(result==null)IslandOverlayService.onHint?.invoke(sbn.key,null,null)
   else if(!replaying)IslandOverlayService.onHint?.invoke(sbn.key,result.copy(posted=sbn.postTime),n)
   return
  }
  if(pkg!=ActivityHints.CLOCK){
   val locale=getSharedPreferences("island",MODE_PRIVATE).getString("lang","system")
   val ja=if(locale=="system")java.util.Locale.getDefault().language=="ja" else locale?.startsWith("ja")==true
   val dialer=pkg=="com.google.android.dialer" || pkg=="com.android.dialer" ||
    (n.category==Notification.CATEGORY_CALL && runCatching{getSystemService(android.telecom.TelecomManager::class.java).defaultDialerPackage==pkg}.getOrDefault(false))
   val call=CallNotice.resolve(n,pkg,title,body,ja)
   if(call!=null){
    val audioRing=dialer&&n.extras.getInt(Notification.EXTRA_CALL_TYPE,0)==0&&
     runCatching{getSystemService(android.media.AudioManager::class.java).mode==android.media.AudioManager.MODE_RINGTONE}.getOrDefault(false)
    val ringing=call.ringing||audioRing
    SignalReport.phone=if(ringing)"Notification · ringing" else "Notification · call"
    val buttons=if(pkg==ActivityHints.LINE && ringing){
     val direct=listOf("decline","answer").filter{CallNotice.lineIntent(this,n,it)!=null}
     if(direct.size==2)direct else (direct+CallNotice.lineViews(this,n).keys).distinct()
    }else call.buttons
    if(pkg==ActivityHints.LINE && ringing){
     // Counts only, in memory. No caller, message, labels or notification identifiers.
     @Suppress("DEPRECATION")
     val custom=listOfNotNull(n.contentView,n.bigContentView,n.headsUpContentView).size
     lineSummary="A${n.actions.orEmpty().size} V$custom F${if(n.fullScreenIntent!=null)1 else 0} C${if(n.contentIntent!=null)1 else 0} D${buttons.size}"
    }
    IslandOverlayService.onHint?.invoke(sbn.key,call.copy(buttons=buttons,kind=extraApp?.kind?:call.kind,posted=sbn.postTime,dialer=dialer,ringing=ringing,openOnPost=!replaying,
     detail=if(audioRing&& !call.ringing){if(ja)"着信中" else "Incoming call"}else call.detail),n)
    return
   }
   val download=downloadHint(sbn,ja)
   if(download!=null){
    if(!replaying||!download.temporary)IslandOverlayService.onHint?.invoke(sbn.key,download,null)
    return
   }
   if(n.category==Notification.CATEGORY_CALL||!ActivityHints.handles(pkg))IslandOverlayService.onHint?.invoke(sbn.key,null,null)
   if(n.category==Notification.CATEGORY_CALL)return
  }
  if(pkg==ActivityHints.MAPS && !ActivityHints.MAP_GUIDANCE)return
  if(pkg==ActivityHints.CLOCK){
   val labels=n.actions.orEmpty().filter{it.actionIntent!=null && it.remoteInputs.isNullOrEmpty()}.map{it.title.toString()}
   if(!ActivityHints.EXTRA_CLOCK && labels.none{it.contains("snooze",true)||it.contains("スヌーズ")}){
    IslandOverlayService.onHint?.invoke(sbn.key,null,null)
    return
   }
   val custom=customFields(n)
   val critical=ex.getCharSequence("android.shortCriticalText")?.toString().orEmpty()
   val raw=normalize((listOfNotNull(critical,title,body,ex.getCharSequence(Notification.EXTRA_TITLE_BIG),ex.getCharSequence(Notification.EXTRA_BIG_TEXT),
    ex.getCharSequence(Notification.EXTRA_SUB_TEXT),ex.getCharSequence(Notification.EXTRA_INFO_TEXT),
    ex.getCharSequence(Notification.EXTRA_SUMMARY_TEXT),ex.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.joinToString(" "),
    n.tickerText)+custom.third).distinct().joinToString(" ")).replace(Regex("""[\p{Cf}]"""),"")
   val ja=getSharedPreferences("island",MODE_PRIVATE).getString("lang","system").let{if(it=="system")java.util.Locale.getDefault().language=="ja" else it?.startsWith("ja")==true}
   val stamp=if(n.`when`>sbn.postTime+500 && (custom.first?:0L)<=sbn.postTime)n.`when` else custom.first?:n.`when`
   val chrono=custom.first!=null||ex.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER)
   val down=custom.second||ex.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN)
   val parsed=duration(critical)?:custom.third.firstNotNullOfOrNull{duration(it)}?:duration(raw)
   val summary=n.flags and Notification.FLAG_GROUP_SUMMARY!=0
   val hint=if(summary && (!down&&!chrono||labels.isEmpty()))null else ClockHints.parse(
    n.category,n.channelId.orEmpty(),raw,labels,sbn.isOngoing,chrono,down,stamp,sbn.postTime,parsed,ja)
   if(INTERNAL_DIAGNOSTICS && (!summary||hint!=null)){
    val source=when{duration(critical)!=null->"short";custom.first!=null->"Chronometer";chrono->"when";parsed!=null->"text";hint!=null&&hint.epoch>0->"timestamp";else->"—"}
    clockReport="${hint?.kind?:"?"} · $source · ${labels.size} actions · ${if(hint?.paused==true)"paused" else if(hint!=null&&hint.epoch>0)"live" else "static"}"
   }
   IslandOverlayService.onHint?.invoke(sbn.key,hint?.takeIf{ActivityHints.available(it.kind)},n)
   return
  }
  if(ActivityHints.handles(pkg)){
   val prefs=getSharedPreferences("island",MODE_PRIVATE)
   val locale=prefs.getString("lang","system")?:"system"
   val ja=if(locale=="system")java.util.Locale.getDefault().language=="ja" else locale.startsWith("ja")
   val maps=pkg==ActivityHints.MAPS
   val short=if(maps)ex.getCharSequence("android.shortCriticalText")?.toString().orEmpty() else ""
   val mapExtra=if(maps) (listOfNotNull(short,ex.getCharSequence(Notification.EXTRA_TITLE_BIG)?.toString(),
    ex.getCharSequence("android.substName")?.toString(),n.tickerText?.toString())+customFields(n).third)
    .filter{it.isNotBlank()}.distinct().joinToString(" ").take(600) else ""
   val hint=if(n.flags and Notification.FLAG_GROUP_SUMMARY!=0)null else ActivityHints.classify(
    pkg,n.category,n.channelId.orEmpty(),sbn.isOngoing,title.take(240),
    (if(maps)listOfNotNull(body,ex.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString(),ex.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.joinToString(" ")).distinct().joinToString(" ") else body.ifBlank{ex.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty()}).take(if(maps)900 else 320),
    listOf(Notification.EXTRA_SUB_TEXT,Notification.EXTRA_INFO_TEXT,Notification.EXTRA_SUMMARY_TEXT).mapNotNull{ex.getCharSequence(it)?.toString()?.take(100)}.distinct().joinToString(" "),
    ex.getInt(Notification.EXTRA_PROGRESS,-1),if(ex.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE))0 else ex.getInt(Notification.EXTRA_PROGRESS_MAX,0),ja,mapExtra)
   if(INTERNAL_DIAGNOSTICS && maps && hint!=null){
    mapReport="${hint.glyph} · ${if(hint.compact.isBlank())"—" else "m"} · short=${short.isNotBlank()} · extra=${mapExtra.isNotBlank()}"
   }
   if(hint!=null){
    if(!replaying||!hint.temporary)IslandOverlayService.onHint?.invoke(sbn.key,if(ChatPolicy.isChat(hint.kind))hint.copy(posted=sbn.postTime) else hint,if(ChatPolicy.isChat(hint.kind))n else null)
    return
   }
   IslandOverlayService.onHint?.invoke(sbn.key,null,null)
   if(pkg==ActivityHints.LINE||pkg==ActivityHints.DISCORD||pkg==ActivityHints.INSTAGRAM||pkg==ActivityHints.MAPS)return
  }
  // Unmatched apps do not produce a generic Island.
 }
}
