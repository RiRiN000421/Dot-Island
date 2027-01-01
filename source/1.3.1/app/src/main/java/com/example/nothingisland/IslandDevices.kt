package com.example.nothingisland

import android.app.Activity
import android.content.*
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics as Info
import android.hardware.camera2.CameraManager
import android.media.MediaRouter2
import android.os.*
import android.provider.Settings

internal object EarLevels{
 val ids=mutableMapOf<String,Int>()
 val names=mutableMapOf<String,String>()
 fun clear(){ids.clear();names.clear()}
}

// Only the Android permission prompt requires an Activity. All controls live in the overlay.
class LightPermission:Activity(){
 override fun onCreate(state:Bundle?){
  super.onCreate(state)
  if(state==null)requestPermissions(arrayOf(android.Manifest.permission.CAMERA),42)
 }
 override fun onRequestPermissionsResult(code:Int,permissions:Array<out String>,result:IntArray){
  super.onRequestPermissionsResult(code,permissions,result)
  if(code==42 && result.firstOrNull()==PackageManager.PERMISSION_GRANTED && IslandOverlayService.running)
   startService(Intent(this,IslandOverlayService::class.java).setAction("lightControls"))
  finish()
 }
}

internal class IslandDevices(private val context:Context){
 private val cameras=context.getSystemService(CameraManager::class.java)
 private var selected:String?=null
 var lit=false
 private var ceiling=1
 var level=1
 val allowed get()=context.checkSelfPermission(android.Manifest.permission.CAMERA)==PackageManager.PERMISSION_GRANTED
 fun status(id:String,on:Boolean){
  if(on){selected=id;lit=true}
  else if(selected==id)lit=false
 }
 fun permission(){
  runCatching{context.startActivity(Intent(context,LightPermission::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))}
 }
 fun output(){
  val shown=Build.VERSION.SDK_INT>=34 && runCatching{MediaRouter2.getInstance(context).showSystemOutputSwitcher()}.getOrDefault(false)
  if(!shown)bluetooth()
 }
 fun bluetooth(){
  runCatching{context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))}
 }
 private fun limit(id:String):Int{
  val info=cameras.getCameraCharacteristics(id)
  if(info.get(Info.FLASH_INFO_AVAILABLE)!=true || info.get(Info.LENS_FACING)!=Info.LENS_FACING_BACK)return 0
  return if(Build.VERSION.SDK_INT>=33)info.get(Info.FLASH_INFO_STRENGTH_MAXIMUM_LEVEL)?:1 else 1
 }
 fun maximum():Int{
  if(!allowed)return 0
  return runCatching{
   val best=if(lit)selected else cameras.cameraIdList.maxByOrNull{limit(it)}
   val id=best?:return 0
   val max=limit(id)
   if(max<1)return 0
   selected=id;ceiling=max
   if(lit && max>1 && Build.VERSION.SDK_INT>=33)level=cameras.getTorchStrengthLevel(id).coerceIn(1,max)
   max
  }.getOrDefault(0)
 }
 fun change(value:Int):Boolean{
  val id=selected?:return false
  return runCatching{
   if(value>0 && Build.VERSION.SDK_INT>=33 && ceiling>1){
    cameras.turnOnTorchWithStrengthLevel(id,value)
    level=value
   }else cameras.setTorchMode(id,value>0)
   true
  }.getOrDefault(false)
 }
}
