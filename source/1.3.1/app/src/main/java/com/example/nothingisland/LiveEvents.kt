package com.example.nothingisland

internal object LiveEvents {
 class ShortcutWindow{
  private var until=0L
  fun show(now:Long){until=now+10000L}
  fun clear(){until=0L}
  fun active(now:Long)=now<until
  fun launch(temporary:Boolean,open:()->Unit):Result<Unit> =
   runCatching(open).onSuccess{if(temporary)clear()}
 }

 data class CallControl(val role:String,val direct:Boolean)
 fun callControls(available:List<String>)=listOf("decline","answer").map{CallControl(it,it in available)}

 fun lineControls(available:List<String>)=callControls(available).map{
  if(it.direct)it else CallControl("open",false)
 }.distinct()
 data class RouteChange(val name:String,val connected:Boolean,val headset:Boolean)
 class Routes{
  private var previous=emptyMap<String,Boolean>()
  fun reset(current:Map<String,Boolean>){previous=current.toMap()}
  fun update(current:Map<String,Boolean>):List<RouteChange>{
   val removed=(previous.keys-current.keys).map{RouteChange(it,false,previous[it]==true)}
   val added=(current.keys-previous.keys).map{RouteChange(it,true,current[it]==true)}
   reset(current)
   return removed+added
  }
 }
 class EdgeFilter {
  private val recent=mutableMapOf<String,Pair<Boolean,Long>>()
  fun accept(name:String,connected:Boolean,time:Long):Boolean{
   recent.entries.removeAll{time-it.value.second>3000}
   val prev=recent[name]
   if(prev!=null&&prev.first==connected)return false
   recent[name]=connected to time
   return true
  }
 }

 class CallPanels{
  private val answered=mutableSetOf<String>()
  fun update(key:String,wasRinging:Boolean,ringing:Boolean,active:Boolean){
   if(ringing)answered.remove(key)
   else if(wasRinging||active)answered.add(key)
  }
  fun remove(key:String){answered.remove(key)}
  fun hold(key:String,dialer:Boolean,offHook:Boolean):Boolean=
   key !in answered && !(dialer && offHook)
 }
 fun incoming(type:Int,answer:Boolean,decline:Boolean,fullScreen:Boolean,text:String,channel:String):Boolean{
  if(type!=0)return type==1
  val body=text.lowercase()
  if(listOf("通話中","発信中","不在着信","ongoing call","outgoing call","missed call","dialing").any{it in body})return false
  return answer||decline||fullScreen||channel.contains("incoming",true)||channel.contains("着信")||
   listOf("着信","電話がかかって","着信しています","から電話","かかってきました","calling you","incoming","is calling","ringing").any{it in body}
 }
 fun action(title:String):String?=when(java.text.Normalizer.normalize(title,java.text.Normalizer.Form.NFKC).filterNot{Character.getType(it)==Character.FORMAT.toInt()}.trim().lowercase()){
  "answer","accept","answer call","accept call","電話に応答","着信に応答","通話に出る","応答","電話に出る","出る","通話に応答","受ける","応答する","通話を開始"->"answer"
  "decline","reject","decline call","reject call","着信を拒否","通話を拒否","拒否","着信拒否","拒否する","応答しない","電話を拒否"->"decline"
  else->null
 }
 // Only for an already identified incoming LINE call. Never infer a role from position.
 fun lineRole(label:String):String?{
  val text=java.text.Normalizer.normalize(label,java.text.Normalizer.Form.NFKC)
   .filterNot{Character.getType(it)==Character.FORMAT.toInt() || it=='\ufe0f' || it=='\ufe0e'}
   .trim{it.isWhitespace()||it in "☎☏📞"}.lowercase().replace(Regex("""\s+""")," ")
  return action(text)?:when(text.replace(" ","")){
   "電話を受ける","着信を受ける","通話を受ける","着信に出る","音声通話に応答","ビデオ通話に応答","応答(音声)","応答(ビデオ)","pickup","pickupcall","answerincomingcall","acceptincomingcall"->"answer"
   "着信を拒否する","通話を拒否する","電話を拒否する","拒否して終了","音声通話を拒否","ビデオ通話を拒否","rejectincomingcall","declineincomingcall"->"decline"
   else->action(text.replace(" ",""))
  }
 }
 fun lineResource(name:String):String?{
  val words=name.replace(Regex("([a-z])([A-Z])"),"$1_$2").lowercase().split('_','-').toSet()
  if(words.any{it in setOf("end","hangup","cancel","missed","outgoing","callback","mute","ignore","not","no","disable","disabled")})return null
  val answer="answer" in words || "accept" in words || "pickup" in words
  val decline="decline" in words || "reject" in words
  return when{
   answer==decline->null
   answer->"answer"
   else->"decline"
  }
 }
 fun <T:Any> linePair(labels:List<Pair<String,T>>):Map<String,T>{
  val roles=labels.mapNotNull{(label,target)->lineRole(label)?.let{it to target}}.distinct()
  if(roles.size!=2 || roles[0].second==roles[1].second || roles[0].first==roles[1].first)return emptyMap()
  return roles.toMap()
 }
 fun headset(name:String,audioClass:Boolean):String {
  val n=java.text.Normalizer.normalize(name,java.text.Normalizer.Form.NFKC).lowercase()
  return when{
   listOf("headphone","headset","ヘッドホン","ヘッドフォン","wh-","airpods max","beats studio pro").any{it in n}->"headphones"
   listOf("nothing ear","ear (","ear(","ear stick","ear open").any{it in n}->"earbuds"
   audioClass||listOf("earbud","earphone","buds","pods","イヤホン","wf-","freeclip","openfit","linkbuds","momentum true").any{it in n}->"solid_buds"
   else->"bluetooth"
  }
 }
 // Keep profile changes for one device from opening several identical panels.
 class Connections{
  private val states=mutableMapOf<String,MutableSet<String>>()
  private val known=mutableMapOf<String,Boolean>()
  fun change(id:String,profile:String,connected:Boolean):Boolean{
   val profiles=states.getOrPut(id){mutableSetOf()}
   if(connected)profiles.add(profile)
   else if(profile=="acl")profiles.clear()
   else profiles.remove(profile)
   val up=profiles.isNotEmpty()
   if(known[id]==up)return false
   known[id]=up
   return true
  }
 }
 class Expansion{
  private var active:String?=null
  private var previous:String?=null
  private var minimized:String?=null
  fun collapse(key:String?){
   if(key!=null && key==active && key!="bt")minimized=key
   previous=null
  }
  fun newConnection(){if(active=="bt")active=null}
  fun select(current:String?,ringing:String?,bluetooth:Boolean,visible:Set<String>):String?{
   if(minimized!=null){
    if(minimized==ringing || (minimized=="system-ring" && ringing!=null && "system-ring" !in visible)){
     minimized=ringing
     active=ringing
     return current?.takeIf{it in visible}
    }
    minimized=null
    active=null
   }
   if(ringing==null&&bluetooth&&active=="bt"&&current!="bt")return current?.takeIf{it in visible}
   val wanted=ringing?:if(bluetooth)"bt" else null
   if(wanted!=null){
    if(active==null&&current!=wanted)previous=current
    active=wanted
    return wanted
   }
   val result=if(active!=null&&current==active)previous else current
   active=null
   previous=null
   return result?.takeIf{it in visible}
  }
 }
}

internal class ModeState{
 private val torches=mutableMapOf<String,Boolean>()
 fun update(id:String,on:Boolean):Boolean?{
  val was=torches.containsValue(true)
  val known=torches.put(id,on)!=null
  val now=torches.containsValue(true)
  return if(known && now!=was)now else null
 }
}

/** Keep presentation state separate from the underlying ongoing activity. */
internal class HiddenIslands {
 data class Id(val key:String,val revision:Any?=null)
 private val hidden=mutableSetOf<Id>()
 fun dismiss(id:Id){hidden.add(id)}
 fun visible(id:Id)=id !in hidden
 fun restore(key:String){hidden.removeAll{it.key==key}}
 fun retain(active:Set<Id>){hidden.retainAll(active)}
 companion object{
  fun horizontal(dx:Float,dy:Float,slop:Int)=kotlin.math.abs(dx)>slop &&
    kotlin.math.abs(dx)>1.5f*kotlin.math.abs(dy)
  fun exitOffset(dx:Float,width:Int)=if(dx<0f)minOf(dx,-width.toFloat()) else maxOf(dx,width.toFloat())
  fun swipeEnd(dx:Float,dy:Float,width:Int,slop:Int)=horizontal(dx,dy,slop)&&commits(dx,width,slop)
  fun commits(dx:Float,width:Int,slop:Int)=width>0 && kotlin.math.abs(dx)>=maxOf(3*slop.toFloat(),width*.24f)
 }
}
