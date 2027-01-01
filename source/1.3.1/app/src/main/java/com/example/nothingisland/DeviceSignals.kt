package com.example.nothingisland

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.telephony.PhoneStateListener
import android.telephony.TelephonyManager

// Observe the output inventory separately from the Bluetooth profile broadcasts.
// A2DP and SCO can be added separately for the same pair of earbuds.
@Suppress("DEPRECATION","MissingPermission")
internal class DeviceSignals(
 private val context:Context,private val handler:Handler,
 private val onInventory:(Map<String,Boolean>)->Unit,private val onOutput:(String,Boolean,Boolean)->Unit,private val onRing:(Boolean,Boolean)->Unit
){
 private val audio=context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
 private val phone=context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
 private val routes=LiveEvents.Routes()
 private var watchingAudio=false
 private var watchingPhone=false
 private var listener:PhoneStateListener?=null
 private fun allowed(name:String)=context.checkSelfPermission(name)==PackageManager.PERMISSION_GRANTED
 private fun inventory():Map<String,Boolean>{
  val outputs=linkedMapOf<String,Boolean>()
  for(d in audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS)){
   val ear=when(d.type){
    AudioDeviceInfo.TYPE_BLUETOOTH_SCO,AudioDeviceInfo.TYPE_BLE_HEADSET,AudioDeviceInfo.TYPE_HEARING_AID->true
    AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,AudioDeviceInfo.TYPE_BLE_SPEAKER,AudioDeviceInfo.TYPE_BLE_BROADCAST->false
    else->continue
   }
   val name=d.productName?.toString()?.trim()?.take(60)?.ifEmpty{null}?:"Bluetooth"
   outputs[name]=ear||outputs[name]==true
  }
  return outputs
 }
 private val scan=Runnable{
  if(watchingAudio)runCatching{
   val current=inventory();onInventory(current);routes.update(current).forEach{onOutput(it.name,it.connected,it.headset)}
  }.onFailure{SignalReport.bluetooth="Audio · error"}
 }
 private val devices=object:AudioDeviceCallback(){
  private fun changed(){
   if(!watchingAudio)return
   handler.removeCallbacks(scan)
   handler.postDelayed(scan,220)
  }
  override fun onAudioDevicesAdded(addedDevices:Array<out AudioDeviceInfo>){changed()}
  override fun onAudioDevicesRemoved(removedDevices:Array<out AudioDeviceInfo>){changed()}
 }
 fun refresh(calls:Boolean,bt:Boolean){
  val listenBt=bt&&(Build.VERSION.SDK_INT<31||allowed(Manifest.permission.BLUETOOTH_CONNECT))
  if(listenBt&&!watchingAudio)runCatching{
   val current=inventory();routes.reset(current);onInventory(current)
   watchingAudio=true
   audio.registerAudioDeviceCallback(devices,handler)
   SignalReport.bluetooth="Audio · ready"
  }.onFailure{watchingAudio=false;SignalReport.bluetooth="Audio · unavailable"}
  if(!listenBt){
   onInventory(emptyMap())
   if(watchingAudio)runCatching{audio.unregisterAudioDeviceCallback(devices)}
   watchingAudio=false
   handler.removeCallbacks(scan)
   SignalReport.bluetooth=if(bt)"Bluetooth · permission" else "Bluetooth · OFF"
  }
  val listenPhone=calls&&allowed(Manifest.permission.READ_PHONE_STATE)&&phone!=null
  if(listenPhone&&!watchingPhone)runCatching{
   val callback=object:PhoneStateListener(){
    override fun onCallStateChanged(state:Int,ignored:String?){
     if(!watchingPhone||listener!==this)return
     val ringing=state==TelephonyManager.CALL_STATE_RINGING
     SignalReport.phone=if(ringing)"Phone · ringing" else if(state==TelephonyManager.CALL_STATE_OFFHOOK)"Phone · active" else "Phone · idle"
     onRing(ringing,state==TelephonyManager.CALL_STATE_OFFHOOK)
    }
   }
   listener=callback
   watchingPhone=true
   phone?.listen(callback,PhoneStateListener.LISTEN_CALL_STATE)
  }.onFailure{watchingPhone=false;SignalReport.phone="Phone · unavailable"}
  if(!listenPhone){
   if(watchingPhone){
    stopPhone()
    onRing(false,false)
   }
   SignalReport.phone=if(calls)"Phone · notifications only" else "Phone · OFF"
  }
 }
 private fun stopPhone(){
  watchingPhone=false
  listener?.let{runCatching{phone?.listen(it,PhoneStateListener.LISTEN_NONE)}}
  listener=null
 }
 fun close(){
  stopPhone()
  if(watchingAudio)runCatching{audio.unregisterAudioDeviceCallback(devices)}
  watchingAudio=false
  handler.removeCallbacks(scan)
 }
}

internal object SignalReport {
 @Volatile var phone="—"
 @Volatile var bluetooth="—"
 @Volatile var display="—"
}
