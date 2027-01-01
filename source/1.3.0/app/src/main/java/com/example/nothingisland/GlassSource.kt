package com.example.nothingisland

import android.content.Context
import android.graphics.*
import android.net.Uri
import java.io.File

/** Store a cropped 160 x 64 swatch only. The picker grant is not persisted. */
internal object GlassSource{
 private const val FILE="island-reflection.png"
 private var tileId:Int?=null
 private var tileBlur=-1
 private var tileRadius=-1f
 private var tileBitmap:Bitmap?=null
 fun tileReflection(image:Bitmap,blur:Int,radius:Float):Bitmap?{
  if(image.isRecycled)return null
  if(tileId!=image.generationId||tileBlur!=blur||tileRadius!=radius){
   val pixels=IntArray(64*64)
   image.getPixels(pixels,0,64,48,0,64,64)
   GlassOptics.soften(pixels,64,64,blur.coerceAtLeast(12))
   val edge=GlassOptics.Band(64,64,64f,64f,radius*64f).sample(pixels)
   tileBitmap=Bitmap.createBitmap(edge,64,64,Bitmap.Config.ARGB_8888)
   tileRadius=radius
   tileId=image.generationId;tileBlur=blur
  }
  return tileBitmap
 }
 private var artId:Int?=null
 private var art:Bitmap?=null
 @Volatile private var custom:Bitmap?=null
 private fun file(context:Context)=File(context.filesDir,FILE)
 fun selected(context:Context):Bitmap?{
  custom?.let{return it}
  val f=file(context)
  if(!f.exists())return null
  return BitmapFactory.decodeFile(f.path)?.takeIf{it.width==160&&it.height==64}?.also{custom=it}
 }
 fun remove(context:Context){file(context).delete();custom=null}
 fun album(image:Bitmap?):Bitmap?{
  if(image==null||image.isRecycled)return null
  if(artId!=image.generationId){
   art=runCatching{swatch(image,false)}.getOrNull()
   artId=image.generationId
  }
  return art
 }
 private fun swatch(source:Bitmap,top:Boolean):Bitmap{
  val w=source.width;val h=source.height
  val cw=minOf(w,h*5/2).coerceAtLeast(1)
  val ch=(cw*2/5).coerceIn(1,h)
  val x=(w-cw)/2;val y=if(top)0 else (h-ch)/2
  val bitmap=Bitmap.createBitmap(160,64,Bitmap.Config.ARGB_8888)
  val crop=Bitmap.createBitmap(source,x,y,cw,ch)
  val small=Bitmap.createScaledBitmap(crop,160,64,true)
  val cpu=if(small.config==Bitmap.Config.HARDWARE)small.copy(Bitmap.Config.ARGB_8888,false) else small
  val canvas=Canvas(bitmap)
  canvas.drawColor(Color.BLACK)
  canvas.drawBitmap(checkNotNull(cpu),null,Rect(0,0,160,64),Paint(Paint.FILTER_BITMAP_FLAG))
  return bitmap
 }
 fun load(context:Context,uri:Uri):Bitmap{
  require(uri.scheme=="content")
  val opt=BitmapFactory.Options().apply{inSampleSize=1;inJustDecodeBounds=true}
  fun decode()=context.contentResolver.openInputStream(uri)?.use{BitmapFactory.decodeStream(it,null,opt)}
  decode()
  require(opt.outWidth>0&&opt.outHeight>0)
  while(maxOf(opt.outWidth,opt.outHeight)/opt.inSampleSize>1024)opt.inSampleSize*=2
  opt.inJustDecodeBounds=false
  val b=swatch(checkNotNull(decode()),true)
  val tmp=File(context.filesDir,"$FILE.tmp")
  try{
   tmp.outputStream().use{check(b.compress(Bitmap.CompressFormat.PNG,100,it))}
   check(tmp.renameTo(file(context)))
  }finally{tmp.delete()}
  custom=b
  return b
 }
}
