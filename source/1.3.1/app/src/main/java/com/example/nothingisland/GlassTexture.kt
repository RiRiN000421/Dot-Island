package com.example.nothingisland

import android.graphics.*

// Visible high-frequency detail allows blur and edge bending to be compared without capture.
internal fun glassPreview(blur:Int):Bitmap{
 val w=160;val h=64
 val pixels=IntArray(w*h){i->
  val x=i%w;val y=i/w
  val line=(x+y/2)%14
  when{
   line<2 -> 0xffe9f5fa.toInt()
   x in 103..122 -> 0xffcd7955.toInt()
   x in 22..41 -> 0xff248eac.toInt()
   else -> Color.rgb(36+x/5,53+y/3,83+x/6)
  }
 }
 GlassOptics.soften(pixels,w,h,blur)
 return Bitmap.createBitmap(pixels,w,h,Bitmap.Config.ARGB_8888)
}

// A continuous distance falloff avoids concentric stroke boundaries.
// Cache only the decorative frame, never a captured screen.
private val rims=android.util.LruCache<String,Bitmap>(8)
internal fun glassRim(width:Float,height:Float,radius:Float,density:Float,tile:Boolean):Bitmap{
 val scale=minOf(1f,1.7f/density)
 val w=(width*scale+.5f).toInt().coerceAtLeast(1)
 val h=(height*scale+.5f).toInt().coerceAtLeast(1)
 val r=radius*scale
 val key="$w/$h/$r/$tile/$density"
 rims.get(key)?.let{return it}
 val dp=density*scale
 val pixels=IntArray(w*h)
 val stops=intArrayOf(0x54dafa,0xe4faff,0x8b77ff,0xff64bf,0xffebe7,0xffb477)
 val pos=floatArrayOf(0f,.14f,.39f,.68f,.86f,1f)
 for(y in 0 until h){
  val dy=kotlin.math.abs(y+.5f-h*.5f)-h*.5f+r
  val fade=GlassOptics.ramp((y+.5f)/h)
  for(x in 0 until w){
   val dx=kotlin.math.abs(x+.5f-w*.5f)-w*.5f+r
   val edge=maxOf(dx,dy)
   if(edge<r-15f*dp)continue
   val distance=if(dx>0f && dy>0f)kotlin.math.sqrt(dx*dx+dy*dy) else edge
   val d=((r-distance)/dp).coerceAtLeast(0f)
   if(d>15f)continue
   val u=(x+.5f)/w
   var k=0
   while(k<4 && u>pos[k+1])k++
   val f=(u-pos[k])/(pos[k+1]-pos[k])
   val t=f*f*(3-2*f)
   fun c(shift:Int):Int{
    val a=(stops[k] ushr shift) and 255
    val b=(stops[k+1] ushr shift) and 255
    return (a+(b-a)*t+.5f).toInt()
   }
   val intensity=156f/(1+3*d*d)+74f/(1+.29f*d*d)+20f/(1+.05f*d*d)
   val a=(intensity*fade*GlassOptics.rainbow*(if(tile).58f else 1f)*(1-d/15f)+.5f).toInt()
   pixels[y*w+x]=(a shl 24) or (c(16) shl 16) or (c(8) shl 8) or c(0)
  }
 }
 return Bitmap.createBitmap(pixels,w,h,Bitmap.Config.ARGB_8888).also{rims.put(key,it)}
}
