package com.example.nothingisland

import android.content.Context
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.os.Handler
import android.view.Display
import android.view.WindowManager
import androidx.compose.runtime.mutableStateOf

/** Observe status only. Never open a camera or change system settings. */
internal class ModeSignals(context:Context,private val devices:IslandDevices,private val emit:(String)->Unit){
 private val audio=context.getSystemService(AudioManager::class.java)
 private val camera=context.getSystemService(CameraManager::class.java)
 private var mode=-1
 private var active=false
 private val lights=ModeState()
 private val callback=object:CameraManager.TorchCallback(){
  override fun onTorchModeChanged(id:String,enabled:Boolean){
   if(!active)return
   val initial=enabled&&!devices.lit
   devices.status(id,enabled)
   val edge=lights.update(id,enabled)
   if(edge!=null)emit(if(edge)"light_on" else "light_off")
   else if(initial)emit("light_initial")
  }
  override fun onTorchModeUnavailable(id:String){
   if(active)devices.status(id,false)
   if(active)lights.update(id,false)?.let{emit("light_off")}
  }
 }
 fun start(handler:Handler){
  active=true
  mode=runCatching{audio.ringerMode}.getOrDefault(-1)
  runCatching{camera.registerTorchCallback(callback,handler)}
 }
 fun read(){
  if(!active)return
  val next=runCatching{audio.ringerMode}.getOrNull()?:return
  if(next==mode)return
  mode=next
  when(next){
   AudioManager.RINGER_MODE_NORMAL->emit("ring")
   AudioManager.RINGER_MODE_VIBRATE->emit("vibrate")
   AudioManager.RINGER_MODE_SILENT->emit("silent")
  }
 }
 fun close(){active=false;runCatching{camera.unregisterTorchCallback(callback)}}
}

internal class MotionRate{
 companion object{
  val last=mutableStateOf("—")
  fun request(lp:WindowManager.LayoutParams,display:Display?){
   runCatching{
    val m=display?.mode?:return
    lp.preferredRefreshRate=display.supportedModes.filter{it.physicalWidth==m.physicalWidth && it.physicalHeight==m.physicalHeight}
     .maxOfOrNull{it.refreshRate}?:m.refreshRate
   }
  }
 }
 private var first=0L
 private var end=0L
 private var intervals=0
 private var hz=0f
 fun draw(display:Display?){
  if(!INTERNAL_DIAGNOSTICS)return
  val now=System.nanoTime()
  if(first==0L)first=now else intervals++
  end=now
  hz=display?.refreshRate?:0f
 }
 fun finish(){
  if(intervals>=2 && end>first)last.value=java.lang.String.format(java.util.Locale.US,"%.1f Hz   ·   %.1f fps",hz,intervals*1e9/(end-first))
 }
}
