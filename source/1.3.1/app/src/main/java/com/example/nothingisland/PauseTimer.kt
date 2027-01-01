package com.example.nothingisland

/** First observation of a pause starts the timer. Repeated metadata does not reset it. */
internal class PauseTimer {
 private var since:Long?=null
 private var session:Any?=null
 fun reset(){since=null;session=null}
 fun remaining(token:Any,now:Long,seconds:Int,keep:Boolean):Long?{
  if(session!=token||since==null){session=token;since=now}
  if(keep)return null
  return (seconds.coerceIn(0,300)*1000L-(now-since!!).coerceAtLeast(0L)).coerceAtLeast(0L)
 }
}
