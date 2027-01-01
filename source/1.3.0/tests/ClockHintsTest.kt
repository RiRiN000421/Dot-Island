package com.example.nothingisland
fun main(){
 fun clock(channel:String,actions:List<String>,chrono:Boolean=false,down:Boolean=false,body:String="",ongoing:Boolean=true)=
  ClockHints.parse(null,channel,body,actions,ongoing,chrono,down,50000L,90000L,30000L to "0:30",true)
 check(clock("timer",listOf("一時停止"))?.epoch==120000L)
 check(clock("timer",listOf("再開"),true,true)?.epoch==0L)
 check(clock("timer",listOf("Resume"),false,false,ongoing=false)?.compact=="0:30")
 check(clock("stopwatch",listOf("Lap","Pause"),true)?.epoch==50000L)
 check(clock("stopwatch",listOf("Pause"))?.epoch==60000L)
 check(clock("alarm",listOf("Snooze","Dismiss"))?.kind=="alarm")
 check(clock("alarm",listOf("解除"),body="次のアラーム")==null)
 check(clock("alarm",emptyList(),body="missed alarm")==null)
 check(clock("generic",emptyList(),body="Clock")==null)
 check(clock("generic",listOf("一時停止"),true,true)?.kind=="timer")
 check(clock("generic",listOf("ラップ","一時停止"),true)?.kind=="stopwatch")
 check(ClockHints.parse(null,"timer","",listOf("Pause"),true,false,false,200000L,100000L,null,true)?.epoch==200000L)
 check(ClockHints.parse(null,"stop_watch","",listOf("一時停止"),true,false,false,80000L,100000L,null,true)?.epoch==80000L)
 check(ClockHints.parse(null,"timer","",listOf("再開"),true,true,true,150000L,100000L,null,true)?.paused==true)
 for(watch in listOf(true,false)){
  val start=if(watch)5000L else 15000L
  val live=ClockHints.resolve(watch,false,10000,start,null,null)
  val pause=ClockHints.resolve(watch,true,11000,start,null,live)
  val expected=if(watch)6000L else 4000L
  check(pause.held==expected && pause.base==null)
  check(ClockHints.resolve(watch,true,18000,null,null,pause)==pause)
  val resume=ClockHints.resolve(watch,false,20000,start,null,pause)
  check(resume.base==if(watch)14000L else 24000L)
  check(ClockHints.resolve(watch,false,21000,null,null,resume)==resume)
 }
 check(ClockHints.parse(null,"timer","",listOf("Pause"),true,true,true,130000L,100000L,60000L to "1:00",true)?.epoch==130000L)
 check(ClockHints.parse(null,"timer","",listOf("Pause"),true,true,true,100000L,100000L,10000L to "0:10",true)?.epoch==110000L)
 check(ClockHints.format(3661000L)=="1:01:01")
 check(ClockHints.format(59000L)=="0:59")
 println("PASS clock detection, timer end, duplicate pauses and resume")
}
