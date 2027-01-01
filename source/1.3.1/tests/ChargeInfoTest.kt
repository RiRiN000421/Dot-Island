package com.example.nothingisland

fun main(){
 check(ChargeInfo.percent(95,100)=="95%")
 check(ChargeInfo.percent(5,10)=="50%")
 check(ChargeInfo.percent(0,0)=="—")
 check(ChargeInfo.percent(-1,100)=="—")
 val data=ChargeInfo.read(2_500_000,4200,324,true)
 check(data==ChargeInfo.Reading(2.5,10.5,32.4))
 check(ChargeInfo.read(1_000_000,0,-20,true)==ChargeInfo.Reading(1.0,null,-2.0))
 for(bad in listOf(Int.MIN_VALUE,-200000,0,Int.MAX_VALUE)){
  check(ChargeInfo.read(bad,4200,Int.MIN_VALUE,true)==ChargeInfo.Reading(null,null,null))
 }
 check(ChargeInfo.read(1_000_000,4200,330,false)==ChargeInfo.Reading(null,null,33.0))
 for(ms in listOf(-1L,0L,Long.MAX_VALUE))check(ChargeInfo.eta(ms,true)==null)
 check(ChargeInfo.eta(1,true)=="満充電まで約1分")
 check(ChargeInfo.eta(3600000,true)=="満充電まで約1時間")
 check(ChargeInfo.eta(3600001,true)=="満充電まで約1時間1分")
 check(ChargeInfo.eta(3600001,false)=="Full in about 1h 1m")
 println("PASS charge units, invalid sensors, paused charging, percent and localized time")
}
