package com.example.nothingisland

import android.content.Context
import android.graphics.Canvas
import android.graphics.Path
import android.widget.ImageView

// View outlines alone do not clip a software snapshot of the panel.
internal class RoundedArtwork(context:Context,private val radiusPx:Float):ImageView(context){
 private val mask=Path()
 override fun onSizeChanged(w:Int,h:Int,oldw:Int,oldh:Int){
  super.onSizeChanged(w,h,oldw,oldh)
  val r=minOf(radiusPx,w/2f,h/2f)
  mask.rewind()
  mask.addRoundRect(0f,0f,w.toFloat(),h.toFloat(),r,r,Path.Direction.CW)
 }
 override fun draw(canvas:Canvas){
  val saved=canvas.save()
  try{canvas.clipPath(mask);super.draw(canvas)}finally{canvas.restoreToCount(saved)}
 }
}
