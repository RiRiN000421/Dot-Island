package com.example.nothingisland

import android.app.Notification
import android.app.Person
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

internal class ChatIcons(private val context:Context) {
 private val main=Handler(Looper.getMainLooper())
 private val worker=ThreadPoolExecutor(1,1,10L,TimeUnit.SECONDS,ArrayBlockingQueue<Runnable>(16),ThreadPoolExecutor.DiscardOldestPolicy()).apply{allowCoreThreadTimeOut(true)}
 private val apps=mutableMapOf<String,Bitmap>()
 fun close(){worker.shutdownNow();main.removeCallbacksAndMessages(null)}

 private fun raster(drawable:Drawable):Bitmap{
  val d=if(Build.VERSION.SDK_INT>=26 && drawable is BitmapDrawable && drawable.bitmap.config==Bitmap.Config.HARDWARE)
   BitmapDrawable(context.resources,drawable.bitmap.copy(Bitmap.Config.ARGB_8888,false)) else drawable
  val size=(context.resources.displayMetrics.density*40).toInt().coerceIn(64,160)
  val bitmap=Bitmap.createBitmap(size,size,Bitmap.Config.ARGB_8888)
  val w=d.intrinsicWidth.coerceAtLeast(1)
  val h=d.intrinsicHeight.coerceAtLeast(1)
  val scale=size.toFloat()/minOf(w,h)
  val dx=((w*scale-size)/2).toInt()
  val dy=((h*scale-size)/2).toInt()
  val old=d.copyBounds()
  try{d.setBounds(-dx,-dy,size+dx,size+dy);d.draw(Canvas(bitmap))}finally{d.bounds=old}
  return bitmap
 }
 fun app(kind:String):Bitmap?{
  val pkg=ChatPolicy.appPackage(kind)?:return null
  return apps[pkg]?:runCatching{raster(context.packageManager.getApplicationIcon(pkg)).also{apps[pkg]=it}}.getOrNull()
 }
 @Suppress("DEPRECATION")
 private fun sources(n:Notification,hint:ActivityHint):List<Icon>{
  val ex=n.extras
  val group=ex.getBoolean(Notification.EXTRA_IS_GROUP_CONVERSATION) ||
    !ex.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE).isNullOrBlank()
  val caller=if(Build.VERSION.SDK_INT>=31)runCatching{ex.getParcelable<Person>(Notification.EXTRA_CALL_PERSON)?.icon}.getOrNull() else null
  val sender=runCatching{
   val messages=ex.getParcelableArray(Notification.EXTRA_MESSAGES)
   when{
    Build.VERSION.SDK_INT>=30 -> Notification.MessagingStyle.Message.getMessagesFromBundleArray(messages).lastOrNull()?.senderPerson?.icon
    Build.VERSION.SDK_INT>=28 -> (messages?.lastOrNull() as? Bundle)?.getParcelable<Person>("sender_person")?.icon
    else -> null
   }
  }.getOrNull()
  val person=if(Build.VERSION.SDK_INT>=28)runCatching{ex.getParcelableArrayList<Person>(Notification.EXTRA_PEOPLE_LIST)?.singleOrNull()?.icon}.getOrNull() else null
  val large=n.getLargeIcon()?:runCatching{ex.getParcelable<Bitmap>(Notification.EXTRA_LARGE_ICON)?.let{Icon.createWithBitmap(it)}}.getOrNull()
  return ChatPolicy.candidates(hint.kind,group,hint.call,caller,sender,large,person)
 }
 fun load(n:Notification,hint:ActivityHint,done:(Bitmap)->Unit){
  val options=runCatching{sources(n,hint)}.getOrNull().orEmpty()
  if(options.isEmpty())return
  val appImage=app(hint.kind)
  worker.execute{
   for(icon in options){
    if(worker.isShutdown)break
    val bitmap=runCatching{
     if(Build.VERSION.SDK_INT>=28 && (icon.type==Icon.TYPE_URI || (Build.VERSION.SDK_INT>=30 && icon.type==Icon.TYPE_URI_ADAPTIVE_BITMAP)) && icon.uri.scheme!="content")return@runCatching null
     icon.loadDrawable(context)?.let{raster(it)}
    }.getOrNull()?:continue
    if(appImage!=null&&bitmap.sameAs(appImage))continue
    main.post{if(!worker.isShutdown)done(bitmap)}
    break
   }
  }
 }
}
