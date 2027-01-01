package com.example.nothingisland

import android.content.Context
import android.os.Build
import android.view.View
import android.view.ViewTreeObserver
import android.view.WindowManager

/** Separate clipped regions keep the space between tiles transparent. */
internal class TileBlur:ViewTreeObserver.OnPreDrawListener{
 private class Slot(val blur:IslandBlur=IslandBlur(),var left:Int=Int.MIN_VALUE,var top:Int=Int.MIN_VALUE,var size:Int=-1)
 private val handler=android.os.Handler(android.os.Looper.getMainLooper())
 private val release=Runnable{close()}
 private val slots=ArrayList<Slot>()
 private val location=IntArray(2)
 private var panel:View?=null
 private var items=listOf<View>()
 private var owner:Context?=null
 private var layout:WindowManager.LayoutParams?=null
 private var strength=0
 private var amount=1f
 fun close(){
  handler.removeCallbacks(release)
  panel?.viewTreeObserver?.takeIf{it.isAlive}?.removeOnPreDrawListener(this)
  slots.forEach{it.blur.close()}
  slots.clear()
  items=emptyList();panel=null;owner=null;layout=null
 }
 fun bind(ctx:Context,host:View,tiles:List<View>,lp:WindowManager.LayoutParams,power:Int,moving:Boolean):Boolean{
  if(Build.VERSION.SDK_INT<31){close();return false}
  if(tiles.isEmpty()){
   if(items.isNotEmpty()){
    panel?.viewTreeObserver?.takeIf{it.isAlive}?.removeOnPreDrawListener(this)
    items=emptyList();panel=null;owner=null;layout=null
    slots.forEach{it.blur.update(ctx,lp,0,0f,0,false)}
    handler.postDelayed(release,6000L)
   }
   return false
  }
  handler.removeCallbacks(release)
  panel?.viewTreeObserver?.takeIf{it.isAlive}?.removeOnPreDrawListener(this)
  panel=host;items=tiles;layout=lp;owner=ctx;strength=power;amount=if(moving)0f else 1f
  while(slots.size>tiles.size)slots.removeAt(slots.lastIndex).blur.close()
  var added=false
  for(i in tiles.indices){
   if(i==slots.size)slots.add(Slot())
   val slot=slots[i]
   slot.size=-1
   if(!slot.blur.attached){
    slot.blur.update(ctx,lp,0,0f,0,false)
    added=added||slot.blur.attached
   }
  }
  return added
 }
 fun listen(){panel?.viewTreeObserver?.addOnPreDrawListener(this)}
 fun progress(t:Float){amount=t;slots.forEach{it.blur.progress(t)}}
 override fun onPreDraw():Boolean{
  val ctx=owner?:return true
  val lp=layout?:return true
  for(i in items.indices){
   val tile=items[i]
   val slot=slots[i]
   tile.getLocationInWindow(location)
   val x=location[0];val y=location[1]
   val size=if(y>=0 && y+tile.height<=lp.height && x>=0 && x+tile.width<=lp.width)tile.width else 0
   if(slot.left==x&&slot.top==y&&slot.size==size)continue
   slot.left=x;slot.top=y;slot.size=size
   val params=WindowManager.LayoutParams().apply{copyFrom(lp);this.x=lp.x+slot.left;this.y=lp.y+slot.top;width=size}
   val round=(tile.background as? GlassSurface)?.cornerRadius?:size/2f
   slot.blur.update(ctx,params,size,round,strength,amount<1f)
   slot.blur.progress(amount)
  }
  return true
 }
}
