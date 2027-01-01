package com.example.nothingisland

import android.content.Context
import android.media.session.MediaController
import android.media.session.MediaSession
import android.os.Handler
import android.os.Looper
import androidx.media3.common.Player
import androidx.media3.session.SessionToken
import androidx.media3.session.MediaController as Controller
import java.util.concurrent.Executor

/** Main thread only. Bind to the exact token while the user can see music controls. */
internal object SeekBridge {
 private val handler=Handler(Looper.getMainLooper())
 private val executor=Executor{handler.post(it)}
 private var token:MediaSession.Token?=null
 private var player:Controller?=null
 private var epoch=0L
 private val expire=Runnable{
  epoch++
  ready=false;whenReady=null
  runCatching{browser?.disconnect()};browser=null
  player?.release()
  player=null
  token=null
 }
 private var browser:android.media.browse.MediaBrowser?=null
 private var ready=false
 private var link="—"
 private var whenReady:(()->Unit)?=null
 private fun visible(ctx:Context,pkg:String):String{
  if(android.os.Build.VERSION.SDK_INT<33)return "?"
  return runCatching{if(ctx.packageManager.canPackageQuery(pkg,ctx.packageName))"yes" else "no"}.getOrDefault("?")
 }
 fun status()=link
 fun reset(){handler.removeCallbacks(expire);expire.run()}
 fun waitForConnection(c:MediaController,run:()->Unit):Boolean{
  if(token!=c.sessionToken || ready)return false
  whenReady=run
  return true
 }
 fun prepare(ctx:Context,c:MediaController?){
  if(c==null)return
  val target=c.sessionToken
  handler.removeCallbacks(expire)
  handler.postDelayed(expire,15000)
  if(token==target && player?.isConnected!=false)return
  expire.run()
  token=target
  val serial=epoch
  val app=ctx.applicationContext
  val pkg=c.packageName
  val before=visible(app,pkg)
  link="Connecting · visible=$before"
  var finished=false
  fun finish(result:String){
   if(epoch!=serial||finished)return
   finished=true
   link="$result · visible=$before→"+visible(app,pkg)
   val conversion=runCatching{SessionToken.createSessionToken(app,target)}.getOrNull()
   fun readyNow(){
    if(epoch!=serial||ready)return
    ready=true
    val pending=whenReady
    whenReady=null
    pending?.invoke()
   }
   handler.postDelayed({readyNow()},750)
   if(conversion==null){readyNow();return}
   conversion.addListener({
    if(epoch==serial)runCatching{
     val resolved=conversion.get()
     if(resolved.packageName==pkg){
      val future=Controller.Builder(app,resolved).buildAsync()
      future.addListener({
       runCatching{
        val p=future.get()
        if(epoch==serial)player=p else p.release()
       }
       readyNow()
      },executor)
     }else readyNow()
    }.onFailure{readyNow()}
   },executor)
  }
  // Only the currently playing app's exported music service. Never browse its catalog.
  val service=runCatching{
   val intent=android.content.Intent("android.media.browse.MediaBrowserService").setPackage(pkg)
   app.packageManager.queryIntentServices(intent,0).map{it.serviceInfo}.firstOrNull{
    it.exported && it.enabled && it.packageName==pkg &&
    (it.permission.isNullOrEmpty() || app.checkSelfPermission(it.permission)==0)
   }
  }.getOrNull()
  if(service==null){finish("Session");return}
  val cb=object:android.media.browse.MediaBrowser.ConnectionCallback(){
   override fun onConnected(){
    if(epoch==serial)finish(if(browser?.sessionToken==target)"Browser" else "Session only")
   }
   override fun onConnectionFailed(){finish("Browser declined")}
   override fun onConnectionSuspended(){finish("Browser suspended")}
  }
  runCatching{
   browser=android.media.browse.MediaBrowser(app,android.content.ComponentName(pkg,service.name),cb,null)
   browser?.connect()
   handler.postDelayed({finish("Browser timeout")},1400)
  }.onFailure{finish("Session only")}
 }
 fun canSeek(c:MediaController?):Boolean{
  if(c==null)return false
  val p=player
  val native=((c.playbackState?.actions?:0L) and android.media.session.PlaybackState.ACTION_SEEK_TO)!=0L
  if(token!=c.sessionToken || p==null || !p.isConnected)return native
  if(p.isCommandAvailable(Player.COMMAND_GET_CURRENT_MEDIA_ITEM)&&p.isPlayingAd)return false
  if(native||p.isCommandAvailable(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM))return true
  if(!p.isCommandAvailable(Player.COMMAND_SEEK_TO_MEDIA_ITEM)||!p.isCommandAvailable(Player.COMMAND_GET_CURRENT_MEDIA_ITEM)||!p.isCommandAvailable(Player.COMMAND_GET_TIMELINE))return false
  val title=c.metadata?.getString(android.media.MediaMetadata.METADATA_KEY_TITLE)
  return !title.isNullOrBlank()&&p.currentMediaItemIndex in 0 until p.mediaItemCount&&p.currentMediaItem?.mediaMetadata?.title?.toString()==title
 }
 fun send(c:MediaController,ms:Long,previous:String=""):String{
  val p=player
  val available=token==c.sessionToken && p!=null && p.isConnected
  if(available && p!=null){
   if(previous!="Media3" && p.isCommandAvailable(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM)){
    p.seekTo(ms)
    return "Media3"
   }
   if(previous!="Media3-index" && p.isCommandAvailable(Player.COMMAND_SEEK_TO_MEDIA_ITEM) &&
      p.isCommandAvailable(Player.COMMAND_GET_CURRENT_MEDIA_ITEM) &&
      p.isCommandAvailable(Player.COMMAND_GET_TIMELINE)){
    val index=p.currentMediaItemIndex
    val item=p.currentMediaItem
    val title=c.metadata?.getString(android.media.MediaMetadata.METADATA_KEY_TITLE)
    if(index in 0 until p.mediaItemCount && item!=null && !title.isNullOrBlank() &&
       item.mediaMetadata.title?.toString()==title && !p.isPlayingAd){
     p.seekTo(index,ms)
     return "Media3-index"
    }
   }
  }
  val actions=c.playbackState?.actions?:0L
  if(!previous.startsWith("Android") && (actions and android.media.session.PlaybackState.ACTION_SEEK_TO)!=0L){
   c.transportControls.seekTo(ms)
   return if(available)"Android-fallback" else "Android"
  }
  return "UNAVAILABLE"
 }
}
