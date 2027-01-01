package com.example.nothingisland

import android.content.ComponentName
import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.SystemClock
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.widget.SeekBar
import android.widget.Toast

internal object MusicRemote {
 // Last gesture only, in process memory. Never attached to feedback automatically.
 var lastSeek=""
  private set
 fun note(value:String){if(INTERNAL_DIAGNOSTICS)lastSeek=value}
 private fun seconds(ms:Long)="%d:%02d".format(ms/60000,ms/1000%60)

 const val SOUNDCLOUD="com.soundcloud.android"
 fun sessions(ctx:Context,list:List<MediaController>):List<MediaController>{
  val token=IslandNotificationListener.soundCard?.token?:return list
  if(list.any{it.sessionToken==token})return list
  val c=runCatching{MediaController(ctx,token)}.getOrNull()?:return list
  return if(c.packageName==SOUNDCLOUD && c.playbackState!=null)list+c else list
 }
 fun metadata(c:MediaController?):MediaMetadata?{
  c?:return null
  val m=c.metadata
  if(c.packageName!=SOUNDCLOUD)return m
  val card=IslandNotificationListener.soundCard?.takeIf{it.token==c.sessionToken}
  if(m==null && card==null)return null
  fun field(k:String)=m?.getString(k)?.takeIf{it.isNotBlank()}
  val title=field(MediaMetadata.METADATA_KEY_TITLE)?:field(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
  val same=card?.takeIf{title==null || it.title==title}
  val artist=field(MediaMetadata.METADATA_KEY_ARTIST)?:field(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE)
   ?:field(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)?:same?.artist
  val result=if(m==null)MediaMetadata.Builder() else MediaMetadata.Builder(m)
  result.putString(MediaMetadata.METADATA_KEY_TITLE,title?:same?.title?:"SoundCloud")
  result.putString(MediaMetadata.METADATA_KEY_ARTIST,artist?:"SoundCloud")
  return result.build()
 }
 fun pick(list:List<MediaController>,old:MediaController?):MediaController? {
  val usable=list.filter{ it.metadata!=null || (it.packageName==SOUNDCLOUD && it.sessionToken==IslandNotificationListener.soundCard?.token) }
  return usable.firstOrNull{it.playbackState?.state==PlaybackState.STATE_PLAYING}
   ?: usable.firstOrNull{it.sessionToken==old?.sessionToken && it.playbackState?.state in listOf(
     PlaybackState.STATE_PAUSED,PlaybackState.STATE_BUFFERING,PlaybackState.STATE_CONNECTING,
     PlaybackState.STATE_SKIPPING_TO_NEXT,PlaybackState.STATE_SKIPPING_TO_PREVIOUS,PlaybackState.STATE_SKIPPING_TO_QUEUE_ITEM)}
   ?: usable.firstOrNull{it.playbackState?.state==PlaybackState.STATE_PAUSED}
   ?: list.firstOrNull{it.playbackState?.state==PlaybackState.STATE_PLAYING} ?: list.firstOrNull()
 }
 private fun target(ctx:Context,shown:MediaController?):MediaController {
  requireNotNull(shown)
  val list=sessions(ctx,ctx.getSystemService(MediaSessionManager::class.java)
    .getActiveSessions(ComponentName(ctx,IslandNotificationListener::class.java)))
  return list.firstOrNull{it.sessionToken==shown.sessionToken}
    ?: requireNotNull(pick(list.filter{it.packageName==shown.packageName},null))
 }
 private inline fun send(ctx:Context,shown:MediaController?,command:(MediaController)->Unit){
  try { command(target(ctx,shown)) }
  catch(e:RuntimeException){
   android.util.Log.w("IslandMusic","Control failed: "+e.javaClass.simpleName)
   Toast.makeText(ctx,if(java.util.Locale.getDefault().language=="ja")"音楽アプリとの接続を確認してください" else "Check the music app connection",Toast.LENGTH_SHORT).show()
  }
 }
 fun button(ctx:Context,shown:MediaController?,direction:Int)=send(ctx,shown){c->
  if(direction!=0)stopSeek()
  val playing=c.playbackState?.state==PlaybackState.STATE_PLAYING
  val actions=c.playbackState?.actions?:0L
  val code=when{direction<0->KeyEvent.KEYCODE_MEDIA_PREVIOUS;direction>0->KeyEvent.KEYCODE_MEDIA_NEXT
   (actions and (if(playing)PlaybackState.ACTION_PAUSE else PlaybackState.ACTION_PLAY))==0L && (actions and PlaybackState.ACTION_PLAY_PAUSE)!=0L->KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
   playing->KeyEvent.KEYCODE_MEDIA_PAUSE;else->KeyEvent.KEYCODE_MEDIA_PLAY}
  val now=SystemClock.uptimeMillis()
  // Use only the displayed session. Never broadcast to unrelated players.
  val down=KeyEvent(now,now,KeyEvent.ACTION_DOWN,code,0)
  if(c.dispatchMediaButtonEvent(down)){
   c.dispatchMediaButtonEvent(KeyEvent.changeAction(down,KeyEvent.ACTION_UP))
  }else with(c.transportControls){
   when{direction<0->skipToPrevious();direction>0->skipToNext();playing->pause();else->play()}
  }
 }
 private val window=SeekWindow()
 private val main=android.os.Handler(android.os.Looper.getMainLooper())
 private var active:MediaController?=null
 private var original:MediaController?=null
 private var track:Any?=null
 private var monitor:Runnable?=null
 private var callback:MediaController.Callback?=null
 fun trackKey(c:MediaController?):Any?{
  c?:return null
  val m=metadata(c)?:return null
  return listOf(c.packageName,m.getString(MediaMetadata.METADATA_KEY_TITLE),
   m.getString(MediaMetadata.METADATA_KEY_ARTIST),m.getLong(MediaMetadata.METADATA_KEY_DURATION))
 }
 private val worker=java.util.concurrent.Executors.newSingleThreadExecutor()
 @Volatile private var generation=0L
 private var changes=0
 private var lastCallback="—"

 private fun name(c:MediaController)=when(c.packageName){
  "com.apple.android.music"->"Apple Music"
  SOUNDCLOUD->"SoundCloud"
  "com.spotify.music"->"Spotify"
  "jp.linecorp.linemusic.android"->"LINE MUSIC"
  "com.amazon.mp3"->"Amazon Music"
  else->c.packageName
 }
 private var islandController:MediaController?=null
 fun island(c:MediaController?){
  if(islandController?.sessionToken!=c?.sessionToken){SeekBridge.reset();stopSeek()}
  islandController=c
 }
 fun openPlayer(a:android.app.Activity){
  val pkg=islandController?.packageName?:return
  val intent=a.packageManager.getLaunchIntentForPackage(pkg)?:return
  intent.flags=0
  SeekBridge.reset()
  runCatching{a.startActivityForResult(intent,773)}.onFailure{note("OPEN_FAILED")}
 }
 fun livePosition(ctx:Context):String{
  val c=islandController?:return "—"
  SeekBridge.prepare(ctx,c)
  val st=c.playbackState?:return "—"
  return name(c)+" · "+seconds(estimate(st,SystemClock.elapsedRealtime()))+"\n"+SeekBridge.status()
 }
 fun testMiddle(ctx:Context){
  if(!INTERNAL_DIAGNOSTICS)return
  val app=ctx.applicationContext
  stopSeek()
  note("TEST …")
  val serial=generation
  worker.execute{
   val selected=runCatching{
    val manager=app.getSystemService(MediaSessionManager::class.java)
    val sessions=manager.getActiveSessions(ComponentName(app,IslandNotificationListener::class.java))
    val playing=sessions.filter{it.playbackState?.state==PlaybackState.STATE_PLAYING && it.metadata!=null}
    if(playing.size!=1)null else playing.single()
   }
   main.post{
    if(serial!=generation)return@post
    val c=selected.getOrNull()
    if(c==null){note(if(selected.isFailure)"TEST · CHECK_ACCESS" else "TEST · PLAY_ONE_TRACK");return@post}
    if(!supports(c)){note("TEST · "+name(c)+" · SEEK=false");return@post}
    val d=c.metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION)?:0L
    val st=c.playbackState
    if(st==null || d<=0L){note("TEST · NO_DURATION");return@post}
    if(kotlin.math.abs(estimate(st,SystemClock.elapsedRealtime())-d/2)<5000L){
     note("TEST · ALREADY_NEAR_50%");return@post
    }
    seek(app,c,500,true)
   }
  }
 }
 private fun stopSeek(){
  generation++
  monitor?.let{main.removeCallbacks(it)}
  callback?.let{cb->runCatching{active?.unregisterCallback(cb)}}
  monitor=null;callback=null;active=null;original=null;track=null;window.clear()
 }
 private fun estimate(s:PlaybackState,now:Long):Long{
  val extra=if(s.state==PlaybackState.STATE_PLAYING&&s.lastPositionUpdateTime>0)
   ((now-s.lastPositionUpdateTime).coerceAtLeast(0)*s.playbackSpeed).toLong() else 0L
  return (s.position+extra).coerceAtLeast(0L)
 }
 private fun attach(c:MediaController){
  callback?.let{cb->runCatching{active?.unregisterCallback(cb)}}
  active=c
  val cb=object:MediaController.Callback(){
   override fun onPlaybackStateChanged(state:PlaybackState?){
    if(active===c && callback===this){
     changes++
     lastCallback=state?.let{seconds(it.position)}?:"—"
     monitor?.let{main.removeCallbacks(it);main.post(it)}
    }
   }
   override fun onSessionDestroyed(){if(active===c && callback===this){stopSeek();note("SESSION_ENDED")}}
  }
  callback=cb
  runCatching{c.registerCallback(cb,main)}
 }
 private fun supports(c:MediaController)=((c.playbackState?.actions?:0L) and PlaybackState.ACTION_SEEK_TO)!=0L
 fun display(ctx:Context,c:MediaController?,reported:Long):Long{
  SeekBridge.prepare(ctx,c)
  val live=active?:return reported
  if(c==null || c.sessionToken!=live.sessionToken || trackKey(c)!=track || trackKey(live)!=track)return reported
  val state=live.playbackState?:return reported
  val now=SystemClock.elapsedRealtime()
  return window.displayPosition(now,estimate(state,now))
 }
 fun seek(ctx:Context,shown:MediaController?,progress:Int,test:Boolean=false){
  stopSeek()
  note("NO_SESSION")
  if(shown==null)return
  val app=ctx.applicationContext
  try{
   note("NO_METADATA")
   val id=trackKey(shown)?:return
   SeekBridge.prepare(ctx,shown)
   val serial=generation
   if(SeekBridge.waitForConnection(shown){
    if(serial==generation){
     val current=islandController
     if(trackKey(shown)==id && (current==null||current.sessionToken==shown.sessionToken))
      seek(ctx,shown,progress,test)
     else note("TRACK_CHANGED")
    }
   }){note("CONNECTING");return}
   val c=shown
   val duration=c.metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION)?:return
   val state=c.playbackState?:return
   if(duration<=0 || trackKey(c)!=id){note("NO_DURATION_OR_TRACK_CHANGED");return}
   val ms=(duration*progress.coerceIn(0,1000)/1000).coerceIn(0L,duration-1)
   changes=0;lastCallback="—"
   val tokens=IslandNotificationListener.musicTokens(c.packageName)
   val source=when{c.sessionToken in tokens->"MATCH";tokens.isEmpty()->"NONE";else->"DIFF"}
   val prefix=if(test)"TEST" else if(ctx is LockPlayerActivity)"LOCK" else "Island"
   original=shown;track=id
   attach(c)
   val before=SystemClock.elapsedRealtime()
   val previous=estimate(state,before)
   val info="$prefix · ${name(c)} · notif=$source\n${seconds(previous)} → ${seconds(ms)} · SEEK=${supports(c)}"
   note("SEND $info")
   val route=SeekBridge.send(c,ms)
   if(route=="UNAVAILABLE"){
    note(info+"\nSEEK_UNAVAILABLE")
    stopSeek()
    Toast.makeText(app,if(java.util.Locale.getDefault().language=="ja")"接続先で再生位置を変更できません" else "Seek unavailable",Toast.LENGTH_SHORT).show()
    return
   }
   val start=SystemClock.elapsedRealtime()
   var returned=SeekBridge.status()+"\n$route · CALL_RETURNED "+(start-before)+"ms"
   note(info+"\n"+returned)
   window.start(id,ms,before,previous)
   val task=object:Runnable{
    override fun run(){
     if(monitor!==this)return
     val live=active?:return
     if(trackKey(live)!=id || trackKey(original)!=id){note("TRACK_CHANGED $info");stopSeek();return}
     val now=SystemClock.elapsedRealtime()
     val s=live.playbackState
     if(s==null){note("NO_STATE $info");stopSeek();return}
     val speed=if(s.state==PlaybackState.STATE_PLAYING)s.playbackSpeed else 0f
     var failed=false
     val pos=estimate(s,now)
     window.resolve(id,pos,now,speed,s.lastPositionUpdateTime,{
      // One different supported route, only if still on the original timeline.
      if(monitor===this && live.sessionToken==c.sessionToken && trackKey(live)==id &&
         s.state==state.state && kotlin.math.abs(ms-previous)>3500L &&
         (s.state==PlaybackState.STATE_PLAYING || s.state==PlaybackState.STATE_PAUSED)){
       val next=runCatching{SeekBridge.send(live,ms,route)}.getOrDefault("UNAVAILABLE")
       if(next!="UNAVAILABLE"){
        returned+=" → "+next
        window.rebase(now,pos)
       }
      }
     },{
      failed=true
      val ja=java.util.Locale.getDefault().language=="ja"
      val message=if(supports(live)){
       if(ja)"音楽アプリから再生位置の変更を確認できませんでした" else "Seek not confirmed by player"
      }else if(ja)"この再生先はシーク対応を通知していません" else "Player does not advertise seeking"
      Toast.makeText(app,message,Toast.LENGTH_SHORT).show()
     })
     if(!window.pending){
      val verdict=when{failed->"TIMEOUT";changes==0->"POSITION_ONLY";else->"POSITION_MATCH"}
      val result=info+"\n"+returned+" · "+verdict+" · "+seconds(pos)+"\nCB="+changes+" · "+lastCallback
      note(result)
      stopSeek();return
     }
     main.removeCallbacks(this);main.postDelayed(this,150)
    }
   }
   monitor=task
   main.postDelayed(task,100)
  }catch(e:RuntimeException){
   note("ERROR "+e.javaClass.simpleName)
   stopSeek()
   Toast.makeText(app,if(java.util.Locale.getDefault().language=="ja")"再生位置を変更できませんでした" else "Unable to seek",Toast.LENGTH_SHORT).show()
  }
 }
 fun bind(bar:SeekBar,tracking:(Boolean)->Unit,preview:(Int)->Unit,commit:(Int)->Unit){
  var touched=false
  var cancelled=false
  bar.layoutDirection=View.LAYOUT_DIRECTION_LTR
  // Let Android compute the slider position and dispatch the final seek on release.
  bar.setOnTouchListener{v,e->
   when(e.actionMasked){
    MotionEvent.ACTION_DOWN->{
     cancelled=false
     v.parent?.requestDisallowInterceptTouchEvent(true)
    }
    MotionEvent.ACTION_UP,MotionEvent.ACTION_CANCEL->{
     cancelled=e.actionMasked==MotionEvent.ACTION_CANCEL
     v.parent?.requestDisallowInterceptTouchEvent(false)
    }
   }
   false
  }
  bar.setOnSeekBarChangeListener(object:SeekBar.OnSeekBarChangeListener{
   override fun onStartTrackingTouch(b:SeekBar){
    stopSeek();note("DRAG");touched=true;tracking(true)
   }
   override fun onProgressChanged(b:SeekBar,p:Int,user:Boolean){
    if(user){preview(p);if(!touched)commit(p)}
   }
   override fun onStopTrackingTouch(b:SeekBar){
    touched=false;tracking(false)
    if(cancelled)note("CANCEL") else commit(b.progress)
   }
  })
 }
 fun feedback(v:View){
  v.background=android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x40888888),null,android.graphics.drawable.ColorDrawable(android.graphics.Color.WHITE))
 }
}
