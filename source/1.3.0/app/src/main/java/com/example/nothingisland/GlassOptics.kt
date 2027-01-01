package com.example.nothingisland

import kotlin.math.*

internal object GlassOptics {
 fun <T:Any> reflection(enabled:Boolean,useCover:Boolean,cover:()->T?,photo:()->T?):T?{
  if(!enabled)return null
  return (if(useCover)cover() else null) ?: photo()
 }

 // The cutout safe inset can include generous padding below the lens.
 // Keep the top solid, then use the full remaining height for one smooth fade.
 fun cameraBand(height:Float,cutoutBottom:Float,density:Float):Pair<Float,Float>{
  val core=(cutoutBottom-3f*density).coerceIn(0f,minOf(height*.33f,28f*density))
  return core to (height-core)
 }
 fun cameraAlpha(distance:Float,core:Float,fade:Float):Int{
  val t=((distance-core)/fade.coerceAtLeast(1f)).coerceIn(0f,1f)
  return (255f*(1f-t*t*(3f-2f*t))).roundToInt()
 }
 const val columns=40
 const val rows=18
 const val transparency=36
 const val blur=20
 fun blurRadius(percent:Int,density:Float)=(percent.coerceIn(0,100)*.40f*density).roundToInt().coerceIn(0,150)
 fun pulse(age:Long):Float{
  val t=(age/400f).coerceIn(0f,1f)
  return (1-t)*(1-t)
 }
 // Lift only the secondary tile backing, retaining the vertical tint.
 fun tileAlpha(end:Int,ramp:Float)=(end*.8f+30f*(1f-ramp)+20f).toInt().coerceIn(0,240)
 fun veil(original:Int,percent:Int):Int{
  val p=percent.coerceIn(0,100)
  return if(p<=transparency)255-((255-original)*p.toFloat()/transparency).roundToInt()
    else (original*(100-p).toFloat()/(100-transparency)).roundToInt()
 }
 // Smooth both ends of the transition, including at maximum transparency.
 fun ramp(depth:Float):Float{
  val u=((depth-.21f)/.79f).coerceIn(0f,1f)
  return u*u*(3f-2f*u)
 }
 fun follow(previous:Float,tilt:Float)=previous+.24f*(tilt.coerceIn(-1f,1f)-previous)
 const val trackTint=0x4de3e9ee
 const val rainbow=.92f
 // Refract the texture toward the rim of a rounded glass slab (air to glass, n=1.5).
 class Mesh(w:Float,h:Float,radius:Float){
  val points=FloatArray(2*(columns+1)*(rows+1))
  private val base=FloatArray(points.size)
  private val phaseSin=FloatArray(points.size/2)
  private val phaseCos=FloatArray(points.size/2)
  private val wave=FloatArray(points.size/2)
  init{
   val r=radius.coerceIn(1f,min(w,h)/2f)
   var i=0
   for(j in 0..rows)for(k in 0..columns){
    val u=k.toFloat()/columns
    val v=j.toFloat()/rows
    val x=w*u
    val y=h*v
    val dx=x-x.coerceIn(r,w-r)
    val dy=y-y.coerceIn(r,h-r)
    val distance=hypot(dx,dy)
    val s=(distance/r).coerceIn(0f,1f)
    val angle=asin(.90f*s)
    val bend=tan(angle-asin(s*.60f))*.32f*(1f-s)
    // Magnify the middle, compress the edges. Keep the boundary fixed.
    val lensX=min(w*.058f,h*.15f)
    base[2*i]=if(k==0||k==columns)x else x+dx*bend-lensX*sin(2*PI*u).toFloat()
    base[2*i+1]=if(j==0||j==rows)y else y+dy*bend-h*.067f*sin(2*PI*v).toFloat()
    val p=u*9f-v*4.4f
    phaseSin[i]=sin(p);phaseCos[i]=cos(p)
    wave[i]=h*.032f*sin(PI*u).toFloat()*sin(PI*v).toFloat()
    i++
   }
  }
  fun frame(t:Float,tiltX:Float=0f,tiltY:Float=0f){
   val st=sin(t);val ct=cos(t)
   for(i in phaseSin.indices){
    points[2*i]=base[2*i]+wave[i]*(phaseSin[i]*ct+phaseCos[i]*st+tiltX*.64f)
    points[2*i+1]=base[2*i+1]+wave[i]*(phaseCos[i]*ct+phaseSin[i]*st+tiltY*.52f)
   }
  }
 }
 // Inverse lookup for the bevel. The normal follows the nearest straight edge or corner arc.
 class Band(val w:Int,val h:Int,width:Float,height:Float,radius:Float){
  val pixels=IntArray(w*h)
  private val u=FloatArray(pixels.size)
  private val v=FloatArray(pixels.size)
  private val weight=IntArray(pixels.size)
  init{
   val r=radius.coerceIn(0f,min(width,height)/2f)
   val depth=min(.23f*height,.10f*width)
   for(i in pixels.indices){
    val x=(i%w+.5f)*width/w-width*.5f
    val y=(i/w+.5f)*height/h-height*.5f
    val dx=abs(x)-width*.5f+r
    val dy=abs(y)-height*.5f+r
    val qx=max(0f,dx);val qy=max(0f,dy)
    val len=hypot(qx,qy)
    val inside=r-len-min(0f,max(dx,dy))
    if(inside>depth)continue
    val nx=sign(x)*(if(len>0f)qx/len else if(dx>dy)1f else 0f)
    val ny=sign(y)*(if(len>0f)qy/len else if(dy>=dx)1f else 0f)
    val t=(1f-inside/depth).coerceIn(0f,1f)
    val delta=depth*1.14f*t*t
    u[i]=(i%w-nx*delta*w/width).coerceIn(0f,w-1.001f)
    v[i]=(i/w-ny*delta*h/height).coerceIn(0f,h-1.001f)
    val top=((y/height+.5f)*3f).coerceIn(0f,1f)
    weight[i]=(204*t*t*(3-2*t)*top).roundToInt()
   }
  }
  fun sample(raw:IntArray):IntArray{
   for(i in pixels.indices){
    val a=weight[i]
    if(a==0)continue
    val x=u[i].toInt();val y=v[i].toInt()
    val j=y*w+x;val fx=u[i]-x;val fy=v[i]-y
    fun channel(shift:Int):Int{
     fun c(k:Int)=(raw[k] ushr shift) and 255
     val first=c(j)+(c(j+1)-c(j))*fx
     val second=c(j+w)+(c(j+w+1)-c(j+w))*fx
     return (first+(second-first)*fy).roundToInt()
    }
    pixels[i]=(a shl 24) or (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
   }
   return pixels
  }
 }
 // Two separable box passes on the small, opaque texture. Apply once per input, independently of the display refresh rate.
 fun soften(data:IntArray,w:Int,h:Int,percent:Int){
  val r=(percent.coerceIn(0,100)*.16f).roundToInt()
  if(r==0)return
  val tmp=IntArray(data.size)
  fun pass(src:IntArray,dst:IntArray,n:Int,lines:Int,step:Int,stride:Int){
   val size=2*r+1
   for(j in 0 until lines){
    var red=0;var green=0;var blue=0
    val start=j*stride
    fun add(x:Int,sign:Int){
     val c=src[start+x.coerceIn(0,n-1)*step]
     red+=sign*((c ushr 16) and 255)
     green+=sign*((c ushr 8) and 255)
     blue+=sign*(c and 255)
    }
    for(x in -r..r)add(x,1)
    for(x in 0 until n){
     dst[start+x*step]=(-0x1000000) or ((red/size) shl 16) or ((green/size) shl 8) or (blue/size)
     add(x-r,-1);add(x+r+1,1)
    }
   }
  }
  repeat(2){pass(data,tmp,w,h,1,w);pass(tmp,data,h,w,w,1)}
 }
}
