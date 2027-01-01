package com.example.nothingisland

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Icon
import android.media.MediaMetadata
import android.media.session.MediaController
import android.net.Uri
import android.os.Build
import kotlinx.coroutines.*
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.URL
import javax.net.ssl.HttpsURLConnection

// One in-memory result per visible player. No persistent storage or title searches.
internal class SoundArtwork(context:Context,private val redraw:()->Unit) {
 private val app=context.applicationContext
 private val scope=CoroutineScope(SupervisorJob()+Dispatchers.Main.immediate)
 private var request:Job?=null
 private var current:List<Any?>?=null
 private var cover:Bitmap?=null
 fun clear(){request?.cancel();request=null;current=null;cover=null}
 fun close(){clear();scope.cancel()}
 fun get(c:MediaController?,m:MediaMetadata?):Bitmap?{
  if(c?.packageName!=MusicRemote.SOUNDCLOUD || m==null){clear();return null}
  val title=m.getString(MediaMetadata.METADATA_KEY_TITLE)
  val artist=m.getString(MediaMetadata.METADATA_KEY_ARTIST)
  val card=IslandNotificationListener.soundCard?.takeIf{
   ChatPolicy.matchCover(title,it.title,it.token!=null,it.token==c.sessionToken)
  }
  val urls=listOfNotNull(m.getString(MediaMetadata.METADATA_KEY_ART_URI),
    m.getString(MediaMetadata.METADATA_KEY_ALBUM_ART_URI),
    m.getString(MediaMetadata.METADATA_KEY_DISPLAY_ICON_URI),m.description.iconUri?.toString()).distinct()
  val key=listOf(c.sessionToken,m.getString(MediaMetadata.METADATA_KEY_MEDIA_ID),title,artist,urls,card?.key,card?.stamp)
  if(current==key)return cover
  clear()
  current=key
  if(card==null && urls.isEmpty())return null
  request=scope.launch {
   val bitmap=withContext(Dispatchers.IO){
    card?.pictures?.firstNotNullOfOrNull { runCatching{picture(it)}.getOrNull() }
     ?:urls.firstNotNullOfOrNull{ensureActive();runCatching{load(it)}.getOrNull()}
   }
   if(current==key && bitmap!=null){cover=bitmap;redraw()}
  }
  return null
 }
 private fun picture(value:Any):Bitmap?{
  if(value is Bitmap)return usable(value)
  if(value !is Icon)return null
  if(Build.VERSION.SDK_INT>=28){
   if(value.type==Icon.TYPE_URI || value.type==6)return load(value.uri.toString())
   if(value.type==Icon.TYPE_RESOURCE)return null
  }
  val d=value.loadDrawable(app)?:return null
  if(d is BitmapDrawable)return usable(d.bitmap)
  val side=minOf(d.intrinsicWidth,d.intrinsicHeight,512)
  if(side<32)return null
  val result=Bitmap.createBitmap(side,side,Bitmap.Config.ARGB_8888)
  d.setBounds(0,0,side,side)
  d.draw(Canvas(result))
  return result
 }
 private fun usable(b:Bitmap):Bitmap?{
  if(b.isRecycled || minOf(b.width,b.height)<32)return null
  val image=if(b.config==Bitmap.Config.HARDWARE)b.copy(Bitmap.Config.ARGB_8888,false)?:return null else b
  val scale=512f/maxOf(image.width,image.height)
  return if(scale>=1)image else Bitmap.createScaledBitmap(image,(image.width*scale).toInt().coerceAtLeast(1),(image.height*scale).toInt().coerceAtLeast(1),true)
 }
 private fun load(address:String):Bitmap?{
  val uri=Uri.parse(address)
  if(uri.scheme=="content"){
   val authority=uri.authority?:return null
   val owned=app.packageManager.resolveContentProvider(authority,0)?.packageName==MusicRemote.SOUNDCLOUD
   val granted=app.checkUriPermission(uri,android.os.Process.myPid(),android.os.Process.myUid(),
     android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)==android.content.pm.PackageManager.PERMISSION_GRANTED
   if(!owned && !granted)return null
   return app.contentResolver.openInputStream(uri)?.use{decode(it)}
  }
  if(!ChatPolicy.soundImageUrl(address))return null
  val connection=URL(address).openConnection() as HttpsURLConnection
  return try{
   connection.instanceFollowRedirects=false
   connection.connectTimeout=4000
   connection.readTimeout=5000
   connection.useCaches=false
   connection.setRequestProperty("Accept","image/*")
   if(connection.responseCode!=200 || connection.contentType?.startsWith("image/")!=true)return null
   connection.inputStream.use{decode(it)}
  }finally{connection.disconnect()}
 }
 private fun decode(input:InputStream):Bitmap?{
  val buffer=ByteArray(16384)
  val bytes=ByteArrayOutputStream()
  while(true){
   val count=input.read(buffer)
   if(count<0)break
   if(bytes.size()+count>4194304)return null
   bytes.write(buffer,0,count)
  }
  val data=bytes.toByteArray()
  val opts=BitmapFactory.Options().apply{inJustDecodeBounds=true}
  BitmapFactory.decodeByteArray(data,0,data.size,opts)
  if(opts.outWidth !in 32..8192 || opts.outHeight !in 32..8192)return null
  opts.inJustDecodeBounds=false
  while(maxOf(opts.outWidth,opts.outHeight)/opts.inSampleSize.coerceAtLeast(1)>768)
   opts.inSampleSize=opts.inSampleSize.coerceAtLeast(1)*2
  return BitmapFactory.decodeByteArray(data,0,data.size,opts)?.let{usable(it)}
 }
}
