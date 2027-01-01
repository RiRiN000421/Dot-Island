package com.example.nothingisland

import android.app.Dialog
import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.WindowManager

/** This window stays below the interactive overlay. Its size excludes secondary tiles. */
internal class IslandBlur {
 private var dialog:Dialog?=null
 private var radius=0
 private var applied=-1
 private var corner=-1f
 private var failed=false
 val attached get()=dialog!=null
 fun close(){
  runCatching{dialog?.dismiss()}
  dialog=null;radius=0;applied=-1;corner=-1f;failed=false
 }
 fun update(context:Context,lp:WindowManager.LayoutParams,height:Int,round:Float,strength:Int,moving:Boolean){
  if(Build.VERSION.SDK_INT<31 || failed)return
  try{
   val d=dialog?:Dialog(context,R.style.IslandBlur).also{dialog=it}
   val win=checkNotNull(d.window)
   if(!d.isShowing){
    win.setType(lp.type)
    win.setDecorFitsSystemWindows(false)
    win.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
    win.setFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
      WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE)
    win.decorView.setPadding(0,0,0,0)
   }
   val a=win.attributes
   a.gravity=lp.gravity;a.x=lp.x;a.y=lp.y
   a.width=if(height>0)lp.width else 1
   a.height=height.coerceAtLeast(1)
   a.flags=(lp.flags or WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE) and
    WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH.inv()
   a.windowAnimations=0;if(Build.VERSION.SDK_INT>=34)a.setCanPlayMoveAnimation(false);a.setFitInsetsTypes(0)
   a.layoutInDisplayCutoutMode=lp.layoutInDisplayCutoutMode
   win.attributes=a
   if(corner!=round){
    corner=round
    win.setBackgroundDrawable(GradientDrawable().apply{setColor(0x01000000);cornerRadius=round})
   }
   radius=if(height>0)GlassOptics.blurRadius(strength,context.resources.displayMetrics.density) else 0
   progress(if(moving)0f else 1f)
   if(!d.isShowing)d.show()
  }catch(_:Exception){close();failed=true}
 }
 fun progress(t:Float){
  if(Build.VERSION.SDK_INT<31 || dialog==null)return
  // Avoid a new compositor blur kernel on every spring frame.
  val pixels=IslandMotion.blurPixels(t,radius)
  if(applied==pixels)return
  runCatching{dialog?.window?.setBackgroundBlurRadius(pixels);applied=pixels}
 }
}
