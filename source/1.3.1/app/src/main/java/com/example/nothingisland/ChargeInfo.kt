package com.example.nothingisland

internal object ChargeInfo {
 data class Reading(val amps:Double?,val watts:Double?,val celsius:Double?)
 fun percent(level:Int,scale:Int)=if(scale>0 && level in 0..scale) "${level*100L/scale}%" else "—"
 // Positive net current into the battery, not the USB adapter's rated output.
 fun read(microamps:Int,millivolts:Int,tenths:Int,charging:Boolean):Reading{
  val amps=microamps.takeIf{charging && it in 1..50_000_000}?.div(1_000_000.0)
  val watts=if(millivolts in 1000..30000)amps?.times(millivolts/1000.0) else null
  return Reading(amps,watts,tenths.takeIf{it in -500..1200}?.div(10.0))
 }
 fun eta(ms:Long,ja:Boolean):String?{
  if(ms<=0 || ms==Long.MAX_VALUE)return null
  val minutes=(ms-1)/60000+1
  val h=minutes/60
  val m=minutes%60
  val parts=listOfNotNull(if(h>0)"$h"+(if(ja)"時間" else "h") else null,
   if(m>0)"$m"+(if(ja)"分" else "m") else null).joinToString(if(ja)"" else " ")
  return if(ja)"満充電まで約$parts" else "Full in about $parts"
 }
}
