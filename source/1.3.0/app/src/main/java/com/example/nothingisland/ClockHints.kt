package com.example.nothingisland

internal object ClockHints {
 // Values here are elapsedRealtime milliseconds, never wall-clock time.
 data class Reading(val base:Long?,val held:Long?)
 fun resolve(watch:Boolean,paused:Boolean,now:Long,candidate:Long?,reported:Long?,old:Reading?):Reading{
  val live=old?.base?.let{if(watch)now-it else it-now}?.coerceAtLeast(0L)
  if(paused)return Reading(null,old?.held?:live?:reported)
  val resumed=old?.held?.let{if(watch)now-it else now+it}
  val base=when{
   resumed!=null && (candidate==null||kotlin.math.abs(candidate-resumed)>1500)->resumed
   candidate!=null->candidate
   else->old?.base
  }
  return Reading(base,if(base==null)reported else null)
 }
 fun format(ms:Long):String{
  val sec=ms.coerceAtLeast(0)/1000
  return if(sec>=3600)"%d:%02d:%02d".format(java.util.Locale.ROOT,sec/3600,sec/60%60,sec%60)
  else "%d:%02d".format(java.util.Locale.ROOT,sec/60,sec%60)
 }

 fun parse(category:String?,channel:String,text:String,actions:List<String>,ongoing:Boolean,
           chrono:Boolean,countDown:Boolean,stamp:Long,posted:Long,duration:Pair<Long,String>?,ja:Boolean):ActivityHint? {
  val info="$channel $text".lowercase()
  fun has(vararg keys:String)=keys.any{it in info}
  val controls=actions.joinToString(" ").lowercase()
  fun action(vararg keys:String)=keys.any{it in controls}
  val paused=action("resume","再開","続行","再スタート","再始動")||
   (!action("pause","一時停止")&&(has("paused","一時停止中","一時停止しました","停止中")||
    action("start","開始")&&action("reset","リセット")))
  val running=action("pause","一時停止")
  val kind=when {
   category=="stopwatch"||has("stopwatch","stop_watch","stop watch","ストップウォッチ")||action("lap","ラップ")->"stopwatch"
   countDown||has("timer","タイマー")||action("+1 min","+1分","1 分追加")->"timer"
   action("snooze","スヌーズ")&&!has("missed","upcoming","見逃","次のアラーム")->"alarm"
   (running||paused)&&stamp>posted+1000L->"timer"
   chrono && (running||paused)->"stopwatch"
   else->return null
  }
  if(kind=="alarm")return ActivityHint(kind,if(ja)"アラーム" else "Alarm",text.removeSuffix(" null").trim().take(80),"",buttons=actions)
  if(!ongoing&&!running&&!paused&&!chrono&&!action("stop","停止","reset","リセット"))return null
  val watch=kind=="stopwatch"
  val epoch=when{
   paused->0L
   !watch&&stamp>posted+500&&stamp-posted<366L*86400000L->stamp
   chrono&&stamp>0&&(watch||duration==null)->stamp
   duration==null&&stamp>0&&((!watch&&stamp>posted)||(watch&&stamp<posted&&posted-stamp<604800000L))->stamp
   duration!=null&&(running||ongoing||countDown)->posted+duration.first*(if(watch)-1 else 1)
   else->0L
  }
  val title=if(watch){if(ja)"ストップウォッチ" else "Stopwatch"}else if(ja)"タイマー" else "Timer"
  val state=when{
   paused->if(ja)"一時停止中" else "Paused"
   epoch>0->if(ja)"計測中" else "Running"
   else->"Google Clock"
  }
  return ActivityHint(kind,title,state,duration?.second.orEmpty(),epoch=epoch,paused=paused,buttons=actions)
 }
}
