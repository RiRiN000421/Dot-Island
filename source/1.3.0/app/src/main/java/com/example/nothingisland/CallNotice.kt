package com.example.nothingisland

import android.app.Notification
import android.app.PendingIntent

internal object CallNotice {
 @Suppress("DEPRECATION")
 fun action(n:Notification,role:String):PendingIntent? {
  val field=if(role=="answer")Notification.EXTRA_ANSWER_INTENT else Notification.EXTRA_DECLINE_INTENT
  val native=runCatching{n.extras.getParcelable<PendingIntent>(field)}.getOrNull()
  return native?:n.actions.orEmpty().firstOrNull{it.remoteInputs.isNullOrEmpty()&&LiveEvents.action(it.title.toString())==role}?.actionIntent
 }
 @Suppress("DEPRECATION")
 fun lineIntent(context:android.content.Context,n:Notification,role:String):PendingIntent?{
  action(n,role)?.let{return it}
  val wearable=runCatching{Notification.WearableExtender(n).actions}.getOrNull().orEmpty()
  for(actions in listOf(n.actions.orEmpty().toList(),wearable)){
   val targets=actions.filter{it.remoteInputs.isNullOrEmpty() && LiveEvents.lineRole(it.title.toString())==role}
    .mapNotNull{it.actionIntent}.distinct()
   if(targets.isNotEmpty())return targets.singleOrNull()
   // Icons alone are useful only as a distinct, labelled pair from LINE.
   if(android.os.Build.VERSION.SDK_INT>=28){
    val icons=actions.mapNotNull{a->
     val intent=a.actionIntent?:return@mapNotNull null
     if(!a.remoteInputs.isNullOrEmpty() || intent.creatorPackage!=ActivityHints.LINE)return@mapNotNull null
     val icon=a.getIcon()?:return@mapNotNull null
     if(icon.type!=android.graphics.drawable.Icon.TYPE_RESOURCE || icon.resPackage!=ActivityHints.LINE)return@mapNotNull null
     val label=runCatching{context.packageManager.getResourcesForApplication(ActivityHints.LINE).getResourceEntryName(icon.resId)}.getOrNull()?:return@mapNotNull null
     val match=LiveEvents.lineResource(label)?:return@mapNotNull null
     if(a.title.isNullOrBlank() || LiveEvents.lineRole(a.title.toString())==match)match to intent else null
    }
    LiveEvents.linePair(icons)[role]?.let{return it}
   }
  }
  return null
 }
 // Some LINE notifications only supply buttons inside their own RemoteViews.
 // Resolve an unambiguous pair on a detached layout. No click during discovery.
 @Suppress("DEPRECATION")
 fun lineViews(context:android.content.Context,n:Notification):Map<String,android.view.View>{
  for(layout in listOfNotNull(n.headsUpContentView,n.bigContentView,n.contentView).distinct()){
   val pair=runCatching{
    val root=layout.apply(context,android.widget.FrameLayout(context))
    val labels=mutableListOf<Pair<String,android.view.View>>()
    val ids=mutableListOf<Pair<String,android.view.View>>()
    val resources=context.packageManager.getResourcesForApplication(ActivityHints.LINE)
    fun visit(v:android.view.View,parent:android.view.View?){
     if(v.visibility!=android.view.View.VISIBLE || !v.isEnabled)return
     val button=if(v!==root && v.isClickable && v.hasOnClickListeners())v else parent
     if(button!=null){
      if(v.id>0)runCatching{resources.getResourceEntryName(v.id)}.getOrNull()
       ?.let{LiveEvents.lineResource(it)}?.let{ids.add(it to button)}
      v.contentDescription?.let{labels.add(it.toString() to button)}
      if(v is android.widget.TextView)labels.add(v.text.toString() to button)
     }
     if(v is android.view.ViewGroup)for(i in 0 until v.childCount)visit(v.getChildAt(i),button)
    }
    visit(root,null)
    LiveEvents.linePair(labels).ifEmpty{LiveEvents.linePair(labels+ids)}
   }.getOrNull()
   if(!pair.isNullOrEmpty())return pair
  }
  return emptyMap()
 }
 fun resolve(n:Notification,pkg:String,title:String,body:String,ja:Boolean):ActivityHint?{
  val standard=parse(n,pkg,title,body,ja)
  if(standard!=null || pkg!=ActivityHints.LINE || n.flags and Notification.FLAG_GROUP_SUMMARY!=0)return standard
  val ex=n.extras
  val detail=body.ifBlank{ex.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty()}
  val sub=listOf(Notification.EXTRA_SUB_TEXT,Notification.EXTRA_INFO_TEXT,Notification.EXTRA_SUMMARY_TEXT)
   .mapNotNull{ex.getCharSequence(it)?.toString()?.take(100)}.joinToString(" ")
  return ActivityHints.classify(pkg,n.category,n.channelId.orEmpty(),n.flags and Notification.FLAG_ONGOING_EVENT!=0,
   title.take(240),detail.take(900),sub,0,0,ja)?.takeIf{it.call && it.ringing}
 }
 fun parse(n:Notification,pkg:String,title:String,body:String,ja:Boolean):ActivityHint?{
  val type=n.extras.getInt(Notification.EXTRA_CALL_TYPE,0)
  if((type!=1 && n.flags and Notification.FLAG_GROUP_SUMMARY!=0)||n.category=="missed_call")return null
  val answer=action(n,"answer")!=null
  val decline=action(n,"decline")!=null
  val channel=n.channelId.orEmpty()
  val chat=when(pkg){
   ActivityHints.LINE->"line" to "LINE"
   ActivityHints.DISCORD->"discord" to "Discord"
   ActivityHints.INSTAGRAM->"instagram" to "Instagram"
   else->null
  }
  val dialer=pkg=="com.android.dialer"||pkg=="com.google.android.dialer"
  if(type==0 && dialer && listOf("不在着信","missed call","voicemail","留守番電話").any{body.contains(it,true)||title.contains(it,true)})return null
  val namedCall=(dialer && (channel.contains("incoming",true)||channel.contains("着信"))) || chat!=null && n.category!="msg" && (channel.contains("call",true)||channel.contains("通話"))
  if(n.category!=Notification.CATEGORY_CALL && type==0 && !namedCall && !(answer&&decline))return null
  val ringing=LiveEvents.incoming(type,answer,decline,n.fullScreenIntent!=null,"$title $body",channel)
  if(namedCall&&!ringing&&type==0&&n.category!=Notification.CATEGORY_CALL)return null
  val label=chat?.second?:title.ifBlank{if(ja)"電話" else "Phone"}.take(64)
  val detail=if(ringing){if(ja)"着信中" else "Incoming call"}else if(ja)"通話" else "Call"
  val actions=if(ringing)listOfNotNull(if(decline)"decline" else null,if(answer)"answer" else null) else emptyList()
  return ActivityHint(chat?.first?:"call",label,detail,"","call",call=true,buttons=actions,ringing=ringing)
 }
}
