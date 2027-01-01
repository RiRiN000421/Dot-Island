package com.example.nothingisland
internal object ScreenCare {
 const val interval=3000L
 const val rangeDp=8
 const val cameraVerticalPx=2
 fun cameraOffset(step:Long,range:Int,marginY:Int)=offset(step,range,marginY.coerceIn(0,cameraVerticalPx))
 // Reflect at the edges, advancing one axis per tick. No jump on wraparound.
 private fun axis(n:Long,r:Int):Int {
  if(r<=0)return 0
  val pos=(n%(4L*r)).toInt()
  return when {
   pos<=r -> pos
   pos<=3*r -> 2*r-pos
   else -> pos-4*r
  }
 }
 fun offset(step:Long,range:Int,vertical:Int=range):Pair<Int,Int>{
  val ySteps=if(vertical>0)step/3 else 0L
  return axis(step-ySteps,range) to axis(ySteps,vertical)
 }
}
