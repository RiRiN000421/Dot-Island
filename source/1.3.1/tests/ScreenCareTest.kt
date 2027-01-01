package com.example.nothingisland

import kotlin.math.abs
fun main(){
 check(ScreenCare.interval==3000L&&ScreenCare.rangeDp==8)
 for(margin in listOf(0,1,2,3,8,24,32)){
  var last=0;val seen=mutableSetOf<Int>()
  for(i in 0L..28800L){
   val (x,y)=ScreenCare.cameraOffset(i,24,margin)
   check(x==ScreenCare.offset(i,24,margin).first)
   check(abs(y)<=minOf(2,margin) && abs(y-last)<=1)
   last=y;seen.add(y)
  }
  val r=minOf(2,margin);check(seen==(-r..r).toSet())
 }
 check((0L..96L).any{abs(ScreenCare.offset(it,24,24).second)>2})
 println("PASS camera ±2px, margins 0..32, horizontal and lock drift preserved")
 for(h in listOf(0,2,8,16,24,32))for(v in listOf(0,2,8,16,24,32)){
  var last=ScreenCare.offset(0,h,v)
  for(i in 1L..28800L){
   val (x,y)=ScreenCare.offset(i,h,v)
   check(abs(x)<=h&&abs(y)<=v)
   check(abs(x-last.first)+abs(y-last.second)<=1)
   last=x to y
  }
 }
 println("PASS 24h pixel shifts, 36 ranges")
 for(h in 26..60)for(gap in 2..16){
  val main=IslandMotion.Pose(0f,0f,151f,h.toFloat())
  val sub=IslandMotion.Pose(75.5f+gap+h/2f,0f,h.toFloat(),h.toFloat())
  var last=sub.cx
  var connected=false
  for(i in 0..120){
   val f=IslandMotion.absorb(main,sub,main,i/120f,1f)
   check(f.x<=last+.001f && f.r>0 && f.join in 0f..1f && f.icon in 0f..1f)
   if(i==0)check(f.x==sub.cx && f.r==h/2f && f.icon==1f && f.join==0f)
   if(f.join>.6f && f.x+f.r>75.5f)connected=true
   if(i==120)check(f.x+f.r<=75.5f && f.icon==0f && f.swell==0f)
   last=f.x
  }
  check(connected)
 }
 println("PASS liquid absorption across 525 height and gap combinations")
 val a=listOf("music","battery")
 val b=listOf("battery","music")
 check(IslandMotion.shouldSwitch(a,b,null,null))
 check(IslandMotion.shouldSwitch(a,a.take(1),null,null))
 check(!IslandMotion.shouldSwitch(a,a,null,null))
 check(!IslandMotion.shouldSwitch(a,b,null,"music"))
 check(IslandMotion.shouldSwitch(a,b,"music","battery"))
 check(!IslandMotion.shouldSwitch(a,a.take(1),"music","music"))
 check(IslandMotion.shouldSwitch(listOf("track1"),listOf("track2"),"music","music"))
 var prev=0f
 for(i in 0..600){
  val t=IslandMotion.switchProgress(i/600f)
  check(t in prev..1f && t-prev<.003f)
  prev=t
 }
 check(prev==1f && IslandMotion.switchProgress(0f)==0f)
 println("PASS content selection, swap endpoints and monotonic interpolation")
}
