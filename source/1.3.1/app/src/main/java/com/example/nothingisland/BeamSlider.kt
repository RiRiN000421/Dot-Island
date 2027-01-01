package com.example.nothingisland

import android.content.Context
import android.graphics.*
import android.widget.SeekBar

/** A horizontal light cone. The bright vertical edge is the draggable thumb. */
internal class BeamSlider(context:Context):SeekBar(context){
 private val brush=Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
 private val cone=Path()
 private val unit=resources.displayMetrics.density
 private val pad=(unit*9).toInt()
 private var beam:LinearGradient?=null
 private val stretch=Matrix()
 init{
  layoutDirection=LAYOUT_DIRECTION_LTR
  setPadding(pad,0,pad,0)
  thumb=null;progressDrawable=null;splitTrack=false
  beam=LinearGradient(0f,0f,1f,0f,intArrayOf(Color.WHITE,0xd4ffffff.toInt(),0x4cffffff,0x0cffffff),floatArrayOf(0f,.27f,.77f,1f),Shader.TileMode.CLAMP)
 }
 private fun shape(length:Float,reach:Float){
  val neck=height*.085f
  cone.rewind()
  cone.moveTo(0f,-neck);cone.lineTo(length,-reach)
  cone.lineTo(length,reach);cone.lineTo(0f,neck)
  cone.cubicTo(-neck*1.28f,neck,-neck*1.28f,-neck,0f,-neck)
  cone.close()
 }
 override fun onDraw(canvas:Canvas){
  val widthPx=(width-2*pad).coerceAtLeast(1).toFloat()
  val f=if(max>0)progress.toFloat()/max else 0f
  val end=widthPx*f
  val half=height*.39f
  canvas.save();canvas.translate(pad.toFloat(),height*.5f)
  shape(widthPx,half)
  brush.shader=null;brush.color=0x35ffffff
  canvas.drawPath(cone,brush)
  if(isEnabled){
   canvas.save();canvas.clipPath(cone)
   canvas.clipRect(-pad.toFloat(),-half,end,half)
   stretch.setScale(end.coerceAtLeast(unit*6),1f)
   beam?.setLocalMatrix(stretch)
   brush.color=Color.WHITE;brush.shader=beam
   canvas.drawPath(cone,brush)
   canvas.restore()
  }
  brush.shader=null
  brush.color=if(isEnabled)Color.WHITE else 0x70ffffff
  val h=height*(.205f+.235f*f)
  val r=1.8f*unit
  canvas.drawRoundRect(end-r,-h,end+r,h,r,r,brush)
  canvas.restore()
 }
}
