package com.example.nothingisland

import android.graphics.*
import android.graphics.drawable.GradientDrawable

internal data class CameraShade(val start:Float,val fade:Float){
 fun paint():Paint{
  val colors=IntArray(65){GlassOptics.cameraAlpha(it/64f,0f,1f) shl 24}
  return Paint(Paint.DITHER_FLAG).apply{shader=LinearGradient(0f,start,0f,start+fade,colors,null,Shader.TileMode.CLAMP)}
 }
}

/** Translucent lower rim. Cache the shaders until the measured capsule changes. */
internal class GlassSurface(radius:Float, private val density:Float,
 private val transparency:Int,private val texture:Bitmap?=null,private val tile:Boolean=false,private val art:Bitmap?=null,private val blur:Int=20,val cameraShade:CameraShade?=null): GradientDrawable() {
 private val cameraPaint=cameraShade?.paint()
 private var material:GlassMaterial?=null
 private var attempted=false
 private val finger=floatArrayOf(0f,0f,0f)
 private var pressedAt=-1000L
 private val tilePaint=Paint(Paint.FILTER_BITMAP_FLAG).apply{alpha=202}
 private val local by lazy{
  art?.let{
   val pixels=IntArray(160*64)
   it.getPixels(pixels,0,160,0,0,160,64)
   GlassOptics.soften(pixels,160,64,blur)
   Bitmap.createBitmap(pixels,160,64,Bitmap.Config.ARGB_8888)
  }
 }
 fun press(x:Float,y:Float){
  if(!android.animation.ValueAnimator.areAnimatorsEnabled() || !box.contains(x,y))return
  finger[0]=x;finger[1]=y
  pressedAt=android.os.SystemClock.uptimeMillis()
  invalidateSelf()
 }
 private var mesh:GlassOptics.Mesh?=null
 private val lens=Paint(Paint.FILTER_BITMAP_FLAG)
 private var band:GlassOptics.Band?=null
 private var bandImage:Bitmap?=null
 private var lastRaw:IntArray?=null
 private val previewRaw by lazy{
  val b=art?:texture?.let{glassPreview(0)}
  b?.let{image->IntArray(160*64).also{image.getPixels(it,0,160,0,0,160,64)}}
 }
 private var rim:Bitmap?=null
 private val box=RectF()
 private val path=Path()
 private val shine=Paint(Paint.ANTI_ALIAS_FLAG).apply{style=Paint.Style.STROKE}
 private val matrix=Matrix()
 private var tiltX=0f
 private var tiltY=0f
 private val track=Path()
 private val rect=Rect()
 fun reflect(x:Float,y:Float){
  tiltX=x;tiltY=y
  invalidateSelf()
 }
 fun bindTrack(parent:android.view.ViewGroup,seek:android.widget.SeekBar){
  seek.addOnLayoutChangeListener{_,_,_,_,_,_,_,_,_->
   val size=(5*density+.5f).toInt()
   val y=(seek.height-size)/2
   rect.set(seek.paddingLeft,y,seek.width-seek.paddingRight,y+size)
   parent.offsetDescendantRectToMyCoords(seek,rect)
   track.rewind()
   if(!rect.isEmpty)track.addRoundRect(RectF(rect),size/2f,size/2f,Path.Direction.CW)
   invalidateSelf()
  }
 }
 private val light=Paint(Paint.ANTI_ALIAS_FLAG)
 private val glints=Array(4){Paint(Paint.ANTI_ALIAS_FLAG)}
 init { cornerRadius=radius; setColor(Color.TRANSPARENT) }
 override fun onBoundsChange(b:Rect){
  super.onBoundsChange(b)
  if(b.isEmpty)return
  val h=b.height().toFloat()
  val w=b.width().toFloat()
  val clamp=Shader.TileMode.CLAMP
  box.set(b)
  if(!tile)mesh=GlassOptics.Mesh(w,h,cornerRadius)
  band=null;lastRaw=null;bandImage=null
  rim=glassRim(w,h,cornerRadius,density,tile)
  val end=GlassOptics.veil(162,transparency)
  val gradient=IntArray(65){i->
   val k=GlassOptics.ramp(i/64f)
   // CameraShade already provides the black-to-clear gradient. A second
   // opacity ramp here would compress the visible transition into the bottom.
   val alpha=when{
    tile->GlassOptics.tileAlpha(end,k)
    cameraShade!=null->end
    else->255-((255-end)*k+.5f).toInt()
   }
   val tint=k*k
   Color.argb(alpha,(45*tint).toInt(),(48*tint).toInt(),(71*tint).toInt())
  }
  light.isDither=true
  light.shader=LinearGradient(0f,box.top,0f,box.bottom,gradient,null,clamp)
  // Keep only soft reflections along the outer edge.
  shine.shader=LinearGradient(0f,h*.20f,w,h*.80f,
   intArrayOf(0x05ffffff,0xe8ffffff.toInt(),0x16ffffff,0x00ffffff,0x13ffffff,0xd9f1ffff.toInt(),0x09ffffff),
   floatArrayOf(0f,.098f,.22f,.50f,.72f,.89f,1f),clamp)
  val colors=intArrayOf(0xff54dafa.toInt(),0xff8b77ff.toInt(),0xffff64bf.toInt(),0xffffb477.toInt())
  val centers=floatArrayOf(.09f,.38f,.68f,.94f)
  for(i in glints.indices){
   val c=colors[i] and 0xffffff
   glints[i].alpha=((if(tile)90 else 255)*GlassOptics.rainbow).toInt()
   glints[i].shader=RadialGradient(box.left+w*centers[i],box.bottom+h*(if(i%2==0).16f else .24f),
    h*.77f,intArrayOf(c or 0xb0000000.toInt(),c or 0x40000000,c),floatArrayOf(0f,.46f,1f),clamp)
  }
  path.rewind()
  path.addRoundRect(box,cornerRadius,cornerRadius,Path.Direction.CW)
 }
 override fun getOutline(outline:Outline){outline.setRoundRect(bounds,cornerRadius);outline.alpha=0f}
 override fun draw(canvas:Canvas){
  if(bounds.isEmpty)return
  val saved=canvas.save()
  canvas.clipPath(path)
  val view=callback as? android.view.View

  val image=if(tile)null else (texture?:local)
  val reflected=texture==null && art!=null
  if(canvas.isHardwareAccelerated && !tile && !attempted){
   attempted=true
   material=GlassMaterial.create(art)
  }
  if(image!=null){
   val animate=android.animation.ValueAnimator.areAnimatorsEnabled()
   val t=if(animate)(android.os.SystemClock.uptimeMillis()%8800L)*.00071399833f else 0f
   mesh?.let{
    it.frame(t,tiltX,tiltY)
    lens.alpha=if(reflected)minOf(78,transparency*2) else 255
    canvas.drawBitmapMesh(image,GlassOptics.columns,GlassOptics.rows,it.points,0,null,0,lens)
    lens.alpha=255
   }
   if(animate && view!=null && view.isShown && view.isAttachedToWindow)view.postInvalidateOnAnimation()
  }
  val veil=canvas.save()
  if(!track.isEmpty)canvas.clipOutPath(track)
  canvas.drawPaint(light)
  if(image!=null && transparency>0 && (!reflected || material==null || !canvas.isHardwareAccelerated)){
   val raw=previewRaw
   if(raw!=null && lastRaw!==raw){
    val map=band?:GlassOptics.Band(160,64,box.width(),box.height(),cornerRadius).also{band=it}
    val b=bandImage?:Bitmap.createBitmap(160,64,Bitmap.Config.ARGB_8888).also{bandImage=it}
    b.setPixels(map.sample(raw),0,160,0,0,160,64)
    lastRaw=raw
   }
   bandImage?.let{
    lens.alpha=(transparency*5).coerceIn(0,210)
    canvas.drawBitmap(it,null,box,lens)
    lens.alpha=255
   }
  }
  if(tile && art!=null)GlassSource.tileReflection(art,blur,cornerRadius/box.width())?.let{canvas.drawBitmap(it,null,box,tilePaint)}
  for(p in glints)canvas.drawPaint(p)
  val age=android.os.SystemClock.uptimeMillis()-pressedAt
  val fx=material
  if(fx!=null && canvas.isHardwareAccelerated){
   finger[2]=GlassOptics.pulse(age)
   runCatching{
    fx.paint(canvas,box,cornerRadius,density,tiltX,tiltY,finger,(transparency/48f).coerceIn(0f,1f))
   }.onFailure{material=null}
   if(age in 0L..400L)view?.postInvalidateOnAnimation()
  }
  canvas.restoreToCount(veil)
  rim?.let{canvas.drawBitmap(it,null,box,lens)}
  val drift=if(texture!=null && android.animation.ValueAnimator.areAnimatorsEnabled())
   kotlin.math.sin((android.os.SystemClock.uptimeMillis()%6500L)*.000966644f)*.064f else 0f
  matrix.setTranslate(box.width()*(tiltX*.115f+drift),box.height()*tiltY*.28f)
  shine.shader?.setLocalMatrix(matrix)
  shine.strokeWidth=density*1.5f
  shine.alpha=if(tile)116 else 188
  canvas.drawPath(path,shine)
  // Cover reflections and highlights too, but leave foreground text untouched.
  cameraPaint?.let{canvas.drawPaint(it)}
  canvas.restoreToCount(saved)
 }
}
