package com.example.nothingisland

import android.content.Context
import android.animation.ValueAnimator
import android.graphics.Rect
import android.view.*
import android.widget.LinearLayout
import android.widget.SeekBar
import kotlin.math.abs

/** Observe only gestures starting on the expanded card, never on its sliders or the tile grid. */
internal open class SwipePanel(context:Context):LinearLayout(context){
 private val slop=ViewConfiguration.get(context).scaledTouchSlop
 private val bounds=Rect()
 private var candidate:View?=null
 private var moving=false
 private var x=0f
 private var y=0f
 private var action:(()->Unit)?=null
 var face:View?=null
  set(value){
   field=value
   if(android.os.Build.VERSION.SDK_INT>=29){
    if(value==null)systemGestureExclusionRects=emptyList()
    else post{updateEdges()}
   }
  }
 private fun updateEdges(){
  if(android.os.Build.VERSION.SDK_INT<29)return
  val v=face?:return
  val rect=Rect()
  if(!v.getLocalVisibleRect(rect))return
  if(v!==this)offsetDescendantRectToMyCoords(v,rect)
  val edge=(24*resources.displayMetrics.density).toInt().coerceAtMost(width/2)
  systemGestureExclusionRects=listOf(Rect(0,rect.top,edge,rect.bottom),Rect(width-edge,rect.top,width,rect.bottom))
 }
 override fun onLayout(changed:Boolean,l:Int,t:Int,r:Int,b:Int){
  super.onLayout(changed,l,t,r,b)
  if(changed)updateEdges()
 }
 var dismiss:(()->Unit)?=null
 private val location=IntArray(2)
 private fun within(v:View,ev:MotionEvent):Boolean{
  v.getLocationOnScreen(location)
  return v.getLocalVisibleRect(bounds) &&
  bounds.contains(ev.rawX.toInt()-location[0],ev.rawY.toInt()-location[1])
 }
 private fun slider(v:View,ev:MotionEvent):Boolean{
  if(v is SeekBar)return within(v,ev)
  return v is ViewGroup && (0 until v.childCount).any{slider(v.getChildAt(it),ev)}
 }
 private var settling:ValueAnimator?=null
 val swiping get()=moving || settling!=null
 var onSlide:((Float)->Unit)?=null
 var onRest:(()->Unit)?=null
 private fun move(v:View,offset:Float){
  v.translationX=offset
  val fraction=(abs(offset)/v.width.coerceAtLeast(1)).coerceIn(0f,1f)
  v.alpha=1f-fraction*fraction
  onSlide?.invoke(fraction)
 }
 override fun onDetachedFromWindow(){
  val old=settling
  settling=null
  old?.cancel()
  candidate=null;moving=false;action=null
  super.onDetachedFromWindow()
 }
 private fun finish(commit:Boolean){
  val v=candidate
  val run=action
  val animate=moving
  candidate=null;moving=false;action=null
  if(!animate || v==null)return
  val from=v.translationX
  val to=if(commit)HiddenIslands.exitOffset(from,v.width) else 0f
  val animator=ValueAnimator.ofFloat(from,to)
  settling=animator
  animator.duration=if(commit)165L else 130L
  animator.interpolator=android.view.animation.DecelerateInterpolator(1.4f)
  animator.addUpdateListener{move(v,it.animatedValue as Float)}
  animator.addListener(object:android.animation.AnimatorListenerAdapter(){
   override fun onAnimationEnd(animation:android.animation.Animator){
    post{
     if(settling!==animation)return@post
     settling=null
     if(commit && run!=null && dismiss===run)run() else onRest?.invoke()
    }
   }
  })
  animator.start()
 }
 override fun dispatchTouchEvent(ev:MotionEvent):Boolean{
  if(settling!=null)return true
  if(ev.actionMasked==MotionEvent.ACTION_DOWN){
   finish(false)
   val v=face
   if(v!=null && dismiss!=null && within(v,ev) && !slider(v,ev)){
    candidate=v;action=dismiss;x=ev.rawX;y=ev.rawY
   }
  }
  val target=candidate?:return super.dispatchTouchEvent(ev)
  if(ev.pointerCount!=1 || target!==face || action!==dismiss || ev.actionMasked==MotionEvent.ACTION_CANCEL){
   val consumed=moving
   finish(false)
   return consumed || super.dispatchTouchEvent(ev)
  }
  val dx=ev.rawX-x
  val dy=ev.rawY-y
  val up=ev.actionMasked==MotionEvent.ACTION_UP
  if(!moving && (ev.actionMasked==MotionEvent.ACTION_MOVE || (up && HiddenIslands.swipeEnd(dx,dy,target.width,slop)))){
   if(HiddenIslands.horizontal(dx,dy,slop)){
    moving=true
    val cancel=MotionEvent.obtain(ev)
    cancel.action=MotionEvent.ACTION_CANCEL
    super.dispatchTouchEvent(cancel)
    cancel.recycle()
    target.animate().cancel()
   }else if(abs(dy)>slop && abs(dy)>abs(dx)*1.3f)finish(false)
  }
  if(moving){
   if(up){
    move(target,dx)
    finish(HiddenIslands.commits(dx,target.width,slop))
   }else{
    move(target,dx)
   }
   return true
  }
  if(ev.actionMasked==MotionEvent.ACTION_UP)finish(false)
  return super.dispatchTouchEvent(ev)
 }
}
