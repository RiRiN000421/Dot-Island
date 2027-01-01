package com.example.nothingisland
fun main(){
 val t=PauseTimer()
 fun left(now:Long,s:Int=30,keep:Boolean=false,id:String="A")=t.remaining(id,now,s,keep)
 check(left(0)==30000L)
 check(left(25000)==5000L)
 check(left(30000)==0L)
 check(left(40000,60)==20000L)
 check(left(41000,0)==0L)
 check(left(900000,30,true)==null)
 check(left(900001)==0L)
 check(left(900002,300,false,"B")==300000L)
 t.reset()
 check(left(930000)==30000L)
 check(left(930002,0,true)==null)
 check(left(930004,0)==0L)
 println("PASS: pause timer default, immediate, elapsed, always, change, resume and switch")
}
