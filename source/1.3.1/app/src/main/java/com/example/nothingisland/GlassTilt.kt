package com.example.nothingisland

import android.animation.ValueAnimator
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.View

/** Only observe gravity while a glass surface is on screen. */
internal class GlassTilt:SensorEventListener{
 private var manager:SensorManager?=null
 private var target:GlassSurface?=null
 private var x=0f
 private var y=0f
 fun press(x:Float,y:Float){target?.press(x,y)}
 fun bind(view:View?){
  val surface=view?.background as? GlassSurface
  if(surface==null || !ValueAnimator.areAnimatorsEnabled()){
   manager?.unregisterListener(this)
   manager=null
   target=null
   return
  }
  target=surface
  surface.reflect(x,y)
  if(manager!=null)return
  val m=(view?:return).context.getSystemService(SensorManager::class.java)?:return
  val sensor=m.getDefaultSensor(Sensor.TYPE_GRAVITY)?:m.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?:return
  if(runCatching{m.registerListener(this,sensor,40000)}.getOrDefault(false))manager=m
 }
 override fun onAccuracyChanged(sensor:Sensor?,accuracy:Int){}
 override fun onSensorChanged(e:SensorEvent){
  val nextX=GlassOptics.follow(x,-e.values[0]/5.6f)
  val nextY=GlassOptics.follow(y,(e.values[1]-6f)/5f)
  if(kotlin.math.abs(nextX-x)+kotlin.math.abs(nextY-y)<.004f)return
  x=nextX;y=nextY
  target?.reflect(x,y)
 }
}
