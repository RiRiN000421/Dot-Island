package com.example.nothingisland

/** Time is elapsedRealtime, all positions are milliseconds. */
internal class SeekWindow {
 private data class Request(val id:Any,val target:Long,val start:Long,val before:Long,var retried:Boolean=false)
 private var request:Request?=null
 val pending:Boolean get()=request!=null
 fun displayPosition(now:Long,reported:Long):Long{
  val r=request?:return reported
  // Only hold the finger position briefly while a fresh state is in flight.
  return if(!r.retried && now-r.start in 0L..600L)r.target else reported
 }
 fun rebase(now:Long,before:Long){
  request=request?.copy(start=now,before=before,retried=true)
 }
 fun clear(){request=null}
 fun start(id:Any,target:Long,now:Long,before:Long){request=Request(id,target,now,before)}
 fun resolve(id:Any,reported:Long,now:Long,speed:Float,stamp:Long,retry:(Long)->Unit,failed:()->Unit):Long{
  val r=request?:return reported
  if(id!=r.id){clear();return reported}
  val age=(now-r.start).coerceAtLeast(0L)
  val delta=(age*speed).toLong()
  val expected=r.target+delta
  val error=kotlin.math.abs(expected-reported)
  val oldError=kotlin.math.abs(r.before+delta-reported)
  val atBeginning=r.target==0L && reported in 0L..(age+1200L) && oldError>1800L
  if(atBeginning||((stamp==0L||stamp>=r.start)&&error<=1200L&&error+150L<oldError)){
   clear();return reported
  }
  if(age>=3200L){
   clear()
   failed()
   return reported
  }
  if(age>=1000L && !r.retried && error>1800L && oldError<1800L){
   r.retried=true
   // Some players ignore zero. Never use skipToPrevious for a seek.
   retry(if(r.target==0L)100L else r.target)
  }
  return reported
 }
}
