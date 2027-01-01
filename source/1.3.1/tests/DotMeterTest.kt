package com.example.nothingisland
fun main(){
 for(period in listOf(120,220,500))for(i in 0..4){
  val values=(0..period*8).map{DotMeter.count(i,it.toLong(),period,true)}
  check(values.toSet()==setOf(1,2,3,4,5))
  check(values.zipWithNext().all{(a,b)->kotlin.math.abs(a-b)<=1})
  check(DotMeter.count(i,55L,period,false)==1)
 }
 println("PASS bottom anchored meter: five columns, all heights, speed range, pause")
}
