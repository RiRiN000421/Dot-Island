package com.example.nothingisland

import android.content.Context
import android.content.Intent
import android.os.BatteryManager
import android.os.Build
import android.os.SystemClock
import android.util.TypedValue
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import java.util.Locale

/** Attached only to the expanded battery card. Updates labels without rebuilding the overlay. */
internal class ChargePanel(context:Context,private val ja:Boolean,private val battery:()->Intent?):LinearLayout(context){
 private val manager=context.getSystemService(BatteryManager::class.java)
 private fun dp(n:Int)=(n*resources.displayMetrics.density).toInt()
 private fun label(size:Int)=TextView(context).apply{
  setTextColor(if(size>14)0xffffffff.toInt() else 0xffe0e0e0.toInt())
  gravity=Gravity.CENTER
  includeFontPadding=false
  maxLines=1
  setAutoSizeTextTypeUniformWithConfiguration(9,size,1,TypedValue.COMPLEX_UNIT_SP)
  setShadowLayer(dp(3).toFloat(),0f,1f,0xdd000000.toInt())
 }
 private val status=label(14)
 private val stats=LinearLayout(context).apply{gravity=Gravity.CENTER}
 private fun metric(title:String):TextView{
  val cell=LinearLayout(context).apply{orientation=VERTICAL;gravity=Gravity.CENTER}
  val value=label(19)
  cell.addView(value,LayoutParams(-1,dp(26)))
  value.tag=title
  stats.addView(cell,LayoutParams(0,-1,1f))
  return value
 }
 private val power=metric(if(ja)"推定電力" else "Est. power")
 private val current=metric(if(ja)"電流" else "Current")
 private val temp=metric(if(ja)"電池温度" else "Battery temp")
 private var nextEstimate=0L
 private var estimate:String?=null
 private val tick=object:Runnable{
  override fun run(){
   if(isAttachedToWindow && battery()!=null){refresh();postDelayed(this,3000)}
  }
 }
 init{
  orientation=VERTICAL
  gravity=Gravity.CENTER
  addView(status,LayoutParams(-1,dp(22)))
  addView(stats,LayoutParams(-1,dp(30)).apply{topMargin=dp(4)})
  refresh()
 }
 override fun onAttachedToWindow(){super.onAttachedToWindow();postDelayed(tick,3000)}
 override fun onDetachedFromWindow(){removeCallbacks(tick);super.onDetachedFromWindow()}
 private fun refresh(){
  val i=battery()?:return
  fun extra(key:String)=i.getIntExtra(key,Int.MIN_VALUE)
  val state=extra(BatteryManager.EXTRA_STATUS)
  val full=state==BatteryManager.BATTERY_STATUS_FULL
  val charging=state==BatteryManager.BATTERY_STATUS_CHARGING
  val now=SystemClock.elapsedRealtime()
  if(!charging){estimate=null;nextEstimate=0L}
  else if(Build.VERSION.SDK_INT>=28 && now>=nextEstimate){
   estimate=ChargeInfo.eta(runCatching{manager.computeChargeTimeRemaining()}.getOrDefault(-1L),ja)
   nextEstimate=now+30000L
  }
  val ua=if(charging)runCatching{manager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)}.getOrDefault(Int.MIN_VALUE) else 0
  val data=ChargeInfo.read(ua,extra(BatteryManager.EXTRA_VOLTAGE),extra(BatteryManager.EXTRA_TEMPERATURE),charging)
  fun put(view:TextView,value:Double?,pattern:String){
   (view.parent as LinearLayout).visibility=if(value==null)GONE else VISIBLE
   if(value!=null){
    val number=String.format(Locale.US,pattern,value)
    view.text=IslandFonts.expanded(number)
    view.contentDescription="${view.tag} $number"
   }
  }
  put(power,data.watts,if((data.watts?:0.0)<0.05)"<0.1 W" else "%.1f W")
  put(current,data.amps,if((data.amps?:0.0)<0.005)"<0.01 A" else "%.2f A")
  put(temp,data.celsius,"%.1f °C")
  stats.visibility=if(data.amps==null && data.celsius==null)GONE else VISIBLE
  val title=when{
   full->if(ja)"満充電" else "Fully charged"
   charging->estimate.orEmpty()
   state==BatteryManager.BATTERY_STATUS_NOT_CHARGING->if(ja)"充電停止中" else "Not charging"
   else->if(ja)"電源に接続中" else "Plugged in"
  }
  status.visibility=if(title.isEmpty())GONE else VISIBLE
  status.text=IslandFonts.expanded(title)
 }
}
