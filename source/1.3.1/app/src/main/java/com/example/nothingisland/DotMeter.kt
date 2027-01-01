package com.example.nothingisland

internal object DotMeter {
 private val steps=arrayOf(
  intArrayOf(5,2,4,1,3),intArrayOf(3,4,5,2,1),intArrayOf(1,5,3,4,2),
  intArrayOf(2,3,1,5,4),intArrayOf(4,1,2,3,5),intArrayOf(5,2,4,1,3),
  intArrayOf(3,5,2,4,1),intArrayOf(2,3,1,5,4))
 fun count(column:Int,now:Long,period:Int,playing:Boolean):Int{
  if(!playing)return 1
  val frame=((now/period)%steps.size).toInt()
  val first=steps[frame][column]
  val last=steps[(frame+1)%steps.size][column]
  return (first+(last-first)*(now%period).toFloat()/period+.5f).toInt().coerceIn(1,5)
 }
}
