package com.example.nothingisland

import android.app.*
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothA2dp
import android.bluetooth.BluetoothHeadset
import android.content.*
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.*
import android.provider.Settings
import android.view.*
import android.widget.*
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.media.MediaMetadata

class IslandOverlayService : Service() {
 companion object { internal var onHint:((String,ActivityHint?,Notification?)->Unit)?=null;var onMusicAccess:(()->Unit)?=null;  var running=false; }
 private data class Event(val kind:String,val title:String,val detail:String,val hint:ActivityHint?=null,val avatar:android.graphics.Bitmap?=null,val deviceIcon:String?=null,val battery:Int?=null)
 private fun enabled(e:Event):Boolean{
  if(!ActivityHints.available(e.kind))return false
  val setting=if(e.kind=="navigation")"maps_nav" else e.kind
  if(e.kind=="notification")return false
  if(e.hint?.dialer==true && !prefs.getBoolean("dialer_alerts",true))return false
  return prefs.getBoolean(setting,true)&&
   (e.hint?.call!=true||prefs.getBoolean("call",true))
 }
 private val chatIcons by lazy{ChatIcons(applicationContext)}
 private fun updateHint(id:String,hint:ActivityHint?,notice:Notification?=null){
  if(!running)return
  if(id.isEmpty()){
   events.filterValues{it.hint!=null}.keys.toList().forEach{updateHint(it.removePrefix("notice:"),null)}
   return
  }
  val key="notice:"+id
  if(hint==null&&events[key]?.hint==null)return
  if(hint?.kind!="quickshare" || hint.temporary){
   shareBoost.remove(key)?.let{handler.removeCallbacks(it)}
  }else if(key !in events){
   val end=Runnable{shareBoost.remove(key);render()}
   shareBoost[key]=end
   handler.postDelayed(end,prefs.getInt("boost_seconds",3).coerceIn(1,10)*1000L)
  }
  expiry.remove(key)?.let{handler.removeCallbacks(it)}
  val prior=clockReadings.remove(key)
  timerActions.remove(key)
  if(hint==null){calls.remove(key);events.remove(key)} else{
   var resolved=hint
   if(hint.kind in setOf("timer","stopwatch","alarm")){
    if(hint.kind!="alarm"){
     val now=SystemClock.elapsedRealtime()
     val base=hint.epoch.takeIf{it>0}?.let{now+it-System.currentTimeMillis()}
     val reported=hint.compact.takeIf{it.contains(':')}?.split(':')?.fold(0L){a,b->a*60+(b.toLongOrNull()?:0)}?.times(1000L)
     val reading=ClockHints.resolve(hint.kind=="stopwatch",hint.paused,now,base,reported,prior?.takeIf{events[key]?.kind==hint.kind})
     clockReadings[key]=reading
     reading.held?.let{resolved=hint.copy(compact=ClockHints.format(it))}
    }
    timerActions[key]=notice?.actions.orEmpty().filter{it.actionIntent!=null && it.remoteInputs.isNullOrEmpty()}.toTypedArray()
   }
   val event=Event(hint.kind,hint.title,hint.detail,resolved)
   if(hint.call || hint.kind=="call"){
    calls.update(key,events[key]?.hint?.ringing==true,hint.ringing,hint.dialer&&phoneActive)
   }else calls.remove(key)
   if(hint.temporary)temporary(key,event)else events[key]=event
   if(notice!=null && enabled(event) && ChatPolicy.showsAvatar(event.kind)){
    chatIcons.load(notice,hint){photo->
     // Ignore late results from a removed, replaced or expired notification.
     if(running && events[key]===event){
      events[key]=event.copy(avatar=photo)
      render()
     }
    }
   }
  }
  render()
 }
 private val events=linkedMapOf<String,Event>()
 private val hidden=HiddenIslands()
 private var musicPaused=false
 private fun displayId(key:String,item:Event):HiddenIslands.Id{
  // The connection banner and the persistent earphone tile represent one device.
  if(key=="bt" || key=="ears")return HiddenIslands.Id("device:"+item.title)
  val revision=when{
   item.kind=="music"->listOf(controller?.sessionToken,item.title,item.detail)
   item.hint?.call==true || item.kind=="call"->"call"
   ChatPolicy.isChat(item.kind)->item.hint?.posted
   else->item.kind
  }
  return HiddenIslands.Id(key,revision)
 }
 private fun dismissExpanded(key:String,id:HiddenIslands.Id){
  if(stopRequested || exiting)return
  val current=events[key]
  if(expanded==key && current!=null && displayId(key,current)==id){
   hidden.dismiss(id)
   expanded=null
   manualMain=null
  }
  // The expanded card has already exited. Never snapshot it for a second collapse.
  removeViews()
  render()
 }
 private val handler=Handler(Looper.getMainLooper())
 private val prefs by lazy {getSharedPreferences("island",MODE_PRIVATE)}
 private var windowOwner:WindowManager?=null
 private val wm get() = windowOwner ?: ((IslandTouchService.instance ?: this).getSystemService(WINDOW_SERVICE) as WindowManager).also{windowOwner=it}
 private val media by lazy {getSystemService(MEDIA_SESSION_SERVICE) as MediaSessionManager}
 private var controller:MediaController?=null
 private var root:SwipePanel?=null
 private var secondary:View?=null
 private var expanded:String?=null
 private val automatic=LiveEvents.Expansion()
 private fun local(ja:String,en:String):String{
  val lang=prefs.getString("lang","system")
  return if(if(lang=="system")java.util.Locale.getDefault().language=="ja" else lang?.startsWith("ja")==true)ja else en
 }
 private var manualMain:String?=null
 private var secondaryDragging=false
 private val tileOrder=mutableListOf<String>()
 private var cameraX=0
 private var cameraBottom=0
 private var exitY=0f
 private var exiting=false
 private var stopRequested=false
 private var registered=false
 private var lastSignature: List<Any?>?=null
 private var unlockPending=false
 private var reversingOpen=false
 private var opening:android.animation.ValueAnimator?=null
 private var islandAnimator:android.animation.ValueAnimator?=null
 private var motionLayer:View?=null
 private var seekView:SeekBar?=null
 private var elapsedView:TextView?=null
 private var totalView:TextView?=null
 private var dragging=false
 private var artCache:android.graphics.Bitmap?=null
 private var artTrack:String?=null
 private fun trackId():String { val m=MusicRemote.metadata(controller);return listOf(controller?.sessionToken,m?.getString(MediaMetadata.METADATA_KEY_MEDIA_ID),m?.getString(MediaMetadata.METADATA_KEY_TITLE),m?.getString(MediaMetadata.METADATA_KEY_ARTIST)).joinToString("|") }
 private fun position():Long {val st=controller?.playbackState?:return 0;val extra=if(st.state==PlaybackState.STATE_PLAYING&&st.lastPositionUpdateTime>0)( (SystemClock.elapsedRealtime()-st.lastPositionUpdateTime).coerceAtLeast(0)*st.playbackSpeed).toLong() else 0L;return (st.position+extra).coerceAtLeast(0)}
 private fun timeText(ms:Long):String {val sec=ms.coerceAtLeast(0)/1000;return if(sec>=3600) "%d:%02d:%02d".format(sec/3600,sec/60%60,sec%60) else "%d:%02d".format(sec/60,sec%60)}
 private val progressTick=object:Runnable{override fun run(){val duration=controller?.metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION)?:0L;val pos=if(duration>0)position().coerceAtMost(duration) else position();if(!dragging){val displayed=MusicRemote.display(this@IslandOverlayService,controller,pos);seekView?.isEnabled=duration>0 && SeekBridge.canSeek(controller);seekView?.alpha=if(seekView?.isEnabled==true)1f else .52f;seekView?.progress=if(duration>0)(displayed*1000/duration).toInt() else 0;elapsedView?.text=timeText(displayed)};totalView?.text=if(duration>0)timeText(duration) else "--:--";if(expanded!=null&&seekView!=null)handler.postDelayed(this,250)}}

 private val callback=object:MediaController.Callback(){override fun onSessionDestroyed(){handler.post{if(running)connectMedia()}};override fun onMetadataChanged(metadata:MediaMetadata?){updateMusic()};override fun onPlaybackStateChanged(state:PlaybackState?){updateMusic()}}
 private val sessions=MediaSessionManager.OnActiveSessionsChangedListener { chooseMusic(it.orEmpty()) }
 private val deviceControls by lazy{IslandDevices(this)}
 private var inventory=emptyMap<String,Boolean>()
 private var earName:String?=null
 private fun earList()=inventory.filter{LiveEvents.headset(it.key,it.value)!="bluetooth"}.keys.toList()
 private fun updateEars(){
  val choices=earList()
  val name=earName?.takeIf{it in choices}?:choices.firstOrNull()
  earName=name
  val headset=inventory.entries.firstOrNull{it.key==name}
  if(headset==null){
   if(expanded!="ears" || events["ears"]?.detail!="Offline")events.remove("ears")
  }else{
   val name=headset.key
   events["ears"]=Event("bluetooth",name,"Connected",deviceIcon=LiveEvents.headset(name,headset.value),battery=levels[EarLevels.names[name]])
  }
 }
 private fun lampEvent()=Event("torch",local("ライト","Flashlight"),if(deviceControls.lit)"ON" else "OFF",
    deviceIcon=if(deviceControls.lit)"light_on" else "light_off")
 private val modes by lazy{ModeSignals(this,deviceControls){id->
  val light=id.startsWith("light_")
  if(light){
   if(id!="light_initial" && deviceControls.lit && events["lamp"]?.deviceIcon!="light_on")hidden.restore("lamp")
   expiry.remove("lamp")?.let{handler.removeCallbacks(it)}
   if(deviceControls.lit||expanded=="lamp")events["lamp"]=lampEvent()
   else temporary("lamp",lampEvent(),1800L)
   if(id!="light_initial" && expanded==null && prefs.getBoolean("torch",true))manualMain="lamp"
   render()
   return@ModeSignals
  }
  val kind="ringer"
  if(running && prefs.getBoolean(kind,true) && getSystemService(PowerManager::class.java).isInteractive &&
     !getSystemService(KeyguardManager::class.java).isKeyguardLocked){
   val text=when(id){
    "silent"->local("消音","Silent")
    "vibrate"->local("バイブ","Vibrate")
    "ring"->local("着信音","Ring")
    else->"OFF"
   }
   temporary("mode",Event(kind,text,text,deviceIcon=id),1800L)
   render()
  }
 }}
 private var chargeIntent:Intent?=null
 private val receiver=object:BroadcastReceiver(){override fun onReceive(c:Context?,i:Intent?){if(i==null)return;when(i.action){
  android.media.AudioManager.RINGER_MODE_CHANGED_ACTION->{modes.read();return}
  Intent.ACTION_BATTERY_CHANGED->{
   val plugged=i.getIntExtra(BatteryManager.EXTRA_PLUGGED,0)!=0
   chargeIntent=if(plugged)i else null
   if(plugged){
    val percent=ChargeInfo.percent(i.getIntExtra(BatteryManager.EXTRA_LEVEL,-1),i.getIntExtra(BatteryManager.EXTRA_SCALE,100))
    events["charging"]=Event("charging","Charging",percent)
   }else events.remove("charging")
  }
  Intent.ACTION_SCREEN_OFF->{events.remove("mode");expanded=null;removeViews();if(stopRequested)stopSelf();return}
  Intent.ACTION_SCREEN_ON->{if(controller?.playbackState?.state==PlaybackState.STATE_PAUSED)updateMusic();if(prefs.getBoolean("lock_player",false)&&getSystemService(KeyguardManager::class.java).isKeyguardLocked&&controller?.playbackState?.state==PlaybackState.STATE_PLAYING){runCatching{startActivity(Intent(this@IslandOverlayService,LockPlayerActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP))}.onFailure{prefs.edit().putString("diag_lock",it.toString()).apply()}}}
  Intent.ACTION_USER_PRESENT->{if(controller?.playbackState?.state==PlaybackState.STATE_PAUSED)updateMusic();if(prefs.getBoolean("unlock",true))temporary("unlock",Event("unlock","Unlocked","✓"),1000)}
  BluetoothDevice.ACTION_ACL_CONNECTED,BluetoothDevice.ACTION_ACL_DISCONNECTED,
  BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED,BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED,
  BluetoothAdapter.ACTION_CONNECTION_STATE_CHANGED,leAudioAction,batteryAction->{bluetoothUpdate(i);return}
 };render()}}
 private val leAudioAction="android.bluetooth.action.LE_AUDIO_CONNECTION_STATE_CHANGED"
 private val batteryAction="android.bluetooth.device.action.BATTERY_LEVEL_CHANGED"
 private val calls=LiveEvents.CallPanels()
 private var phoneActive=false
 private var phoneRinging=false
 private val edges=LiveEvents.EdgeFilter()
 private val signals by lazy{
  DeviceSignals(this,handler,{current->
   if(inventory!=current){inventory=current;updateEars();handler.post{if(running)render()}}
  },{name,connected,headset->
   showDevice(name,connected,LiveEvents.headset(name,headset),null,"Audio")
  },{now,active->
   if(phoneRinging!=now||phoneActive!=active){
    phoneActive=active
    phoneRinging=now
    if(!now){
     // Retire only a system dialer alert observed during this call, never VoIP.
     events.entries.removeAll{it.value.hint?.dialer==true && it.value.hint?.ringing==true}
    }
    render()
   }
  })
 }
 private fun refreshSignals(){
  signals.refresh(prefs.getBoolean("call",true)&&prefs.getBoolean("dialer_alerts",true),prefs.getBoolean("bluetooth",true))
 }
 private fun showDevice(name:String,connected:Boolean,icon:String,id:String?,source:String){
  if(!running||stopRequested||!prefs.getBoolean("bluetooth",true))return
  val prior=events["bt"]
  val fresh=edges.accept(name,connected,SystemClock.elapsedRealtime())
  if(!connected){
   if(prior!=null && (prior.title==name || (id!=null&&id==shownDevice))){
    expiry.remove("bt")?.let{handler.removeCallbacks(it)}
    events.remove("bt")
    shownDevice=null
    render()
   }
   return
  }
  if(!fresh){
   if(prior?.title==name){
    if(id!=null)shownDevice=id
    val enhanced=if(prior.deviceIcon=="bluetooth")icon else prior.deviceIcon
    events["bt"]=prior.copy(deviceIcon=enhanced,battery=levels[id]?:prior.battery)
    render()
   }
   return
  }
  SignalReport.bluetooth=source+" · connected"
  shownDevice=id
  hidden.restore("device:"+name)
  automatic.newConnection()
  temporary("bt",Event("bluetooth",name,"Connected",deviceIcon=icon,battery=levels[id]))
  render()
 }
 private val levels=EarLevels.ids
 private val btPending=mutableMapOf<String,Runnable>()
 private var shownDevice:String?=null
 @Suppress("DEPRECATION","MissingPermission")
 private fun bluetoothUpdate(i:Intent){
  if(Build.VERSION.SDK_INT>=31&&checkSelfPermission(android.Manifest.permission.BLUETOOTH_CONNECT)!=android.content.pm.PackageManager.PERMISSION_GRANTED)return
  val d=runCatching{i.getParcelableExtra<BluetoothDevice>(BluetoothDevice.EXTRA_DEVICE)}.getOrNull()?:return
  val id=runCatching{d.address}.getOrNull()?:return
  if(i.action==batteryAction){
   val percent=i.getIntExtra("android.bluetooth.device.extra.BATTERY_LEVEL",-1)
   if(percent in 0..100)levels[id]=percent else levels.remove(id)
   runCatching{d.name}.getOrNull()?.trim()?.let{EarLevels.names[it]=id}
   updateEars()
   val old=events["bt"]
   if(old!=null&&shownDevice==id&&old.detail=="Connected"){
    events["bt"]=old.copy(battery=levels[id])
   }
   render()
   return
  }
  val profile=when(i.action){
   BluetoothDevice.ACTION_ACL_CONNECTED,BluetoothDevice.ACTION_ACL_DISCONNECTED->"acl"
   BluetoothAdapter.ACTION_CONNECTION_STATE_CHANGED->"adapter"
   BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED->"a2dp"
   BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED->"headset"
   else->"le"
  }
  val stateExtra=if(profile=="adapter")BluetoothAdapter.EXTRA_CONNECTION_STATE else BluetoothProfile.EXTRA_STATE
  val connected=if(profile=="acl")i.action==BluetoothDevice.ACTION_ACL_CONNECTED else when(i.getIntExtra(stateExtra,-1)){
   BluetoothProfile.STATE_CONNECTED->true
   BluetoothProfile.STATE_DISCONNECTED->false
   else->return
  }
  // A stale profile flag must not swallow a genuine reconnect.
  if(!connected && profile!="acl" && runCatching{d.bondState==BluetoothDevice.BOND_NONE}.getOrDefault(false) && shownDevice!=id)return
  val name=runCatching{d.name}.getOrNull()?.takeIf{it.isNotBlank()}?.take(60)?:"Bluetooth"
  val cls=runCatching{d.bluetoothClass?.deviceClass}.getOrNull()
  val audio=cls==android.bluetooth.BluetoothClass.Device.AUDIO_VIDEO_HEADPHONES||
    cls==android.bluetooth.BluetoothClass.Device.AUDIO_VIDEO_WEARABLE_HEADSET
  val icon=LiveEvents.headset(name,audio)
  btPending.remove(id)?.let{handler.removeCallbacks(it)}
  val task=Runnable{
   btPending.remove(id)
   if(!connected){levels.remove(id);EarLevels.names.entries.removeAll{it.value==id}}
   else EarLevels.names[name.trim()]=id
   updateEars()
   showDevice(name,connected,icon,id,profile)
  }
  btPending[id]=task
  handler.postDelayed(task,if(connected)80L else 320L)
 }
 private val expiry=mutableMapOf<String,Runnable>()
 private fun temporary(key:String,e:Event,duration:Long=prefs.getInt("boost_seconds",3).coerceIn(1,10)*1000L){expiry.remove(key)?.let{handler.removeCallbacks(it)};events[key]=e;val r=Runnable{events.remove(key);expiry.remove(key);render()};expiry[key]=r;handler.postDelayed(r,duration)}
 override fun onCreate(){super.onCreate();running=true;onHint=::updateHint;onMusicAccess={handler.post{if(running)connectMedia()}};val nm=getSystemService(NotificationManager::class.java);nm.createNotificationChannel(NotificationChannel("service","Dot Island",NotificationManager.IMPORTANCE_LOW));val expandAction=PendingIntent.getService(this,1,Intent(this,IslandOverlayService::class.java).setAction("expand"),PendingIntent.FLAG_IMMUTABLE);val open=PendingIntent.getActivity(this,0,Intent(this,MainActivity::class.java),PendingIntent.FLAG_IMMUTABLE);startForeground(1,Notification.Builder(this,"service").setSmallIcon(android.R.drawable.ic_dialog_info).setVisibility(Notification.VISIBILITY_PUBLIC).setContentTitle("Dot Island").setContentText("Overlay service").setContentIntent(open).setOngoing(true).addAction(Notification.Action.Builder(null,"Player",PendingIntent.getActivity(this,2,Intent(this,LockPlayerActivity::class.java),PendingIntent.FLAG_IMMUTABLE)).build()).addAction(Notification.Action.Builder(null,"Expand Island",expandAction).build()).build());val filter=IntentFilter().apply{addAction(android.media.AudioManager.RINGER_MODE_CHANGED_ACTION);addAction(Intent.ACTION_BATTERY_CHANGED);addAction(Intent.ACTION_SCREEN_ON);addAction(Intent.ACTION_SCREEN_OFF);addAction(Intent.ACTION_USER_PRESENT);addAction(BluetoothDevice.ACTION_ACL_CONNECTED);addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED);addAction(BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED);addAction(BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED);addAction(BluetoothAdapter.ACTION_CONNECTION_STATE_CHANGED);addAction(leAudioAction);addAction(batteryAction)};if(Build.VERSION.SDK_INT>=33){registerReceiver(receiver,filter,Context.RECEIVER_EXPORTED)}else{registerReceiver(receiver,filter)};registered=true;modes.start(handler);refreshSignals();connectMedia();IslandNotificationListener.refreshActive()}
 // A player may resume on a different session without changing the active list.
 private val shortcutWindow=LiveEvents.ShortcutWindow()
 private val endShortcuts=Runnable{shortcutWindow.clear();if(running && !stopRequested)render()}
 private fun clearShortcuts(){
  shortcutWindow.clear()
  handler.removeCallbacks(endShortcuts)
 }
 private fun showShortcuts(view:View):Boolean{
  if(exiting || stopRequested || !running || expanded!=null || !view.isAttachedToWindow ||
     getSystemService(KeyguardManager::class.java).isKeyguardLocked)return false
  val apps=standbyApps(prefs,true)
  if(apps.none{it!=null})return false
  careTouch=false
  view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
  shortcutWindow.show(SystemClock.uptimeMillis())
  handler.removeCallbacks(endShortcuts)
  handler.postDelayed(endShortcuts,10000L)
  render()
  return true
 }
 private var holdView:View?=null
 private var holdX=0f
 private var holdY=0f
 private var held=false
 private val holdTask=Runnable{
  val v=holdView
  if(v!=null && (v===root || v===secondary) && !secondaryDragging && !dragging){
   held=showShortcuts(v)
  }
 }
 private fun cancelHold(){handler.removeCallbacks(holdTask);holdView=null;held=false}
 private fun compactHold(v:View,ev:MotionEvent):Boolean{
  if(ev.actionMasked==MotionEvent.ACTION_DOWN){
   cancelHold()
   if(standbyApps(prefs,true).any{it!=null}){
    holdView=v;holdX=ev.rawX;holdY=ev.rawY
    handler.postDelayed(holdTask,ViewConfiguration.getLongPressTimeout().toLong())
   }
  }else if(holdView===v){
   val consumed=held
   val slop=ViewConfiguration.get(this).scaledTouchSlop
   if(ev.actionMasked==MotionEvent.ACTION_UP || ev.actionMasked==MotionEvent.ACTION_CANCEL ||
      (!held && (ev.pointerCount>1 || kotlin.math.abs(ev.rawX-holdX)>slop || kotlin.math.abs(ev.rawY-holdY)>slop)))cancelHold()
   return consumed
  }
  return false
 }
 private val standbyProbe=object:Runnable{
  override fun run(){
   if(!running || stopRequested || exiting || root==null || lastContent.firstOrNull()?.startsWith("standby|")!=true)return
   if(!getSystemService(PowerManager::class.java).isInteractive || getSystemService(KeyguardManager::class.java).isKeyguardLocked)return
   if(prefs.getBoolean("music",true)){
    val active=try{media.getActiveSessions(ComponentName(this@IslandOverlayService,IslandNotificationListener::class.java))}
     catch(_:SecurityException){return}
    if(active.any{it.playbackState?.state==PlaybackState.STATE_PLAYING && prefs.getBoolean(ChatPolicy.mediaKey(it.packageName),true)})
     chooseMusic(active)
   }
   handler.removeCallbacks(this)
   if(lastContent.firstOrNull()?.startsWith("standby|")==true)handler.postDelayed(this,5000)
  }
 }
 private fun connectMedia(){try{val component=ComponentName(this,IslandNotificationListener::class.java);media.removeOnActiveSessionsChangedListener(sessions);media.addOnActiveSessionsChangedListener(sessions,component,handler);chooseMusic(media.getActiveSessions(component))}catch(_:SecurityException){}}
 private fun chooseMusic(list:List<MediaController>){val next=MusicRemote.pick(MusicRemote.sessions(this,list).filter{prefs.getBoolean(ChatPolicy.mediaKey(it.packageName),true)},controller);if(next?.sessionToken!=controller?.sessionToken){controller?.unregisterCallback(callback);controller=next;MusicRemote.island(next);next?.registerCallback(callback,handler)};updateMusic()}
 private val pauseTimer=PauseTimer()
 private var pauseExpiry:Runnable?=null
 private var missingMusic:Runnable?=null
 private var skipUntil=0L
 private var retryMusic:Runnable?=null
 private var pendingRender=false
 private val timerTick=object:Runnable{override fun run(){if(events.values.any{it.kind in setOf("timer","stopwatch")}){timerLabels.forEach{(key,view)->view.text=timerText(key)};if(timerLabels.keys.any{clockReadings[it]?.base!=null})handler.postDelayed(this,200)}}}
 private var timerLabel:TextView?=null
 private var timerKey:String?=null
 private val timerLabels=mutableMapOf<String,TextView>()
 private val clockReadings=mutableMapOf<String,ClockHints.Reading>()
 private val timerActions=mutableMapOf<String,Array<Notification.Action>>()
 private fun timerText(key:String?):String {
  val reading=clockReadings[key]?:return "--:--"
  val watch=events[key]?.kind=="stopwatch"
  val ms=reading.held?:reading.base?.let{if(watch)SystemClock.elapsedRealtime()-it else it-SystemClock.elapsedRealtime()}?:return "--:--"
  return ClockHints.format(if(watch)ms else ms+999)
 }
 private fun timerRefresh(key:String){timerKey=key;timerLabel?.let{timerLabels[key]=it};handler.removeCallbacks(timerTick);handler.post(timerTick)}
 private fun skip(next:Boolean){
  skipUntil=SystemClock.elapsedRealtime()+12000
  pauseExpiry?.let{handler.removeCallbacks(it)};missingMusic?.let{handler.removeCallbacks(it)}
  MusicRemote.button(this,controller,if(next)1 else -1)
  retryMusic?.let{handler.removeCallbacks(it)};retryMusic=Runnable{connectMedia()};handler.postDelayed(retryMusic!!,500)
 }
 private fun updateMusic(){
  pauseExpiry?.let{handler.removeCallbacks(it)};missingMusic?.let{handler.removeCallbacks(it)}
  val c=controller;val m=MusicRemote.metadata(c);val state=c?.playbackState?.state
  if(state==PlaybackState.STATE_PAUSED || state==PlaybackState.STATE_STOPPED || state==PlaybackState.STATE_NONE)musicPaused=true
  if(state==PlaybackState.STATE_PLAYING && musicPaused){
   hidden.restore("music")
   musicPaused=false
  }
  val transitioning=SystemClock.elapsedRealtime()<skipUntil
  if(m==null||state==null||state==PlaybackState.STATE_STOPPED||state==PlaybackState.STATE_NONE){
   val delay=maxOf(2500L,skipUntil-SystemClock.elapsedRealtime())
   missingMusic=Runnable{val current=controller;val st=current?.playbackState?.state;if(MusicRemote.metadata(current)!=null&&st!=null&&st!=PlaybackState.STATE_STOPPED&&st!=PlaybackState.STATE_NONE){updateMusic()}else if(SystemClock.elapsedRealtime()<skipUntil){updateMusic()}else{pauseTimer.reset();events.remove("music");render()}}
   handler.postDelayed(missingMusic!!,delay)
  }else{
   events["music"]=Event("music",m.getString(MediaMetadata.METADATA_KEY_TITLE)?:"Music",m.getString(MediaMetadata.METADATA_KEY_ARTIST)?:"")
   if(state==PlaybackState.STATE_PAUSED){
    val left=pauseTimer.remaining(requireNotNull(c).sessionToken,SystemClock.elapsedRealtime(),
     prefs.getInt("music_hide_sec",30),prefs.getBoolean("music_keep_paused",false))
    if(left==0L)events.remove("music")
    else if(left!=null){
     pauseExpiry=Runnable{updateMusic()}
     handler.postDelayed(pauseExpiry!!,left)
    }
   }else if(state==PlaybackState.STATE_PLAYING)pauseTimer.reset()
   if(transitioning&&state!=PlaybackState.STATE_PLAYING){retryMusic?.let{handler.removeCallbacks(it)};retryMusic=Runnable{connectMedia()};handler.postDelayed(retryMusic!!,700)}
  };render()
 }
 override fun onStartCommand(i:Intent?,flags:Int,id:Int):Int{if(!Settings.canDrawOverlays(this)){stopSelf();return START_NOT_STICKY};when(i?.action){
  "stop"->{stopRequested=true;exitIsland();return START_NOT_STICKY}
  "mediaSettings"->{events.remove("music");connectMedia();render()}
  "refresh"->{lastSignature=null;refreshSignals();updateEars()}
  "earControls"->{
   updateEars()
   listOfNotNull(events["bt"],events["ears"]).forEach{hidden.restore("device:"+it.title)}
   if(events["ears"]==null)events["ears"]=Event("bluetooth",local("イヤホン","Earphones"),"Offline",deviceIcon="earbuds")
   expanded=if(events.containsKey("bt"))"bt" else "ears"
  }
  "lightControls"->{hidden.restore("lamp");lastSignature=null;events["lamp"]=lampEvent();expanded="lamp"}
  "previewCall"->if(INTERNAL_DIAGNOSTICS){
   val hint=ActivityHint("call",local("着信テスト","Incoming test"),local("表示のみ","Preview"),"","call",call=true,ringing=true)
   temporary("testCall",Event("call",hint.title,hint.detail,hint),5000)
  }
  "previewBt"->if(INTERNAL_DIAGNOSTICS){
   automatic.newConnection()
   temporary("bt",Event("bluetooth","Ear (3) · Test","Connected",deviceIcon="earbuds"),4000)
  };"pausePolicy"->{updateMusic()};"demo"->if(INTERNAL_DIAGNOSTICS){val kind=i.getStringExtra("demo")?:"music";temporary("demo",Event(if(kind=="dual")"music" else kind,"Demo $kind","Preview"));if(kind=="dual")temporary("demo2",Event("bluetooth","Nothing Ear","Connected"))};"start"->{stopRequested=false;if(exiting)removeViews();connectMedia();IslandNotificationListener.refreshActive()};"expand"->{expanded=events.entries.filter{enabled(it.value)&&hidden.visible(displayId(it.key,it.value))}.minByOrNull{rank(it.key,it.value)}?.key};"collapse"->{automatic.collapse(expanded);expanded=null};"touchChanged"->{removeViews()}};render();return START_NOT_STICKY}
 private fun dp(v:Int)=(v*resources.displayMetrics.density).toInt()
 private fun bg(radius:Int)=GradientDrawable().apply{setColor(Color.BLACK);cornerRadius=dp(radius).toFloat()}
 private fun label(s:CharSequence,size:Float=12f)=TextView(this).apply{text=s;textSize=size;setTextColor(Color.WHITE);gravity=Gravity.CENTER;maxLines=1;ellipsize=android.text.TextUtils.TruncateAt.END}
 private fun symbol(e:Event)=when(e.kind){"unlock"->"🔓︎";"music"->"♪";"charging"->"ϟ";"bluetooth"->"ᛒ";"navigation"->"➤";"call"->"☎";"alarm"->"◷";else->"●"}
 private fun priority(e:Event):Int{
  val order=ChatPolicy.priorityOrder(prefs.getString("priority_order",null))
  if(e.kind=="quickshare")return order.size
  return order.indexOf(if(e.kind=="navigation")"maps_nav" else e.kind).let{if(it<0)99 else it}
 }
 private val shareBoost=mutableMapOf<String,Runnable>()
 private fun rank(key:String,e:Event):Int=when{key=="ears"->90;e.hint?.ringing==true->if(e.kind=="line")-400-e.hint.buttons.size else -400;e.kind in setOf("call","alarm")||e.hint?.call==true->-200+priority(e);(expiry.containsKey(key)||shareBoost.containsKey(key))&&prefs.getBoolean(ChatPolicy.boostKey(e.kind),true)->-100+priority(e);else->priority(e)}
 private fun params(w:Int,h:Int,x:Int,y:Int)=WindowManager.LayoutParams(w,h,if(IslandTouchService.instance!=null)WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY else WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,PixelFormat.TRANSLUCENT).apply{windowAnimations=0;if(Build.VERSION.SDK_INT>=34)setCanPlayMoveAnimation(false);gravity=Gravity.TOP or Gravity.LEFT;this.x=x;this.y=y;if(Build.VERSION.SDK_INT>=30){setFitInsetsTypes(0);setFitInsetsIgnoringVisibility(false)};if(Build.VERSION.SDK_INT>=28)layoutInDisplayCutoutMode=if(Build.VERSION.SDK_INT>=30)WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS else WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES}
 private val tilt=GlassTilt()
 private val nativeBlur=IslandBlur()

 private val tileBlur=TileBlur()
 private fun blurProgress(t:Float){nativeBlur.progress(t);tileBlur.progress(t)}
 private fun screenRadius():Float{
  if(Build.VERSION.SDK_INT>=31){
   val r=runCatching{
    val insets=wm.maximumWindowMetrics.windowInsets
    listOf(RoundedCorner.POSITION_TOP_LEFT,RoundedCorner.POSITION_TOP_RIGHT)
     .mapNotNull{insets.getRoundedCorner(it)?.radius}.filter{it>0}.minOrNull()
   }.getOrNull()
   if(r!=null)return r.toFloat()
  }
  return dp(32).toFloat()
 }
 private fun removeViews(){clearShortcuts();cancelHold();handler.removeCallbacks(standbyProbe);tilt.bind(null);nativeBlur.close();tileBlur.close();exiting=false;lastContent=emptyList();handler.removeCallbacks(careTick);careScheduled=false;careTouch=false;careStep=0L;careX=0;careY=0;dragging=false;secondaryDragging=false;handler.removeCallbacks(timerTick);timerLabel=null;timerLabels.clear();pendingRender=false;islandAnimator?.removeAllListeners();islandAnimator?.cancel();islandAnimator=null;removeMotionLayer();handler.removeCallbacks(progressTick);seekView=null;elapsedView=null;totalView=null;lastSignature=null;root?.let{runCatching{wm.removeView(it)}};secondary?.let{runCatching{wm.removeView(it)}};root=null;secondary=null;windowOwner=null}
 private val soundArtwork by lazy { SoundArtwork(this){if(running && !stopRequested){lastSignature=null;render()}} }
 private fun artwork():android.graphics.Bitmap? {
  val id=trackId()
  if(id!=artTrack){artTrack=id;artCache=null}
  val m=MusicRemote.metadata(controller)
  val bitmap=m?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)?:m?.getBitmap(MediaMetadata.METADATA_KEY_ART)?:m?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
  if(controller?.packageName==MusicRemote.SOUNDCLOUD){
   if(bitmap!=null && !bitmap.isRecycled){soundArtwork.clear();return bitmap}
   return soundArtwork.get(controller,m)
  }
  if(bitmap!=null)artCache=bitmap
  return artCache
 }
 private fun chatImage(event:Event,profile:Boolean):View{
  val photo=if(profile)event.avatar else chatIcons.app(event.kind)
  if(photo==null)return glyph(if(profile)"profile" else event.kind)
  return RoundedArtwork(this,dp(100).toFloat()).apply{
   scaleType=ImageView.ScaleType.CENTER_CROP
   setImageBitmap(photo)
   contentDescription=if(profile)"Avatar" else event.title
  }
 }
 private fun artView(size:Int,radius:Int=5)=RoundedArtwork(this,dp(radius).toFloat()).apply{setImageBitmap(artwork());scaleType=ImageView.ScaleType.CENTER_CROP;background=bg(radius);clipToOutline=true;layoutParams=LinearLayout.LayoutParams(size,size)}
 private fun albumIcon(size:Int,radius:Float,border:Int):View=FrameLayout(this).apply{
  background=GradientDrawable().apply{setColor(Color.BLACK);cornerRadius=radius}
  clipToOutline=true
  val inset=dp(border)
  val inner=(size-2*inset).coerceAtLeast(1)
  val image=RoundedArtwork(this@IslandOverlayService,IslandMotion.artworkCorner(radius,inset,inner))
  image.scaleType=ImageView.ScaleType.CENTER_CROP
  image.setImageBitmap(artwork())
  addView(image,FrameLayout.LayoutParams(inner,inner,Gravity.CENTER))
 }
 private fun glyph(kind:String, sizeDp:Int=if(kind=="charging")17 else 23, relativeScale:Float=1f)=object:View(this@IslandOverlayService){
  private val buds=when(kind){
   "earbuds","solid_buds"->context.getDrawable(R.drawable.ic_solid_buds)
   else->null
  }
  override fun onSizeChanged(w:Int,h:Int,oldw:Int,oldh:Int){
   super.onSizeChanged(w,h,oldw,oldh)
   val side=(minOf(w,h,dp(sizeDp))*relativeScale+.5f).toInt()
   val l=(w-side)/2;val t=(h-side)/2
   buds?.setBounds(l,t,l+side,t+side)
  }
  private val pen=android.graphics.Paint(3).apply{color=Color.WHITE;strokeWidth=2.4f;style=android.graphics.Paint.Style.STROKE;strokeCap=android.graphics.Paint.Cap.ROUND;strokeJoin=android.graphics.Paint.Join.ROUND}
  override fun onDraw(c:android.graphics.Canvas){super.onDraw(c);buds?.let{it.draw(c);return};val z=minOf(width,height,dp(sizeDp))/24f*relativeScale;c.save();c.translate((width-24*z)/2,(height-24*z)/2);c.scale(z,z)
   fun line(vararg v:Float){val p=android.graphics.Path();p.moveTo(v[0],v[1]);for(i in 2 until v.size step 2)p.lineTo(v[i],v[i+1]);c.drawPath(p,pen)}
   when(kind){
    "silent","ring"->{
     c.drawArc(6f,4f,18f,17f,180f,180f,false,pen)
     line(6f,10.5f,6f,14f,4f,17f,20f,17f,18f,14f,18f,10.5f)
     c.drawArc(10f,18f,14f,22f,0f,180f,false,pen)
     if(kind=="silent")line(2f,2f,22f,22f) else {line(2f,8f,4f,4f);line(20f,4f,22f,8f)}
    }
    "vibrate"->{c.drawRoundRect(7f,4f,17f,20f,2f,2f,pen);line(3f,7f,1f,12f,3f,17f);line(21f,7f,23f,12f,21f,17f)}
    "beam_handle"->{
     pen.style=android.graphics.Paint.Style.FILL
     val body=android.graphics.Path().apply{
      fillType=android.graphics.Path.FillType.EVEN_ODD
      moveTo(1f,10f);quadTo(1f,8f,3f,8f);lineTo(13f,8f);lineTo(17f,5.5f)
      lineTo(18f,5.5f);lineTo(18f,18.5f);lineTo(17f,18.5f);lineTo(13f,16f)
      lineTo(3f,16f);quadTo(1f,16f,1f,14f);close()
      addCircle(9.8f,12f,1.45f,android.graphics.Path.Direction.CW)
     }
     c.drawPath(body,pen)
     c.drawRoundRect(19.5f,5.5f,23f,18.5f,1.4f,1.4f,pen)
     pen.style=android.graphics.Paint.Style.STROKE
    }
    "light_on","light_off"->{
     line(6f,7f,18f,7f,18f,10f,15f,13f,15f,22f,9f,22f,9f,13f,6f,10f,6f,7f)
     if(kind=="light_on"){line(12f,1f,12f,3f);line(5f,2f,7f,4f);line(19f,2f,17f,4f)}else line(3f,3f,21f,21f)
    }
    "download"->{line(12f,2f,12f,15f);line(6f,10f,12f,16f,18f,10f);line(3f,17f,3f,21f,21f,21f,21f,17f)}
    "profile"->{c.drawCircle(12f,12f,10.5f,pen);c.drawCircle(12f,9f,3.3f,pen);c.drawArc(5f,15f,19f,26f,190f,160f,false,pen)}
    "line"->{c.drawRoundRect(2f,3f,22f,18f,7f,7f,pen);line(11f,18f,9f,22f,16f,18f);line(8f,10f,16f,10f)}
    "instagram"->{c.drawRoundRect(3f,3f,21f,21f,5f,5f,pen);c.drawCircle(12f,12f,4f,pen);c.drawCircle(17.5f,6.5f,.6f,pen)}
    "headphones"->{c.drawArc(3f,3f,21f,21f,180f,180f,false,pen);c.drawRoundRect(3f,12f,8f,20f,2f,2f,pen);c.drawRoundRect(16f,12f,21f,20f,2f,2f,pen)}
    "discord"->{c.drawRoundRect(4f,2f,20f,16f,5f,5f,pen);line(8f,9f,8f,10f);line(16f,9f,16f,10f);line(8f,21f,16f,21f)}
    "call"->{c.drawArc(3f,-5f,29f,21f,90f,90f,false,pen);line(3f,8f,3f,3f,8f,3f,10f,9f,6f,12f);line(12f,18f,15f,14f,21f,16f,21f,21f,16f,21f)}
    "quickshare"->{line(2f,8f,21f,8f,16f,3f);line(22f,16f,3f,16f,8f,21f)}
    "charging"->{c.drawRoundRect(2f,6f,20f,18f,3f,3f,pen);line(22f,10f,22f,14f);line(12f,8f,9f,12f,14f,12f,11f,16f)};"bluetooth"->line(6f,6f,18f,18f,12f,23f,12f,1f,18f,6f,6f,18f);"unlock"->{c.drawRoundRect(5f,11f,19f,21f,2f,2f,pen);c.drawArc(8f,2f,18f,14f,180f,180f,false,pen);line(8f,8f,8f,11f)};"check"->line(4f,12f,10f,18f,21f,6f);"cross"->{line(5f,5f,19f,19f);line(19f,5f,5f,19f)};"nav_left"->line(17f,21f,17f,8f,4f,8f,10f,2f,4f,8f,10f,14f);"nav_right"->line(7f,21f,7f,8f,20f,8f,14f,2f,20f,8f,14f,14f);"nav_unknown"->{c.drawCircle(12f,12f,8f,pen);c.drawCircle(12f,12f,2f,pen)};"nav_straight"->{line(12f,22f,12f,3f);line(4f,11f,12f,3f,20f,11f)};"navigation"->line(12f,2f,21f,21f,12f,16f,3f,21f,12f,2f);"timer"->{line(5f,3f,19f,3f,5f,21f,19f,21f,5f,3f)}
    "stopwatch"->{c.drawCircle(12f,14f,8f,pen);line(9f,2f,15f,2f);line(12f,2f,12f,6f);line(12f,14f,16f,10f)}
    "bell"->{line(4f,18f,6f,15f,6f,10f);c.drawArc(6f,4f,18f,16f,180f,180f,false,pen);line(18f,10f,18f,15f,20f,18f,4f,18f);line(11f,21f,13f,21f)}; "alarm"->{c.drawCircle(12f,13f,8f,pen);line(12f,8f,12f,13f,16f,15f);line(2f,6f,6f,2f);line(18f,2f,22f,6f)};"music"->{line(10f,18f,10f,5f,20f,3f,20f,15f);c.drawCircle(7f,18f,3f,pen);c.drawCircle(17f,15f,3f,pen)};else->c.drawCircle(12f,12f,6f,pen)};c.restore()
  }
 }
 private fun roundedTrack():android.graphics.drawable.Drawable {
  fun bar(color:Int)=GradientDrawable().apply{setColor(color);cornerRadius=dp(5)/2f;setSize(dp(100),dp(5))}
  val layers=android.graphics.drawable.LayerDrawable(arrayOf(bar(if(prefs.getBoolean("glass",false)) GlassOptics.trackTint else 0xff444444.toInt()),android.graphics.drawable.ClipDrawable(bar(Color.WHITE),Gravity.LEFT,android.graphics.drawable.ClipDrawable.HORIZONTAL)))
  layers.setId(0,android.R.id.background);layers.setId(1,android.R.id.progress);for(i in 0..1){layers.setLayerHeight(i,dp(5));layers.setLayerGravity(i,Gravity.CENTER_VERTICAL or Gravity.FILL_HORIZONTAL)};return layers
 }
 private fun mediaButton(symbol:String,compact:Boolean)=object:View(this@IslandOverlayService){
  private val paint=android.graphics.Paint(3).apply{color=Color.WHITE;strokeCap=android.graphics.Paint.Cap.ROUND;strokeJoin=android.graphics.Paint.Join.ROUND;strokeWidth=3.5f}
  init{contentDescription=when(symbol){"|◀"->"Previous";"▶|"->"Next";"Ⅱ"->"Pause";else->"Play"}}
  override fun onDraw(c:android.graphics.Canvas){val z=dp(if(compact)20 else 24)/24f;c.save();c.translate((width-24*z)/2,(height-24*z)/2);c.scale(z,z);if(symbol=="Ⅱ"){paint.strokeWidth=5f;c.drawLine(8f,5f,8f,19f,paint);c.drawLine(16f,5f,16f,19f,paint)}else{val prev=symbol=="|◀";val next=symbol=="▶|";if(prev){c.translate(24f,0f);c.scale(-1f,1f)};val path=android.graphics.Path().apply{moveTo(if(prev||next)5f else 7f,5f);lineTo(if(prev||next)16f else 19f,12f);lineTo(if(prev||next)5f else 7f,19f);close()};paint.style=android.graphics.Paint.Style.FILL_AND_STROKE;paint.strokeWidth=3f;c.drawPath(path,paint);paint.style=android.graphics.Paint.Style.FILL;if(prev||next){paint.strokeWidth=3.5f;c.drawLine(20f,5f,20f,19f,paint)}};c.restore()}
 }
 private fun openNotificationApp(key:String,item:Event):Boolean{
  if(!ChatPolicy.canOpenFromPreview(item.kind,item.hint?.call==true,key,expanded))return false
  val id=key.removePrefix("notice:")
  val opened=IslandNotificationListener.openChatTarget(id,item.kind,item.hint?.posted?:-1L) || runCatching {
   val pkg=checkNotNull(ChatPolicy.appPackage(item.kind))
   val launch=packageManager.getLaunchIntentForPackage(pkg)
   if(launch!=null) startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED))
   else if(Build.VERSION.SDK_INT>=33)packageManager.getLaunchIntentSenderForPackage(pkg).sendIntent(this,0,null,null,null)
   else error("No launcher")
   true
  }.getOrDefault(false)
  if(opened){
   if(expanded!=null){expanded=null;handler.post{render()}}
  }else Toast.makeText(this,local("アプリを開けません","Cannot open app"),Toast.LENGTH_SHORT).show()
  return true
 }
 private fun launchPlayer(){
  val player=controller?:return
  val pkg=player.packageName
  val opened=runCatching{
   val launch=packageManager.getLaunchIntentForPackage(pkg)
   if(launch!=null)startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED))
   else if(Build.VERSION.SDK_INT>=33)packageManager.getLaunchIntentSenderForPackage(pkg).sendIntent(this,0,null,null,null)
   else error("No launcher")
   true
  }.getOrDefault(false) || runCatching{checkNotNull(player.sessionActivity).send();true}.getOrDefault(false)
  if(opened){expanded=null;render()}else Toast.makeText(this,local("再生アプリを開けません","Cannot open player"),Toast.LENGTH_SHORT).show()
 }
 private fun wave(expandedMeter:Boolean=false)=object:View(this@IslandOverlayService){
  private val paint=android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply{color=Color.WHITE}
  override fun onDraw(c:android.graphics.Canvas){
   val playing=controller?.playbackState?.state==PlaybackState.STATE_PLAYING
   val scale=prefs.getInt("waveScale",95).coerceIn(50,120)/100f
   val period=prefs.getInt("waveSpeed",220).coerceIn(120,500)
   val pitch=minOf(height/(if(expandedMeter)6.75f else 10f),width/6.9f)*scale
   val baseline=height*.5f+2f*pitch
   for(i in 0..4){
    val x=width*.5f+(i-2f)*pitch*1.15f
    val count=DotMeter.count(i,SystemClock.uptimeMillis(),period,playing)
    for(k in 0 until count)c.drawCircle(x,baseline-k*pitch,pitch*.38f,paint)
   }
   if(playing&&isAttachedToWindow)postInvalidateOnAnimation()
  }
 }
 private data class MotionImage(val bitmap:android.graphics.Bitmap?,val live:View?,val pose:IslandMotion.Pose,val primaryHeight:Float,val radius:Float,val shade:CameraShade?){var recording:Any?=null;var softness=0}
 // Keep the old, stationary surface until the first snapshot has actually drawn.
 private var outgoingWindows=emptyList<View>()
 private fun retireOutgoing(){
  val old=outgoingWindows
  outgoingWindows=emptyList()
  old.forEach{v->runCatching{wm.removeViewImmediate(v)}}
 }
 private fun removeMotionLayer(){retireOutgoing();opening=null;reversingOpen=false;motionLayer?.let{runCatching{wm.removeViewImmediate(it)}};motionLayer=null}
 private fun drawMotion(canvas:android.graphics.Canvas,image:MotionImage,dst:android.graphics.RectF,paint:android.graphics.Paint,focus:Boolean=false){
  if(paint.alpha==0||dst.isEmpty)return
  val live=image.live
  if(live==null){image.bitmap?.let{canvas.drawBitmap(it,null,dst,paint)};return}
  // Use the final hardware material, artwork and text during the reveal.
  val checkpoint=if(paint.alpha<255)canvas.saveLayerAlpha(dst,paint.alpha) else canvas.save()
  canvas.clipRect(dst)
  canvas.translate(dst.left,dst.top)
  canvas.scale(dst.width()/image.pose.width,dst.height()/image.pose.height)
  if(Build.VERSION.SDK_INT>=29 && canvas.isHardwareAccelerated){
   // Record static expanded content once, then replay it under the changing mask.
   val node=image.recording as? android.graphics.RenderNode ?: android.graphics.RenderNode("Island reveal").also{
    it.setPosition(0,0,live.width,live.height)
    image.recording=it
   }
   if(!node.hasDisplayList()){
    val recording=node.beginRecording()
    try{live.draw(recording)}finally{node.endRecording()}
   }
   if(focus && Build.VERSION.SDK_INT>=31){
    val level=IslandMotion.softness(dst.width()/image.pose.width)
    if(level!=image.softness){
     val r=level*resources.displayMetrics.density*1.5f
     node.setRenderEffect(if(level==0)null else android.graphics.RenderEffect.createBlurEffect(r,r,android.graphics.Shader.TileMode.CLAMP))
     image.softness=level
    }
   }
   canvas.drawRenderNode(node)
  }else live.draw(canvas)
  canvas.restoreToCount(checkpoint)
 }
 private fun snapshot(v:View?,prepare:Boolean=false,live:Boolean=false):MotionImage? {
  v?:return null
  val lp=v.layoutParams as? WindowManager.LayoutParams?:return null
  val w=lp.width;val h=lp.height
  if(w<=0||h<=0)return null
  return runCatching{
   if(prepare){v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));v.layout(0,0,w,h)}
   if(v.width!=w||v.height!=h)return null
   // Bound transient texture uploads on dense displays and tall tile grids.
   val scale=if(w*h<240000)1f else minOf(1f,2f/resources.displayMetrics.density,kotlin.math.sqrt(540000f/w/h))
   val bitmap=if(live)null else run{
   val bitmap=android.graphics.Bitmap.createBitmap((w*scale+.5f).toInt().coerceAtLeast(1),(h*scale+.5f).toInt().coerceAtLeast(1),android.graphics.Bitmap.Config.ARGB_8888)
   val canvas=android.graphics.Canvas(bitmap)
   canvas.scale(bitmap.width.toFloat()/w,bitmap.height.toFloat()/h)
   v.draw(canvas)
   bitmap.prepareToDraw()
   bitmap
   }
   val scroll=(v as? LinearLayout)?.getChildAt(0) as? ScrollView
   val primary=(scroll?.getChildAt(0) as? LinearLayout)?.getChildAt(0)
   val mainHeight=if(primary!=null && scroll!=null)(primary.bottom-scroll.scrollY).coerceIn(0,h) else h
   val radius=((primary?:v).background as? GradientDrawable)?.cornerRadius?:mainHeight/2f
   val shade=((primary?:v).background as? GlassSurface)?.cameraShade?.let{it.copy(start=it.start+lp.y-(scroll?.scrollY?:0))}
   MotionImage(bitmap,if(live)v else null,IslandMotion.Pose(lp.x+w/2f,lp.y+h/2f,w.toFloat(),h.toFloat()),mainHeight.toFloat(),minOf(mainHeight/2f,radius),shade)
  }.getOrNull()
 }
 private fun startCameraMotion(from:List<MotionImage>,to:List<MotionImage>,cx:Float,cy:Float,swap:Boolean,compact:Boolean,unchanged:Set<Int>){
  val targets=listOfNotNull(root,secondary)
  fun reveal(){retireOutgoing();blurProgress(1f);targets.forEach{it.alpha=1f;it.scaleX=1f;it.scaleY=1f;it.translationX=0f;it.translationY=0f}}
  if(from.isEmpty()||to.size!=targets.size){reveal();return}
  val splitting=swap && compact && from.size==1 && to.size==2
  val liquid=splitting || (swap && compact && from.size==2 && to.size==1)
  val images=from+to
  val pad=dp(12)
  val left=(minOf(cx-dp(18),images.minOf{it.pose.cx-it.pose.width/2})-pad).toInt().coerceAtLeast(0)
  val top=(minOf(cy-dp(18),images.minOf{it.pose.cy-it.pose.height/2})-pad).toInt().coerceAtLeast(0)
  val right=(maxOf(cx+dp(18),images.maxOf{it.pose.cx+it.pose.width/2})+pad).toInt().coerceAtMost(resources.displayMetrics.widthPixels)
  val bottom=(maxOf(cy+dp(18),images.maxOf{it.pose.cy+it.pose.height/2})+pad).toInt().coerceAtMost(resources.displayMetrics.heightPixels)
  val duration=prefs.getInt("motionDuration",400).coerceIn(200,600)
  val bounce=prefs.getInt("bounce",20).coerceIn(0,20)/20f
  
  var progress=0f
  var firstFrame=true
  val rate=MotionRate()
  val layer=object:View(this@IslandOverlayService){
   private val paint=android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG)
   private val dest=android.graphics.RectF()
   private val clip=android.graphics.Path()
   private val bounds=android.graphics.RectF()
   private fun drawDrop(canvas:android.graphics.Canvas){
    val pair=if(splitting)to else from
    val single=if(splitting)from else to
    val side=pair[1]
    val f=IslandMotion.absorb(pair[0].pose,side.pose,single[0].pose,if(splitting)1f-progress else progress,bounce)
    paint.color=Color.BLACK
    val a=f.cap
    val b=f.r
    if(f.swell>0f){
     dest.set(f.ax-f.swell-a,f.ay-a,f.ax+a,f.ay+a)
     canvas.drawRoundRect(dest,a,a,paint)
    }
    val dx=f.x-f.ax
    val dy=f.y-f.ay
    val distance=kotlin.math.hypot(dx,dy)
    if(distance+b<=a)return
    canvas.drawCircle(f.x,f.y,b,paint)
    if(f.join>0f && distance>0f){
     // Tangents to both circular outlines, mirrored about their line of centres.
     val save=canvas.save()
     canvas.translate(f.ax,f.ay)
     canvas.rotate(Math.toDegrees(kotlin.math.atan2(dy,dx).toDouble()).toFloat())
     fun angle(r:Float,other:Float):Float{
      val cosine=(distance*distance+r*r-other*other)/(2f*distance*r)
      return (kotlin.math.acos(cosine.coerceIn(-1f,1f))+.69f*f.join).coerceAtMost(1.52f)
     }
     val u=angle(a,b)
     val v=angle(b,a)
     val x1=a*kotlin.math.cos(u)
     val y1=a*kotlin.math.sin(u)
     val x2=distance-b*kotlin.math.cos(v)
     val y2=b*kotlin.math.sin(v)
     if(x2>x1){
      val h1=minOf((x2-x1)*.53f,y1*.92f)
      val h2=minOf((x2-x1)*.53f,y2*.92f)
      val c1=x1+h1*y1/a
      val c2=x2-h2*y2/b
      val k1=y1-h1*x1/a
      val k2=y2-h2*(distance-x2)/b
      clip.rewind()
      clip.moveTo(x1,-y1)
      clip.cubicTo(c1,-k1,c2,-k2,x2,-y2)
      clip.lineTo(x2,y2)
      clip.cubicTo(c2,k2,c1,k1,x1,y1)
      clip.close()
      canvas.drawPath(clip,paint)
     }
     canvas.restoreToCount(save)
    }
    if(f.icon>0f){
     dest.set(f.x-b,f.y-b,f.x+b,f.y+b)
     paint.alpha=(255*f.icon).toInt()
     drawMotion(canvas,side,dest,paint)
    }
   }
   private fun drawSwap(canvas:android.graphics.Canvas){
    val t=IslandMotion.switchProgress(progress)
    val travel=dp(if(compact)7 else 12).toFloat()
    fun draw(image:MotionImage,opacity:Float,shift:Float,scale:Float=1f){
     if(opacity<=0f)return
     val p=image.pose
     val w=p.width*scale/2;val h=p.height*scale/2
     dest.set(p.cx-w,p.cy-h+shift,p.cx+w,p.cy+h+shift)
     paint.alpha=(255*opacity).toInt().coerceIn(0,255)
     drawMotion(canvas,image,dest,paint)
    }
    val save=canvas.save()
    canvas.translate(-left.toFloat(),-top.toFloat())
    if(liquid)drawDrop(canvas)
    for(index in 0 until maxOf(from.size,to.size)){
     if(liquid && index==1)continue
     val old=from.getOrNull(index)
     val next=to.getOrNull(index)
     if(old==null && next!=null){draw(next,t,0f,.65f+.35f*t);continue}
     if(next==null && old!=null){draw(old,1f-t,0f,1f-.35f*t);continue}
     if(old==null||next==null)continue
     if(index in unchanged && old.pose==next.pose){draw(next,1f,0f);continue}
     if(compact){
      val a=old.pose;val b=next.pose
      fun blend(x:Float,y:Float)=x+(y-x)*t
      val x=blend(a.cx,b.cx);val y=blend(a.cy,b.cy)
      val rx=blend(a.width,b.width)/2;val ry=blend(a.height,b.height)/2
      bounds.set(x-rx,y-ry,x+rx,y+ry)
      val checkpoint=canvas.save()
      clip.rewind();clip.addRoundRect(bounds,ry,ry,android.graphics.Path.Direction.CW)
      canvas.clipPath(clip);canvas.drawColor(Color.BLACK)
      if(t<.38f)draw(old,IslandMotion.outgoing(t),-travel*t)
      else draw(next,IslandMotion.incoming(t),travel*(1f-t))
      canvas.restoreToCount(checkpoint)
     }else{
      if(t<.38f)draw(old,IslandMotion.outgoing(t),-travel*t)
      else draw(next,IslandMotion.incoming(t),travel*(1f-t))
     }
    }
    canvas.restoreToCount(save)
   }
   override fun onDraw(canvas:android.graphics.Canvas){
    if(firstFrame){
     firstFrame=false
     postOnAnimation{
      if(motionLayer===this){
       retireOutgoing()
       // View.animation is a different, normally null, legacy Animation.
       this@IslandOverlayService.islandAnimator?.start()
      }
     }
    }
    rate.draw(display)
    if(swap){drawSwap(canvas);return}
    // Both directions use exactly the same camera-relative geometry.
    val frame=IslandMotion.lift(if(compact)1f-progress else progress,bounce)
    val small=if(compact)to else from
    val large=if(compact)from else to
    canvas.save();canvas.translate(-left.toFloat(),-top.toFloat())
    paint.color=Color.BLACK
    if(frame.hub>0f){
     paint.alpha=(255f*frame.hub).toInt()
     canvas.drawCircle(cx,cy,dp(10).toFloat(),paint)
    }
    fun group(items:List<MotionImage>,sx:Float,sy:Float,opacity:Float){
     if(sx<=0f || opacity<=0f)return
     paint.alpha=(255f*opacity).toInt().coerceIn(0,255)
     for(i in items.indices){
      val image=items[i]
      val p=IslandMotion.anchored(image.pose,cx,cy,sx,sy)
      dest.set(p.cx-p.width/2,p.cy-p.height/2,p.cx+p.width/2,p.cy+p.height/2)
      drawMotion(canvas,image,dest,paint,items===large)
     }
    }
    group(small,frame.small,frame.small,IslandMotion.switchProgress(frame.small*1.8f))
    group(large,frame.wide,frame.tall,IslandMotion.switchProgress(frame.wide*7f))
    canvas.restore()
   }
  }
  // One transparent, non-interactive drawing surface; no per-frame window moves.
  val lp=params((right-left).coerceAtLeast(1),(bottom-top).coerceAtLeast(1),left,top).apply{
   MotionRate.request(this,root?.display?:wm.defaultDisplay)
   flags=(flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE) and WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH.inv()
  }
  try{wm.addView(layer,lp);motionLayer=layer}catch(_:Exception){reveal();return}
  islandAnimator=android.animation.ValueAnimator.ofFloat(0f,1f).apply{
   if(!swap&&!compact)opening=this
   this.duration=when{!swap->duration.toLong();!liquid->duration*2L/3;else->duration.toLong()};interpolator=android.view.animation.LinearInterpolator()
   addUpdateListener{progress=it.animatedValue as Float;blurProgress(if(compact)0f else progress);layer.invalidate()}
   addListener(object:android.animation.AnimatorListenerAdapter(){override fun onAnimationEnd(a:android.animation.Animator){
    if(motionLayer!==layer)return
    rate.finish()
    opening=null
    if(reversingOpen){
     islandAnimator=null
     removeMotionLayer()
     pendingRender=false
     lastSignature=null;lastContent=emptyList()
     render()
     return
    }
    reveal();islandAnimator=null
    // Keep drawing the exact endpoint during the live surface handoff.
    progress=1f;layer.invalidate()
    layer.postOnAnimation{
     if(motionLayer===layer){removeMotionLayer();if(pendingRender){pendingRender=false;handler.post{render()}}}
    }
   }})
  }
 }
 private var marginX=0
 private var lastContent=emptyList<String>()
 private var careStep=0L
 private var careTouch=false
 private var careX=0
 private var careY=0
 private var marginY=0
 private var careScheduled=false
 private val careTick=object:Runnable{
  override fun run(){
   if(!running || root==null){careScheduled=false;return}
   if(careTouch||dragging||secondaryDragging||islandAnimator?.isRunning==true||motionLayer!=null){handler.postDelayed(this,1000);return}
   val on=prefs.getBoolean("screen_care",true)
   if(on && expanded==null){careStep++;applyCare();handler.postDelayed(this,ScreenCare.interval)}else careScheduled=false
  }
 }
 private fun applyCare(){
  if(!prefs.getBoolean("screen_care",true)||expanded!=null)return
  val windows=listOfNotNull(root,secondary).filter{it.isAttachedToWindow}
  if(windows.isEmpty())return
  val paramsList=windows.map{it.layoutParams as WindowManager.LayoutParams}
  val left=paramsList.minOf{it.x}-careX
  val right=paramsList.maxOf{it.x+it.width}-careX
  val room=resources.displayMetrics.widthPixels-right
  val limit=minOf(left,room,marginX).coerceAtLeast(0)
  val (dx,dy)=ScreenCare.cameraOffset(careStep,limit,marginY)
  val nextX=dx
  val top=paramsList.first().y-careY
  val nextY=dy.coerceIn(-minOf(top.coerceAtLeast(0),marginY),marginY)
  for((i,v) in windows.withIndex()){
   val lp=paramsList[i]
   if(nextX!=careX||nextY!=careY){
    lp.x+=nextX-careX;lp.y+=nextY-careY
    runCatching{wm.updateViewLayout(v,lp)}
   }
  }
  careX=nextX;careY=nextY
 }
 private fun exitIsland()=animatePresence(false)
 private fun animatePresence(entering:Boolean){
  if(exiting)return
  val targets=listOfNotNull(root,secondary)
  fun reveal(){retireOutgoing();blurProgress(1f);targets.forEach{it.alpha=1f}}
  val images=targets.mapNotNull{snapshot(it,entering,entering&&expanded!=null)}
  val canMove=images.isNotEmpty() && images.size==targets.size && android.animation.ValueAnimator.areAnimatorsEnabled() &&
   getSystemService(PowerManager::class.java).isInteractive && !getSystemService(KeyguardManager::class.java).isKeyguardLocked
  if(!canMove){if(entering)reveal() else removeViews();if(stopRequested)stopSelf();return}
  val cx=cameraX.toFloat()
  val cy=exitY
  val d=dp(20).toFloat()
  val bounce=prefs.getInt("bounce",20).coerceIn(0,20)/20f
  val pad=dp(4)+kotlin.math.ceil(images.maxOf{maxOf(it.pose.width,it.pose.height)}*.04f).toInt()
  val left=(minOf(cx-d,images.minOf{it.pose.cx-it.pose.width/2})-pad).toInt().coerceAtLeast(0)
  val top=(minOf(cy-d,images.minOf{it.pose.cy-it.pose.height/2})-pad).toInt().coerceAtLeast(0)
  val right=(maxOf(cx+d,images.maxOf{it.pose.cx+it.pose.width/2})+pad).toInt().coerceAtMost(resources.displayMetrics.widthPixels)
  val bottom=(maxOf(cy+d,images.maxOf{it.pose.cy+it.pose.height/2})+pad).toInt().coerceAtMost(resources.displayMetrics.heightPixels)
  val lp=params(right-left,bottom-top,left,top).apply{
   MotionRate.request(this,root?.display?:wm.defaultDisplay)
   flags=(flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE) and WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH.inv()
  }
  var t=0f
  val rate=MotionRate()
  val layer=object:View(this@IslandOverlayService){
   private val paint=android.graphics.Paint(3)
   private val dst=android.graphics.RectF()
   override fun onDraw(canvas:android.graphics.Canvas){
    if(entering && t>=1f)return
    rate.draw(display)
    canvas.save()
    canvas.translate(-left.toFloat(),-top.toFloat())
    for(image in images){
     val frame=IslandMotion.presence(image.pose,cx,cy,d,t,entering,bounce)
     val p=frame.pose
     dst.set(p.cx-p.width/2,p.cy-p.height/2,p.cx+p.width/2,p.cy+p.height/2)
     paint.alpha=(255*frame.alpha).toInt().coerceIn(0,255)
     drawMotion(canvas,image,dst,paint)
    }
    canvas.restore()
   }
  }
  // The transient surface accepts no touches. A new event can cancel it immediately.
  val added=runCatching{wm.addView(layer,lp)}.isSuccess
  if(!entering)removeViews()
  if(!added){if(entering)reveal();if(stopRequested)stopSelf();return}
  motionLayer=layer
  exiting=!entering
  islandAnimator=android.animation.ValueAnimator.ofFloat(0f,1f).apply{
   duration=prefs.getInt("motionDuration",400).coerceIn(200,600)*4L/5
   interpolator=android.view.animation.LinearInterpolator()
   addUpdateListener{t=it.animatedValue as Float;if(entering)blurProgress(t);layer.invalidate()}
   addListener(object:android.animation.AnimatorListenerAdapter(){
    override fun onAnimationEnd(a:android.animation.Animator){
     if(motionLayer!==layer)return
     islandAnimator=null
     rate.finish()
     if(entering)reveal()
     removeMotionLayer()
     exiting=false
     if(stopRequested)stopSelf() else if(pendingRender){pendingRender=false;handler.post{render()}}
    }
   })
   layer.postOnAnimation{if(motionLayer===layer)start()}
  }
 }
 private fun collapseIsland(){
  automatic.collapse(expanded)
  expanded=null
  render()
 }
 private fun handleCall(key:String,call:ActivityHint,role:String){
  if(expanded!=key || events[key]?.hint!=call)return
  if(key=="testCall"){events.remove(key);collapseIsland();return}
  val id=key.removePrefix("notice:")
  if(role=="shade"){
   collapseIsland()
   val shown=runCatching{IslandTouchService.instance?.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS)==true}.getOrDefault(false)
   if(shown)return
   Toast.makeText(this,local("通知欄を下ろしてLINEの着信を確認してください","Swipe down for the LINE call"),Toast.LENGTH_SHORT).show()
   return
  }
  val sent=key!="system-ring" && IslandNotificationListener.callAction(id,call.posted,role)
  if(!sent){
   val opened=(role!="open" && IslandNotificationListener.callAction(id,call.posted,"open")) ||
    ((key=="system-ring" || call.dialer) && runCatching{
     getSystemService(android.telecom.TelecomManager::class.java).showInCallScreen(false)
    }.isSuccess)
   val launched= !opened && call.kind=="line" && runCatching{
    val launch=checkNotNull(packageManager.getLaunchIntentForPackage(ActivityHints.LINE))
    startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
   }.isSuccess
   if(!opened && !launched)Toast.makeText(this,local("着信画面を開けませんでした","Could not open call screen"),Toast.LENGTH_SHORT).show()
   else if(role in call.buttons)Toast.makeText(this,local("操作を送れませんでした。着信画面で確認してください","Action failed. Check the call screen."),Toast.LENGTH_SHORT).show()
  }
  collapseIsland()
 }
 private fun reconcilePhone(){
  val fallback="system-ring"
  val real=events.entries.firstOrNull{it.key!=fallback && it.value.hint?.dialer==true && it.value.hint?.ringing==true}
  if(!phoneRinging||real!=null||!prefs.getBoolean("dialer_alerts",true)||!prefs.getBoolean("call",true)){
   events.remove(fallback)
   return
  }
  val hint=ActivityHint("call",local("電話","Phone"),local("着信中","Incoming call"),"","call",call=true,ringing=true)
  events[fallback]=Event("call",hint.title,hint.detail,hint)
 }
 private fun render(){
  if(stopRequested)return
  hidden.retain(events.mapTo(mutableSetOf()){displayId(it.key,it.value)})
  val blocked=when{
   !Settings.canDrawOverlays(this)->"Overlay permission"
   resources.configuration.orientation==Configuration.ORIENTATION_LANDSCAPE->"Landscape"
   !getSystemService(PowerManager::class.java).isInteractive->"Screen off"
   getSystemService(KeyguardManager::class.java).isKeyguardLocked->"Locked"
   else->null
  }
  if(blocked!=null){SignalReport.display=blocked;expanded=null;removeViews();return}
  if(root?.swiping==true){pendingRender=true;return}
  reconcilePhone()
  if(expanded!="ears" && events["ears"]?.detail=="Offline")events.remove("ears")
  if(expanded!="lamp" && !deviceControls.lit && !expiry.containsKey("lamp")){
   events.remove("lamp");if(manualMain=="lamp")manualMain=null
  }
  val activeEvents=events.entries.filter{hidden.visible(displayId(it.key,it.value)) && enabled(it.value) && !(it.key=="ears" && events["bt"]?.title==it.value.title)}
  val modeOnly=activeEvents.any{it.key=="mode"} && activeEvents.none{it.key=="bt"||it.value.kind=="call"||it.value.hint?.call==true||it.value.kind=="alarm"}
  val all=activeEvents.filter{(it.key=="mode")==modeOnly}.sortedBy{rank(it.key,it.value)}
  val incoming=all.firstOrNull{it.value.hint?.ringing==true && !(phoneActive&&it.value.hint?.dialer==true)}?.key
   ?:all.firstOrNull{(it.value.kind=="call"||it.value.hint?.call==true) &&
     calls.hold(it.key,it.value.hint?.dialer==true,phoneActive)}?.key
  if(incoming!=null){secondaryDragging=false;dragging=false}
  if(secondaryDragging||dragging){pendingRender=true;return}
  if(!modeOnly)expanded=automatic.select(expanded,incoming,all.any{it.key=="bt"},all.map{it.key}.toSet())
  if(!modeOnly && all.none{it.key==manualMain})manualMain=null
  val preferred=all.firstOrNull{it.key==manualMain}
  val ordered=(if(preferred!=null&&all.firstOrNull()?.value?.kind!="call"&&all.firstOrNull()?.value?.hint?.call!=true)listOf(preferred)+all.filter{it.key!=preferred.key}else all)
  // Only a rendering fallback. Never give standby a priority or secondary tile.
  if(expanded!=null || standbyApps(prefs,true).none{it!=null})clearShortcuts()
  val temporaryShortcuts=shortcutWindow.active(SystemClock.uptimeMillis())
  val standby=temporaryShortcuts || (ordered.isEmpty() && prefs.getBoolean("always_island",false))
  val visible=if(standby){
   expanded=null
   linkedMapOf("standby" to Event("standby","","")).entries.toList()
  }else if(ordered.size>2&&ordered.first().key!="ears"&&ordered.first().value.kind!="call"&&ordered.none{it.key=="bt"}&&ordered.any{it.key=="ears"})
   listOf(ordered.first(),ordered.first{it.key=="ears"}) else ordered.take(2)
  if(visible.isEmpty()){expanded=null;exitIsland();return}
  if(exiting)removeViews()
  val width=resources.displayMetrics.widthPixels;val h=dp(prefs.getInt("height",43).coerceIn(26,60));val requestedW=dp(prefs.getInt("width",151).coerceIn(76,240));val gap=dp(prefs.getInt("gap",6).coerceIn(2,16));val top=dp(prefs.getInt("top",0).coerceIn(0,80))
  val mode=prefs.getString("camera_layout",null)?:if(prefs.getBoolean("auto",true))"auto" else "center"
  val detected=if(Build.VERSION.SDK_INT>=30)wm.currentWindowMetrics.windowInsets.displayCutout?.boundingRects?.filter{it.top<h && it.left<width*3/4}?.minByOrNull{it.top} else null
  val cut=detected?.takeIf{mode=="auto" || (mode=="left" && it.centerX()<width/4)}
  cameraBottom=cut?.bottom?:h
  val clearance=maxOf(dp(12),(cut?.width()?:dp(20))/2+dp(3));val iconSize=(h*.50f).toInt();val waveWidth=(h*.65f).toInt();val minW=2*(clearance+maxOf(iconSize,waveWidth,if(visible.first().value.kind in setOf("timer","stopwatch","navigation","quickshare","download"))dp(48) else 0)+dp(4));val batteryWidth=if(visible.first().value.kind=="charging") kotlin.math.ceil(label(visible.first().value.detail).paint.measureText(visible.first().value.detail).toDouble()).toInt()+dp(8) else 0
  val edge=(h*.27f).toInt().coerceIn(dp(8),dp(16))
  // Measure at the largest auto-size and reserve the outer inset before placing the label.
  val earLevel=visible.first().takeIf{it.key=="ears"}?.value?.battery
  val earWidth=if(earLevel!=null){
   val sample=label("100%",12f)
   val textPx=maxOf(sample.paint.measureText("100%"),sample.paint.measureText("$earLevel%"))
   maxOf(iconSize,kotlin.math.ceil(textPx.toDouble()).toInt()+dp(2))
  }else 0
  val batteryMin=if(earLevel!=null)2*(clearance+earWidth+edge)
   else 2*(clearance+maxOf(iconSize,batteryWidth)+dp(4))
  val anchor=IslandMotion.anchor(mode,cut?.centerX(),width,h,if(visible.size==2)h+gap else 0,clearance,dp(5),dp(27))
  cameraX=anchor.cx
  val leftLayout=anchor.left
  val w=if(leftLayout)maxOf(requestedW,anchor.icon+iconSize+dp(22)+maxOf(dp(48),batteryWidth,waveWidth,earWidth)).coerceAtMost(anchor.limit) else (maxOf(requestedW,minW,batteryMin,if(modeOnly)2*(clearance+dp(60)) else 0)).coerceAtMost(if(visible.size==2)(2*minOf(cameraX,width-cameraX-h-gap)).coerceAtLeast(dp(76)) else (2*minOf(cameraX,width-cameraX)).coerceAtLeast(dp(76)))
  val key=expanded?.takeIf{k->all.any{it.key==k}};if(!modeOnly)expanded=key;val main=visible.first();val e=all.firstOrNull{it.key==key}?.value?:main.value
  tileOrder.retainAll(all.map{it.key}.toSet());all.forEach{if(it.key !in tileOrder)tileOrder.add(it.key)}
  val shortcuts=if(standby)standbyApps(prefs,temporaryShortcuts) else emptyList()
  val signature=listOf((if(key!=null)all else visible).map{it.key to it.value},key,w,h,gap,top,cameraX,cameraBottom,controller?.playbackState?.state,trackId(),controller?.metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION),artwork()?.generationId,prefs.getInt("waveScale",95),prefs.getInt("waveSpeed",220),prefs.getBoolean("dynamic_music",false),prefs.getBoolean("compact_detached",false),prefs.getBoolean("round_sub_icons",false),tileOrder.toList(),shortcuts,temporaryShortcuts);if(signature==lastSignature&&root?.isAttachedToWindow==true)return
  if(key!=lastSignature?.getOrNull(1)&&(incoming!=null||key=="bt"||(key!=null&&e.hint?.call==true))&&(islandAnimator?.isRunning==true||motionLayer!=null)){
   islandAnimator?.removeAllListeners();islandAnimator?.cancel();islandAnimator=null
   removeMotionLayer()
   pendingRender=false
  }
  // An outside tap retraces the current frame, without finishing the open first.
  // Never leave an empty snapshot covering the live controls.
  if((standby || lastContent.firstOrNull()?.startsWith("standby|")==true) && motionLayer!=null){
   islandAnimator?.removeAllListeners();islandAnimator?.cancel();islandAnimator=null
   removeMotionLayer();pendingRender=false;root?.alpha=1f
  }
  if(key==null && !reversingOpen && opening?.isRunning==true && opening===islandAnimator){
   reversingOpen=true
   opening?.reverse()
   return
  }
  if(islandAnimator?.isRunning==true||motionLayer!=null){pendingRender=true;return}
  val oldKey=lastSignature?.getOrNull(1)
  // Ignore progress, elapsed time, artwork loading and battery percentage updates.
  fun identity(id:String,item:Event)=id+"|"+item.kind+"|"+when(item.kind){
   "ringer","torch"->item.deviceIcon.orEmpty()
   "navigation"->item.hint?.glyph.orEmpty()
   "stopwatch","timer"->""
   "alarm"->item.hint?.buttons.orEmpty().joinToString()
   "music"->trackId()
   in ChatPolicy.byKind,"line","discord","instagram","bluetooth"->item.hint?.posted?.toString()?:item.detail
   else->""
  }
  val contentIds=if(key!=null)listOf(identity(key,e)) else visible.map{identity(it.key,it.value)}
  val canAnimate=root?.isAttachedToWindow==true && android.animation.ValueAnimator.areAnimatorsEnabled()
  val wasTemporary=lastSignature?.lastOrNull()==true
  val shortcutMotion=canAnimate && prefs.getBoolean("motion_swap",true) && wasTemporary!=temporaryShortcuts
  val swap=canAnimate && prefs.getBoolean("motion_swap",true) && IslandMotion.shouldSwitch(lastContent,contentIds,oldKey as? String,key)
  val unchanged=contentIds.indices.filter{contentIds[it]==lastContent.getOrNull(it)}.toSet()
  val urgent=incoming!=null||key=="bt"||(key!=null&&e.hint?.call==true)
  val entering=((!urgent&&root==null)||(key=="bt"&&oldKey!="bt")) && android.animation.ValueAnimator.areAnimatorsEnabled()
  val liveSwap=key!=null && oldKey!=null
  val standbyChange=IslandMotion.standbyBoundary(lastContent,contentIds)
  val transition=!standbyChange && !urgent && ((swap && !liveSwap) || (canAnimate && lastSignature!=null && ((oldKey==null)!=(key==null))))
  val from=if(transition)listOfNotNull(snapshot(root),snapshot(secondary)) else emptyList()
  val ready=transition&&from.size==listOfNotNull(root,secondary).size
  val motionCameraY=(cut?.centerY()?.toFloat()?: (top+h/2f));exitY=motionCameraY
  islandAnimator?.cancel();islandAnimator=null;handler.removeCallbacks(progressTick);seekView=null;elapsedView=null;totalView=null;dragging=false
  if(ready && !swap){
   outgoingWindows=listOfNotNull(root,secondary)
   root=null
   secondary=null
  }
  val panel=root?:object:SwipePanel(this@IslandOverlayService){
   override fun dispatchTouchEvent(ev:MotionEvent):Boolean{
    if(ev.actionMasked==MotionEvent.ACTION_OUTSIDE && this===root && expanded!=null){
     collapseIsland()
     return true
    }
    if(ev.actionMasked==MotionEvent.ACTION_DOWN)tilt.press(ev.x,ev.y)
    return super.dispatchTouchEvent(ev)
   }
  }.apply{orientation=LinearLayout.VERTICAL;gravity=Gravity.CENTER;isClickable=true;setOnTouchListener{_,ev->if(ev.action==MotionEvent.ACTION_OUTSIDE&&expanded!=null){collapseIsland();true}else if(expanded==null&&ev.action==MotionEvent.ACTION_DOWN){true}else if(expanded==null&&ev.action==MotionEvent.ACTION_UP){performClick();true}else false}}.also{root=it}
  handler.removeCallbacks(timerTick);timerLabel=null;timerLabels.clear();panel.removeAllViews();panel.background=bg(50);panel.clipToOutline=false;panel.setPadding(0,0,0,0);panel.setOnClickListener{if(expanded==null){expanded=main.key;render()}}
  val x=if(leftLayout)anchor.x else (cameraX-w/2).coerceIn(0,(width-w).coerceAtLeast(0))
  var layout=params(w,h,x,top)
  val glassTiles=mutableListOf<View>()
  var blurHeight=0
  var blurCorner=0f
  if(key==null){tilt.bind(null)}
  if(key!=null){
   fun expandedLabel(value:String,size:Float=12f,prose:Boolean=false)=label(IslandFonts.expanded(value,prose),size)
   val frame=IslandMotion.expandedFrame(width,dp(10),screenRadius())
   if(key=="lamp")expiry.remove("lamp")?.let{handler.removeCallbacks(it)}
   val ringing=key==incoming || e.hint?.ringing==true
   val chat=ChatPolicy.isChat(e.kind)&&e.hint?.call!=true&&!ringing
   if(chat && key!=oldKey && e.hint?.temporary==true)
    temporary(key,e,maxOf(8000L,prefs.getInt("boost_seconds",3)*1000L))
   val managing=key=="ears" || (key=="bt" && e.deviceIcon in setOf("earbuds","solid_buds","headphones"))
   val stateOnly=e.hint==null || key=="system-ring"||key=="testCall"
   val clock=e.kind in setOf("alarm","timer","stopwatch")
   val dynamic=e.kind=="music"&&prefs.getBoolean("dynamic_music",false)
   val music=e.kind=="music"
   val timed=e.kind=="timer"||e.kind=="stopwatch"
   val hasControls=timerActions[key]?.isNotEmpty()==true
   val clockHeight=if(hasControls)116 else 66
   val contentCenter=if(leftLayout)width/2 else cameraX
   val detached=if(music && !dynamic && prefs.getBoolean("compact_detached",false))
    IslandMotion.detachedFrame(width,contentCenter,top+h,maxOf(cameraBottom,detected?.bottom?:0),resources.displayMetrics.density)
   else null
   val pw=detached?.width?:frame.width
   val left=detached?.left?:frame.gap
   // A cutout may start at y=0. Reserve clearance inside the player, keeping the shared outer gap.
   val y=detached?.top?:if(leftLayout&&!music)maxOf(top+h,cameraBottom)+dp(6) else frame.gap
   val safeTop=maxOf(dp(10),cameraBottom-y+dp(4))
   val player=IslandMotion.player(pw,resources.displayMetrics.density,resources.configuration.fontScale,safeTop,leftLayout,dynamic,detached!=null)
   val inset=if(music)player.top else dp(10)
   layout=params(pw,if(music)player.height else dp(if(key=="lamp")132 else if(chat)116 else if(managing)126 else if(ringing)126 else if(timed)clockHeight else if(clock)138 else if(e.kind=="charging")134 else 92),left,y)
   panel.setPadding(dp(10),inset,dp(10),dp(10))
   val glassHeight=layout.height
   val capRadius=IslandMotion.radius(layout.height.toFloat(),detached!=null,dp(20).toFloat(),frame.radius)
   blurHeight=glassHeight
   blurCorner=capRadius
   val materialImage=GlassOptics.reflection(prefs.getBoolean("glass",false),
    prefs.getBoolean("glass_album",true) && all.any{it.value.kind=="music"},
    {GlassSource.album(artwork())},{GlassSource.selected(this)})
   val shade=if(detached!=null || (leftLayout&&!music))null else {
    val hole=cut?:if(Build.VERSION.SDK_INT>=30)wm.currentWindowMetrics.windowInsets.displayCutout?.boundingRects?.firstOrNull{it.top==0} else null
    val bottom=hole?.bottom?: (top+h/2+dp(11))
    val (start,fade)=GlassOptics.cameraBand(glassHeight.toFloat(),(bottom-layout.y).toFloat(),resources.displayMetrics.density)
    CameraShade(start,fade)
   }
   fun surface():GradientDrawable=if(prefs.getBoolean("glass",false))GlassSurface(capRadius,resources.displayMetrics.density,
    prefs.getInt("glass_alpha_classic",GlassOptics.transparency),art=materialImage,cameraShade=shade,blur=prefs.getInt("glass_blur",GlassOptics.blur)) else GradientDrawable().apply{setColor(Color.BLACK);cornerRadius=capRadius}
   val sidePad=when{music->player.side;clock->dp(32);else->dp(20)}
   panel.background=surface()
   panel.clipToOutline=true
   panel.setPadding(sidePad,inset,sidePad,dp(10))
   // Artwork and text sit inside the curved ends, clear of the camera.
   val row=LinearLayout(this).apply{gravity=Gravity.CENTER_VERTICAL}
   if(music){
    val radius=if(dynamic)dp(10).toFloat() else IslandMotion.artworkCorner(capRadius,sidePad,player.art)
    val art=RoundedArtwork(this,radius).apply{
     setImageBitmap(artwork())
     scaleType=ImageView.ScaleType.CENTER_CROP
     background=GradientDrawable().apply{setColor(Color.BLACK);cornerRadius=radius}
     layoutParams=LinearLayout.LayoutParams(player.art,player.art)
    }
    art.contentDescription=local("再生アプリを開く","Open player")
    art.setOnClickListener{launchPlayer()}
    if(artwork()==null){
     val icon=controller?.packageName?.let{runCatching{packageManager.getApplicationIcon(it)}.getOrNull()}
     art.setImageDrawable(icon)
     art.scaleType=ImageView.ScaleType.CENTER_INSIDE
    }
    row.addView(art)
   }else if(e.kind=="charging")row.addView(glyph("charging",56),LinearLayout.LayoutParams(dp(64),dp(64))) else row.addView(glyph(e.hint?.glyph?:e.kind),LinearLayout.LayoutParams(dp(40),dp(40)))
   val displayTitle=e.title
   val text=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(dp(10),0,0,0);if(e.kind=="charging"){gravity=Gravity.CENTER_VERTICAL;addView(expandedLabel(e.detail,36f).apply{gravity=Gravity.START or Gravity.CENTER_VERTICAL;includeFontPadding=false;typeface=IslandFonts.dot()})}else{addView(expandedLabel(displayTitle,if(music)15f else 16f,prose=music).apply{gravity=Gravity.START;includeFontPadding=false});addView(expandedLabel(e.detail,12f,prose=music).apply{if(e.hint!=null)maxLines=2;gravity=Gravity.START;includeFontPadding=false;setTextColor(0xffbbbbbb.toInt())})}};row.addView(text,LinearLayout.LayoutParams(0,if(music)player.row else -2,1f));panel.addView(row,LinearLayout.LayoutParams(-1,if(music)player.row else -2))
   if(chat){
    row.removeAllViews()
    row.gravity=Gravity.CENTER_VERTICAL
    val topClear=(safeTop-dp(10)).coerceIn(0,dp(38))
    row.setPadding(0,topClear,0,0)
    row.layoutParams=LinearLayout.LayoutParams(-1,-1)
    val appSize=minOf(dp(46),pw/7)
    val avatarSize=(appSize*.78f).toInt()
    row.addView(chatImage(e,false),LinearLayout.LayoutParams(appSize,appSize))
    if(ChatPolicy.showsAvatar(e.kind))row.addView(chatImage(e,true),LinearLayout.LayoutParams(avatarSize,avatarSize).apply{leftMargin=dp(10)})
    val message=IslandNotificationListener.preview(key.removePrefix("notice:"),e.kind)?:e.detail
    val copy=expandedLabel(message,15f,prose=true).apply{
     maxLines=3;gravity=Gravity.START or Gravity.CENTER_VERTICAL
     includeFontPadding=false
     setAutoSizeTextTypeUniformWithConfiguration(12,16,1,android.util.TypedValue.COMPLEX_UNIT_SP)
    }
    row.addView(copy,LinearLayout.LayoutParams(0,-1,1f).apply{leftMargin=dp(14);rightMargin=dp(5)})
    row.contentDescription=e.title+" · "+message
    row.setOnClickListener{openNotificationApp(key,e)}
    panel.setOnClickListener{row.performClick()}
   }else if(ringing||e.kind=="bluetooth"){
    row.removeAllViews()
    row.gravity=Gravity.CENTER_VERTICAL
    val device=e.kind=="bluetooth"
    val icon=when{
     device->glyph(e.deviceIcon?:"bluetooth",if(e.deviceIcon=="bluetooth")26 else if(e.deviceIcon in setOf("earbuds","solid_buds"))46 else 42)
     ChatPolicy.isChat(e.kind)->chatImage(e,false)
     else->glyph("call",26)
    }
    val leftW=(contentCenter-layout.x-sidePad-clearance-dp(5)).coerceAtLeast(dp(36))
    val box=FrameLayout(this)
    val size=dp(if(device)48 else 32)
    box.addView(icon,FrameLayout.LayoutParams(size,size,Gravity.CENTER))
    row.addView(box,LinearLayout.LayoutParams(leftW,dp(50)))
    val info=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;gravity=Gravity.CENTER_VERTICAL}
    val detail=if(!device)e.detail else if(e.detail=="Offline")local("未接続","Disconnected") else local("接続済み","Connected")+(e.battery?.let{" · $it%"}?:"")
    info.addView(expandedLabel(e.title,16f).apply{gravity=Gravity.START or Gravity.CENTER_VERTICAL;setAutoSizeTextTypeUniformWithConfiguration(10,16,1,android.util.TypedValue.COMPLEX_UNIT_SP)},LinearLayout.LayoutParams(-1,dp(23)))
    info.addView(expandedLabel(detail,12f).apply{gravity=Gravity.START or Gravity.CENTER_VERTICAL;setTextColor(0xffbababa.toInt());setAutoSizeTextTypeUniformWithConfiguration(9,12,1,android.util.TypedValue.COMPLEX_UNIT_SP)},LinearLayout.LayoutParams(-1,dp(20)))
    row.addView(info,LinearLayout.LayoutParams(0,dp(50),1f).apply{leftMargin=2*clearance+dp(10);rightMargin=dp(10)})
   }else if(e.kind=="charging"){
    // Centre both elements on the same baseline, equidistant from the cutout.
    row.removeAllViews()
    row.gravity=Gravity.CENTER
    val cell=((pw-2*sidePad)/2-clearance-dp(5)).coerceAtLeast(1)
    val iconBox=FrameLayout(this)
    iconBox.addView(glyph("charging",46),FrameLayout.LayoutParams(dp(50),dp(50),Gravity.CENTER))
    val amount=expandedLabel(e.detail,30f).apply{
     includeFontPadding=false
     gravity=Gravity.CENTER
     typeface=IslandFonts.dot()
     setAutoSizeTextTypeUniformWithConfiguration(14,31,1,android.util.TypedValue.COMPLEX_UNIT_SP)
    }
    row.addView(iconBox,LinearLayout.LayoutParams(cell,dp(56)))
    row.addView(amount,LinearLayout.LayoutParams(cell,dp(56)).apply{leftMargin=2*(clearance+dp(5))})
    row.layoutParams=LinearLayout.LayoutParams(-1,dp(56))
    panel.addView(ChargePanel(this,local("ja","en")=="ja"){chargeIntent},LinearLayout.LayoutParams(-1,dp(58)))
   }else if(timed){
    // Single row: clock and title to the left, a stable-width counter to the right.
    row.removeAllViews()
    row.gravity=Gravity.CENTER_VERTICAL
    row.addView(glyph(e.kind,22),LinearLayout.LayoutParams(dp(28),dp(32)))
    val leftSpace=(contentCenter-layout.x-clearance-dp(44)).coerceAtLeast(dp(32))
    val caption=LinearLayout(this).apply{
     orientation=LinearLayout.VERTICAL
     gravity=Gravity.CENTER_VERTICAL
     setPadding(dp(5),0,0,0)
     addView(expandedLabel(e.title,12f).apply{gravity=Gravity.START;setAutoSizeTextTypeUniformWithConfiguration(8,13,1,android.util.TypedValue.COMPLEX_UNIT_SP)},LinearLayout.LayoutParams(-1,dp(18)))
     addView(expandedLabel(e.detail,10f).apply{gravity=Gravity.START;setTextColor(0xffaaaaaa.toInt())},LinearLayout.LayoutParams(-1,dp(16)))
    }
    row.addView(caption,LinearLayout.LayoutParams(leftSpace,dp(42)))
    timerLabel=expandedLabel(timerText(key),25f).apply{
     gravity=Gravity.END or Gravity.CENTER_VERTICAL
     typeface=IslandFonts.dot()
     includeFontPadding=false
     setAutoSizeTextTypeUniformWithConfiguration(11,26,1,android.util.TypedValue.COMPLEX_UNIT_SP)
    }
    row.addView(timerLabel,LinearLayout.LayoutParams(0,dp(44),1f).apply{leftMargin=2*clearance+dp(8);rightMargin=dp(6)})
    timerRefresh(key)
   }else if(e.kind!="music"){
    // Keep the title clear of the hole without pushing the icon and row down.
    val iconWidth=dp(40)
    val iconMargin=minOf(dp(16),pw/20)
    (row.getChildAt(0).layoutParams as LinearLayout.LayoutParams).leftMargin=iconMargin
    val gap=(contentCenter+clearance+dp(4)-layout.x-sidePad-dp(10)-iconWidth-iconMargin).coerceAtLeast(0)
    val heading=text.getChildAt(0) as TextView
    heading.setPadding(gap,0,0,0)
    heading.setAutoSizeTextTypeUniformWithConfiguration(10,if(e.kind=="charging")34 else 16,1,android.util.TypedValue.COMPLEX_UNIT_SP)
    if(text.childCount>1)text.getChildAt(1).setPadding(gap,dp(2),dp(4),0)
   }
   fun actionButton(title:String,click:()->Unit)=expandedLabel(title,14f).apply{
    background=GradientDrawable().apply{cornerRadius=dp(22).toFloat();setColor(0x36ffffff)}
    setOnClickListener{click()}
   }
   if(managing){
    val choices=earList()
    if(key=="ears" && choices.size>1){
     val pos=choices.indexOf(e.title)
     val next=expandedLabel("${pos+1}/${choices.size}  ›",12f)
     row.addView(next,LinearLayout.LayoutParams(dp(44),dp(44)))
     row.setOnClickListener{earName=choices[(pos+1)%choices.size];updateEars();render()}
    }
    val buttons=LinearLayout(this)
    buttons.addView(actionButton("Bluetooth"){deviceControls.bluetooth()},LinearLayout.LayoutParams(-1,-1))
    panel.addView(buttons,LinearLayout.LayoutParams(-1,dp(42)).apply{topMargin=dp(6)})
   }else if(e.kind=="bluetooth")row.setOnClickListener{deviceControls.output()}
   if(key=="lamp"){
    panel.removeAllViews()
    val maxLight=deviceControls.maximum()
    val on=deviceControls.lit
    fun setLevel(n:Int):Boolean{
     val ok=deviceControls.change(n)
     if(!ok)Toast.makeText(this,local("ライトを操作できません","Light unavailable"),Toast.LENGTH_SHORT).show()
     return ok
    }
    val header=LinearLayout(this).apply{gravity=Gravity.CENTER_VERTICAL}
    val caption=expandedLabel(if(on)"ON" else "OFF",15f)
    val cell=((pw-2*sidePad)/2-clearance-dp(4)).coerceAtLeast(1)
    header.addView(expandedLabel(local("ライト","Light"),15f),LinearLayout.LayoutParams(cell,-1))
    header.addView(caption,LinearLayout.LayoutParams(cell,-1).apply{leftMargin=2*(clearance+dp(4))})
    panel.addView(header,LinearLayout.LayoutParams(-1,dp(38)))
    if(maxLight>0){
     val strip=LinearLayout(this).apply{gravity=Gravity.CENTER_VERTICAL}
     val toggle=glyph("beam_handle",40).apply{
      alpha=if(on)1f else .7f
      contentDescription=if(on)local("消灯","Turn off") else local("点灯","Turn on")
      setOnClickListener{setLevel(if(on)0 else deviceControls.level.coerceIn(1,maxLight))}
     }
     strip.addView(toggle,LinearLayout.LayoutParams(dp(48),dp(48)))
     val beam=BeamSlider(this)
     beam.max=(maxLight-1).coerceAtLeast(1)
     beam.progress=if(!on)0 else if(maxLight==1)1 else deviceControls.level-1
     beam.isEnabled=on
     beam.contentDescription=local("明るさ","Brightness")
     if(maxLight>1){
      fun showLevel(level:Int){caption.text=IslandFonts.expanded(if(on)"ON  $level / $maxLight" else "OFF")}
      showLevel(deviceControls.level)
      beam.setOnSeekBarChangeListener(object:SeekBar.OnSeekBarChangeListener{
       override fun onStartTrackingTouch(v:SeekBar){v.parent?.requestDisallowInterceptTouchEvent(true);secondaryDragging=true}
       override fun onProgressChanged(v:SeekBar,n:Int,user:Boolean){if(user&&deviceControls.lit&&setLevel(n+1))showLevel(n+1)}
       override fun onStopTrackingTouch(v:SeekBar){secondaryDragging=false;if(pendingRender){pendingRender=false;handler.post{render()}}}
      })
     }else{
      beam.contentDescription=toggle.contentDescription
      beam.setOnTouchListener{_,ev->if(ev.actionMasked==MotionEvent.ACTION_UP)toggle.performClick();true}
     }
     strip.addView(beam,LinearLayout.LayoutParams(0,dp(62),1f))
     panel.addView(strip,LinearLayout.LayoutParams(-1,dp(68)))
    }else if(!deviceControls.allowed){
     panel.addView(actionButton(local("ライトの権限を許可","Allow camera access")){deviceControls.permission()},LinearLayout.LayoutParams(-1,dp(48)))
    }else panel.addView(expandedLabel(local("ライトを利用できません","Light unavailable")),LinearLayout.LayoutParams(-1,dp(48)))
   }
   if(e.kind=="download"){
    val value=e.hint?.compact?.removeSuffix("%")?.toIntOrNull()
    val bar=ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal).apply{
     isIndeterminate=value==null
     max=100;progress=value?:0
     progressTintList=android.content.res.ColorStateList.valueOf(Color.WHITE)
     indeterminateTintList=progressTintList
    }
    panel.addView(bar,LinearLayout.LayoutParams(-1,dp(8)))
   }
   if(e.hint!=null&&!stateOnly&&!chat){
    row.minimumHeight=dp(if(ringing)52 else if(timed)46 else 64)
    row.contentDescription=e.title+" · "+e.detail
    row.setOnClickListener{
     if(IslandNotificationListener.openNotice(key.removePrefix("notice:"))){expanded=null;render()}
     else Toast.makeText(this,if(java.util.Locale.getDefault().language=="ja")"通知を開けません" else "Cannot open notification",Toast.LENGTH_SHORT).show()
    }
   }
   if(ringing && e.hint!=null){
    val call=checkNotNull(e.hint)
    row.setOnClickListener{handleCall(key,call,"open")}
    row.layoutParams=LinearLayout.LayoutParams(-1,dp(52))
    val bar=LinearLayout(this).apply{gravity=Gravity.CENTER;layoutDirection=View.LAYOUT_DIRECTION_LTR}
    val controls=if(call.kind=="line")LiveEvents.lineControls(call.buttons) else LiveEvents.callControls(call.buttons)
    for(button in controls){
     val answer=button.role=="answer"
     val openLine=button.role=="open"
     val shade=openLine && IslandTouchService.instance!=null
     val name=if(shade)local("通知欄を開く","Notifications") else if(openLine)local("LINEを開く","Open LINE") else if(answer)local("応答","Answer") else local("拒否","Decline")
     val direct=button.direct || key=="testCall"
     val control=expandedLabel(if(direct)name else "$name ↗",15f).apply{
      contentDescription=if(direct || openLine)name else local("通話画面を開いて$name","Open call screen to $name")
      setAutoSizeTextTypeUniformWithConfiguration(11,15,1,android.util.TypedValue.COMPLEX_UNIT_SP)
      includeFontPadding=false
      val pill=GradientDrawable().apply{
       setColor(if(openLine)0xff343438.toInt() else if(answer)0xff128345.toInt() else 0xffd62d39.toInt())
       cornerRadius=dp(24).toFloat()
      }
      background=android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x44ffffff),pill,null)
      setOnClickListener{handleCall(key,call,if(shade)"shade" else button.role)}
     }
     bar.addView(control,LinearLayout.LayoutParams(0,dp(48),1f).apply{leftMargin=dp(5);rightMargin=dp(5)})
    }
    panel.addView(bar,LinearLayout.LayoutParams(-1,dp(52)).apply{leftMargin=dp(20);rightMargin=dp(20)})
   }
   if(clock){
    val buttons=LinearLayout(this).apply{gravity=Gravity.CENTER}
    timerActions[key].orEmpty().take(3).forEachIndexed{index,action->
     val title=action.title.toString()
     buttons.addView(expandedLabel(title,13f).apply{
      setAutoSizeTextTypeUniformWithConfiguration(9,14,1,android.util.TypedValue.COMPLEX_UNIT_SP)
      val primary=listOf("pause","resume","再開","一時停止","続行","start","開始").any{title.contains(it,true)}
      if(primary)setTextColor(Color.BLACK)
      background=android.graphics.drawable.GradientDrawable().apply{setColor(if(primary)Color.WHITE else 0xff282828.toInt());cornerRadius=dp(22).toFloat()}
      setOnClickListener{
       val current=timerActions[key]?.getOrNull(index)
       if(current?.title?.toString()==title)runCatching{current.actionIntent.send()}
      }
     },LinearLayout.LayoutParams(0,dp(44),1f).apply{setMargins(dp(3),0,dp(3),0)})
    }
    if(buttons.childCount>0)panel.addView(buttons,LinearLayout.LayoutParams(-1,dp(50)))
   }
   if(e.kind=="music"){
    val musicBody=if(dynamic)panel else text
    val title=text.getChildAt(0) as TextView
    val artist=text.getChildAt(1) as TextView
    text.setPadding(dp(if(dynamic)12 else 10),0,if(dynamic || detached!=null)0 else dp(6),0)
    text.removeAllViews()
    val body=FrameLayout(this)
    text.addView(body,LinearLayout.LayoutParams(-1,-1))
    fun place(v:View,y:Int,height:Int,start:Int=0,end:Int=0){
     body.addView(v,FrameLayout.LayoutParams(-1,height,Gravity.TOP or Gravity.LEFT).apply{
      topMargin=y;leftMargin=start;rightMargin=end
     })
    }
    val meter=dp(32)
    val reserve=if(detached!=null)dp(44) else meter+dp(7)
    fun line(v:TextView,at:Int,span:Int,size:Float){
     v.gravity=Gravity.START or Gravity.CENTER_VERTICAL
     v.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,minOf(size*resources.displayMetrics.scaledDensity,if(detached!=null)player.row*(if(v===title).193f else .158f) else span*(if(dynamic).80f else .86f)))
     v.maxLines=1
     v.ellipsize=android.text.TextUtils.TruncateAt.END
     place(v,at,span,if(detached!=null)dp(7) else 0,reserve)
    }
    if(detached!=null){
     line(title,0,player.title,17f)
     line(artist,(player.row*.355f-player.artist/2f+.5f).toInt(),player.artist,13.8f)
    }else{
    line(title,player.labelTop,player.title,if(dynamic)17f else 14f)
    line(artist,player.labelTop+player.title,player.artist,if(dynamic)14f else 12f)
    }
    body.addView(wave(true),FrameLayout.LayoutParams(meter,if(detached!=null)dp(30) else meter,Gravity.TOP or Gravity.RIGHT).apply{
     if(!dynamic)rightMargin=dp(4)
     topMargin=if(detached!=null)dp(3) else player.labelTop+(player.title+player.artist-meter)/2
    })
    val duration=controller?.metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION)?:0L;val state=controller?.playbackState;val position=MusicRemote.display(this,controller,position());val seekTrack=MusicRemote.trackKey(controller);val seek=SeekBar(this).apply{setPadding(dp(7),0,dp(7),0);max=1000;progress=if(duration>0)(position*1000/duration).toInt().coerceIn(0,1000)else 0;isEnabled=duration>0 && SeekBridge.canSeek(controller);if(prefs.getBoolean("glass",false)){progressBackgroundTintList=null;progressTintList=null;secondaryProgressTintList=null};progressDrawable=roundedTrack();thumb=null;thumbOffset=0;splitTrack=false};MusicRemote.bind(seek,{active->
     dragging=active
     if(!active && pendingRender)handler.post{pendingRender=false;render()}
    },{p->elapsedView?.text=timeText(duration*p/1000)},{p->if(MusicRemote.trackKey(controller)==seekTrack)MusicRemote.seek(this,controller,p) else MusicRemote.note("TRACK_CHANGED")})
    seekView=seek
    if(!dynamic && detached==null)seek.setPadding(0,0,0,0)
    val glassTimes=prefs.getBoolean("glass",false)
    val timeWidth=dp(if(duration>=3600000L)66 else if(duration>=600000L)50 else 42)
    fun timeLabel(value:String,edge:Int)=expandedLabel(value,13f).apply{
     gravity=if(dynamic) Gravity.CENTER else edge or Gravity.CENTER_VERTICAL
     includeFontPadding=false
     typeface=IslandFonts.dot()
     setTextColor(if(detached!=null)0xffbbbbbb.toInt() else Color.WHITE)
     if(glassTimes){
      val density=resources.displayMetrics.density
      setShadowLayer(1.2f*density,0f,.4f*density,0x99000000.toInt())
     }
     setAutoSizeTextTypeUniformWithConfiguration(8,if(detached!=null)12 else 13,1,android.util.TypedValue.COMPLEX_UNIT_DIP)
    }
    elapsedView=timeLabel(timeText(position),Gravity.START)
    totalView=timeLabel(if(duration>0)timeText(duration) else "--:--",Gravity.END)
    if(dynamic){
     val seekRow=LinearLayout(this).apply{gravity=Gravity.CENTER_VERTICAL}
     val timeCell=minOf(timeWidth,(pw-2*sidePad)/4)
     seekRow.addView(elapsedView,LinearLayout.LayoutParams(timeCell,dp(20)))
     seekRow.addView(seek,LinearLayout.LayoutParams(0,dp(30),1f))
     seekRow.addView(totalView,LinearLayout.LayoutParams(timeCell,dp(20)))
     musicBody.addView(seekRow,LinearLayout.LayoutParams(-1,dp(40)))
    };handler.post(progressTick)
    val controls=LinearLayout(this).apply{gravity=Gravity.CENTER};listOf("|◀" to {skip(false)},(if(state?.state==PlaybackState.STATE_PLAYING)"Ⅱ" else "▶") to {MusicRemote.button(this,controller,0)},"▶|" to {skip(true)}).forEach{(symbol,action)->controls.addView(mediaButton(symbol,!dynamic && detached==null).apply{MusicRemote.feedback(this);setOnClickListener{action()}},LinearLayout.LayoutParams(0,-1,1f))}
    if(dynamic)musicBody.addView(controls,LinearLayout.LayoutParams(-1,player.buttons))
    else {
     val seekTop=if(detached!=null)(player.row*.578f-player.seek/2f).toInt() else player.row-player.buttons-player.seek
     val room=pw-2*sidePad-player.art-text.paddingLeft-text.paddingRight
     val controlInset=minOf((room*(if(detached!=null).114f else .08f)).toInt(),((room-dp(if(detached!=null)126 else 132))/2).coerceAtLeast(0))
     place(seek,seekTop,player.seek)
     place(controls,player.row-player.buttons,player.buttons,controlInset,controlInset)
     val timeTop=if(detached!=null)(player.row*.747f-player.time/2f).toInt() else seekTop+player.seek+dp(2)
     val labelWidth=minOf(timeWidth,controlInset+(room-2*controlInset)/6-dp(if(detached!=null)13 else 11))
     val timeInset=if(detached!=null)dp(7) else 0
     elapsedView?.let{place(it,timeTop,player.time,timeInset,room-labelWidth)}
     totalView?.let{place(it,timeTop,player.time,room-labelWidth,timeInset)}
    }

   }
   if(all.size>1&&!ringing){
    val primaryHeight=layout.height
    val content=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL}
    val primary=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;gravity=Gravity.CENTER;background=surface();clipToOutline=true;setPadding(sidePad,inset,sidePad,dp(10))}
    while(panel.childCount>0){val child=panel.getChildAt(0);val lp=child.layoutParams;panel.removeViewAt(0);primary.addView(child,lp)}
    if(chat)primary.setOnClickListener{row.performClick()}
    content.addView(primary,LinearLayout.LayoutParams(-1,primaryHeight))
    val rounded=!prefs.getBoolean("round_sub_icons",false);val tileGap=if(detached!=null)dp(8) else frame.gap;val tileSize=(layout.width-3*tileGap)/4
    val tileRadius=IslandMotion.tileCorner(capRadius,tileSize,rounded)
    tileOrder.retainAll(all.map{it.key}.toSet());all.forEach{if(it.key !in tileOrder)tileOrder.add(it.key)}
    val others=all.filter{it.key!=key}.sortedBy{tileOrder.indexOf(it.key)}
    for(group in others.chunked(4)){val line=LinearLayout(this).apply{gravity=Gravity.CENTER};for((index,entry) in group.withIndex()){val item=entry.value;val tile=if(item.kind=="music"&&artwork()!=null)albumIcon(tileSize,tileRadius,5) else FrameLayout(this).apply{
      background=GradientDrawable().apply{setColor(Color.BLACK);cornerRadius=tileRadius}
      clipToOutline=true
      if(ChatPolicy.isChat(item.kind))addView(chatImage(item,false),FrameLayout.LayoutParams(tileSize*3/5,tileSize*3/5,Gravity.CENTER))
      else addView(glyph(item.deviceIcon?:item.hint?.glyph?:item.kind,32),FrameLayout.LayoutParams(-1,-1))}
     if(prefs.getBoolean("glass",false)){
      tile.background=GlassSurface(tileRadius,resources.displayMetrics.density,prefs.getInt("glass_alpha_classic",GlassOptics.transparency),tile=true,art=materialImage,blur=prefs.getInt("glass_blur",GlassOptics.blur))
      tile.clipToOutline=true
      glassTiles.add(tile)
     }
     tile.contentDescription=item.title;tile.setOnClickListener{expanded=entry.key;manualMain=entry.key;render()};var downX=0f;var moving=false;var fromIndex=index
     tile.setOnTouchListener{view,ev->when(ev.actionMasked){
      MotionEvent.ACTION_DOWN->{downX=ev.rawX;moving=false;fromIndex=index;secondaryDragging=true;true}
      MotionEvent.ACTION_MOVE->{val dx=ev.rawX-downX;if(!moving&&kotlin.math.abs(dx)>ViewConfiguration.get(this).scaledTouchSlop){moving=true;secondaryDragging=true;line.parent?.requestDisallowInterceptTouchEvent(true)};if(moving){view.translationX=dx;view.translationZ=dp(4).toFloat();val dest=(fromIndex+kotlin.math.round(dx/(tileSize+tileGap)).toInt()).coerceIn(0,group.lastIndex);for(j in 0 until line.childCount){if(j!=fromIndex){val offset=if(dest>fromIndex&&j in (fromIndex+1)..dest) -(tileSize+tileGap) else if(dest<fromIndex&&j in dest until fromIndex) tileSize+tileGap else 0;line.getChildAt(j).animate().translationX(offset.toFloat()).setDuration(100).start()}}};true}
      MotionEvent.ACTION_UP,MotionEvent.ACTION_CANCEL->{
       val released=ev.actionMasked==MotionEvent.ACTION_UP
       val wasMoving=moving;moving=false
       if(wasMoving&&released){val dest=(fromIndex+kotlin.math.round((ev.rawX-downX)/(tileSize+tileGap)).toInt()).coerceIn(0,group.lastIndex);val reordered=group.map{it.key}.toMutableList();if(fromIndex in reordered.indices){reordered.add(dest,reordered.removeAt(fromIndex));val slots=tileOrder.indices.filter{tileOrder[it] in reordered};if(slots.size==reordered.size)slots.forEachIndexed{i,slot->tileOrder[slot]=reordered[i]}}}
       for(j in 0 until line.childCount){line.getChildAt(j).apply{animate().cancel();translationX=0f;translationZ=0f}}
       line.parent?.requestDisallowInterceptTouchEvent(false)
       secondaryDragging=false
       // Never remove the touch target from its parent during touch dispatch.
       handler.post{if(view.isAttachedToWindow&&released&&!wasMoving){view.performClick()}else{pendingRender=false;render()}}
       true
      };else->true}}

     line.addView(tile,LinearLayout.LayoutParams(tileSize,tileSize).apply{if(index>0)leftMargin=tileGap})};content.addView(line,LinearLayout.LayoutParams(-1,tileSize).apply{topMargin=tileGap})}
    panel.background=null;panel.clipToOutline=false;panel.setPadding(0,0,0,0)
    val scroll=object:ScrollView(this@IslandOverlayService){
     private var blank=false
     private var x0=0f;private var y0=0f
     override fun dispatchTouchEvent(event:MotionEvent):Boolean{
      when(event.actionMasked){
       MotionEvent.ACTION_DOWN->{
        x0=event.x;y0=event.y
        val y=y0+scrollY
        blank=y>=primaryHeight && (1 until content.childCount).none{index->
         val line=content.getChildAt(index) as ViewGroup
         (0 until line.childCount).any{i->
          val tile=line.getChildAt(i)
          val r=(tile.background as? GradientDrawable)?.cornerRadius?:0f
          IslandMotion.insideTile(x0-line.x-tile.x,y-line.y-tile.y,tile.width.toFloat(),r)
         }
        }
       }
       MotionEvent.ACTION_MOVE->if(kotlin.math.hypot(event.x-x0,event.y-y0)>ViewConfiguration.get(context).scaledTouchSlop)blank=false
       MotionEvent.ACTION_CANCEL->blank=false
       MotionEvent.ACTION_UP->if(blank){
        blank=false
        val cancel=MotionEvent.obtain(event);cancel.action=MotionEvent.ACTION_CANCEL
        super.dispatchTouchEvent(cancel);cancel.recycle()
        secondaryDragging=false;expanded=null;post{render()};return true
       }
      }
      return super.dispatchTouchEvent(event)
     }
    }.apply{isFillViewport=false;addView(content)};panel.addView(scroll,LinearLayout.LayoutParams(-1,-1));layout.height=(primaryHeight+(tileSize+tileGap)*((others.size+3)/4)).coerceAtMost((resources.displayMetrics.heightPixels-layout.y-dp(32)).coerceAtLeast(dp(100)))
   }
   if(prefs.getBoolean("glass",false)){
    fun contrast(v:View){
     if(v is TextView && v.currentTextColor!=Color.BLACK)
      v.setShadowLayer(dp(3).toFloat(),0f,dp(1).toFloat(),0xeb000000.toInt())
     if(v is ViewGroup)for(i in 0 until v.childCount)contrast(v.getChildAt(i))
    }
    contrast(panel)
    val scroll=panel.getChildAt(0) as? ScrollView
    val container=scroll?.getChildAt(0) as? LinearLayout
    val face=(container?.getChildAt(0) as? LinearLayout)?:panel
    tilt.bind(face)
    seekView?.let{(face.background as? GlassSurface)?.bindTrack(face,it)}
   }
   else {tilt.bind(null)}
  }else if(!standby){
   val frame=FrameLayout(this);val left=if(leftLayout)anchor.icon+iconSize else (cameraX-x-clearance).coerceIn(0,w);val rightStart=if(leftLayout)left+dp(6) else (cameraX-x+clearance).coerceIn(0,w);val available=(w-rightStart).coerceAtLeast(1)
   val isChat=ChatPolicy.isChat(e.kind)
   val chatSize=minOf(iconSize,left,available).coerceAtLeast(1)
   val earInset=minOf(edge,available-1)
   val rightWidth=if(earLevel!=null)minOf(earWidth,available-earInset)
    else if(e.kind=="torch")minOf(available,dp(35)) else if(isChat)chatSize else if(e.kind=="music")waveWidth else if(e.kind in setOf("timer","stopwatch"))minOf(available,dp(48)) else if(e.kind in setOf("alarm","unlock","bluetooth") && main.key!="ears")iconSize else if(e.hint!=null)minOf(available,dp(48)) else if(e.kind=="charging")minOf(available,batteryWidth) else minOf(available,dp(48));val leftSize=if(isChat)chatSize else iconSize
   val leftPad=if(leftLayout)anchor.icon else minOf(edge,(left-leftSize).coerceAtLeast(0))
   val rightPad=if(earLevel!=null)minOf(edge,available-rightWidth) else if(e.kind=="torch")((available-rightWidth)/2).coerceAtLeast(0) else minOf(edge,(available-rightWidth).coerceAtLeast(0))
   val icon=if(isChat)chatImage(e,false) else if(e.kind=="music"&&artwork()!=null)artView(iconSize)else glyph(e.deviceIcon?:e.hint?.glyph?:e.kind,relativeScale=if(e.deviceIcon in setOf("earbuds","solid_buds"))1f else if(e.kind=="bluetooth")0.75f else 1f);frame.addView(icon,FrameLayout.LayoutParams(leftSize,leftSize,Gravity.LEFT or Gravity.CENTER_VERTICAL).apply{leftMargin=leftPad})
   if(android.animation.ValueAnimator.areAnimatorsEnabled() && prefs.getBoolean("motion_swap",true) && contentIds.first()!=lastContent.firstOrNull()){
    val frames=when(e.kind){
     "navigation"->when(e.hint?.glyph){
      "nav_left"->android.animation.ObjectAnimator.ofFloat(icon,"translationX",dp(4).toFloat(),-dp(2).toFloat(),0f)
      "nav_right"->android.animation.ObjectAnimator.ofFloat(icon,"translationX",-dp(4).toFloat(),dp(2).toFloat(),0f)
      else->android.animation.ObjectAnimator.ofFloat(icon,"translationY",dp(3).toFloat(),-dp(2).toFloat(),0f)
     }
     "ringer","torch"->when(e.deviceIcon){
      "vibrate"->android.animation.ObjectAnimator.ofFloat(icon,"translationX",0f,-dp(2).toFloat(),dp(2).toFloat(),-dp(2).toFloat(),dp(1).toFloat(),0f)
      "ring"->android.animation.ObjectAnimator.ofFloat(icon,"rotation",0f,-19f,16f,-10f,5f,0f)
      "silent"->android.animation.ObjectAnimator.ofFloat(icon,"rotation",-24f,4f,0f)
      "light_on"->android.animation.ObjectAnimator.ofFloat(icon,"alpha",.35f,1f,.78f,1f)
      else->android.animation.ObjectAnimator.ofFloat(icon,"translationY",-dp(4).toFloat(),dp(1).toFloat(),0f)
     }
     "timer"->android.animation.ObjectAnimator.ofFloat(icon,"rotation",-180f,0f)
     "alarm"->android.animation.ObjectAnimator.ofFloat(icon,"rotation",0f,14f,-14f,10f,-10f,0f)
     "stopwatch"->android.animation.ObjectAnimator.ofFloat(icon,"rotation",-35f,8f,0f)
     else->null
    }
    frames?.apply{duration=380;startDelay=if(modeOnly && (ready||entering))prefs.getInt("motionDuration",400)*4L/5 else if(ready)260L else 0L;start()}
   }
   if(!isChat || ChatPolicy.showsAvatar(e.kind)){
   val right=when(e.kind){"bluetooth"->if(main.key=="ears"&&e.battery!=null)label("${e.battery}%",10f) else glyph("check",relativeScale=.75f);"alarm"->glyph("bell");"charging"->label(e.detail).apply{ellipsize=null};"timer","stopwatch"->label(timerText(main.key),11f).also{timerLabel=it;timerRefresh(main.key)};"music"->wave();"unlock"->glyph("check");"navigation","quickshare","download"->label(e.hint?.compact.orEmpty(),11f).apply{setAutoSizeTextTypeUniformWithConfiguration(8,12,1,android.util.TypedValue.COMPLEX_UNIT_SP)}
    "line","discord","instagram",in ChatPolicy.byKind->chatImage(e,true)
    else->label(e.detail)}
   if(right is TextView){
    right.gravity=if(earLevel!=null || e.kind=="torch")Gravity.CENTER else Gravity.RIGHT or Gravity.CENTER_VERTICAL
    right.setAutoSizeTextTypeUniformWithConfiguration(8,12,1,android.util.TypedValue.COMPLEX_UNIT_SP)
   }
   frame.addView(right,FrameLayout.LayoutParams(rightWidth,if(isChat)chatSize else h,Gravity.RIGHT or Gravity.CENTER_VERTICAL).apply{rightMargin=rightPad})
   }
   panel.addView(frame,LinearLayout.LayoutParams(-1,-1))
   if(shortcutMotion && wasTemporary){
    frame.alpha=.2f
    frame.scaleX=.86f;frame.scaleY=.86f
    frame.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(170L)
     .setInterpolator(android.view.animation.DecelerateInterpolator()).start()
   }else if(standbyChange && swap){
    frame.alpha=.25f
    frame.animate().alpha(1f).setDuration(160L).start()
   }
  }
  panel.face=null
  panel.dismiss=null
  if(key!=null){
   val scroll=panel.getChildAt(0) as? ScrollView
   val primary=(scroll?.getChildAt(0) as? ViewGroup)?.getChildAt(0)?:panel
   val id=displayId(key,e)
   panel.onSlide={fraction->if(root===panel)nativeBlur.progress((1f-fraction*5f).coerceAtLeast(0f))}
   panel.onRest={if(root===panel && pendingRender){pendingRender=false;render()}}
   panel.face=primary
   panel.dismiss={if(root===panel)dismissExpanded(key,id)}
  }
  panel.cancelLongPress()
  panel.setOnLongClickListener(null)
  panel.isLongClickable=false
  panel.contentDescription=null
  if(standby){
   panel.setOnClickListener(null)
   panel.isClickable=false
   panel.setOnTouchListener(null)
   val canHold=!temporaryShortcuts && shortcuts.none{it!=null} && standbyApps(prefs,true).any{it!=null}
   panel.contentDescription=if(canHold)local("長押しでショートカット","Hold for shortcuts") else local("長押しでDot Islandの設定を開く","Hold to open Dot Island settings")
   panel.setOnLongClickListener { view ->
    if(view===root && canHold)showShortcuts(view)
    else if(view===root && !exiting && !stopRequested && (temporaryShortcuts || prefs.getBoolean("always_island",false))){
     runCatching {
      startActivity(Intent(this,MainActivity::class.java).apply {
       addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
       action="open_design"
      })
     }.isSuccess
    }else false
   }
   if(shortcuts.any{it!=null}){
    val strip=FrameLayout(this)
    val slots=IslandMotion.slots(w,cameraX-x,clearance,leftLayout)
    shortcuts.forEachIndexed { i,pkg->
     if(pkg!=null && slots[i].width>0){
      strip.addStandbyApp(pkg,slots[i].start,slots[i].width,iconSize,launch={
       if(strip.parent===root && !exiting && !stopRequested &&
          !getSystemService(KeyguardManager::class.java).isKeyguardLocked &&
          (if(temporaryShortcuts)shortcutWindow.active(SystemClock.uptimeMillis()) else prefs.getBoolean("always_island",false)) &&
          standbyApps(prefs,temporaryShortcuts)[i]==pkg){
        shortcutWindow.launch(temporaryShortcuts){
         val intent=checkNotNull(packageManager.getLaunchIntentForPackage(pkg))
         startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED))
        }.onSuccess{
         if(temporaryShortcuts){
          handler.removeCallbacks(endShortcuts)
          render()
         }
        }.onFailure{Toast.makeText(this,local("アプリを開けません","Cannot open app"),Toast.LENGTH_SHORT).show()}
       }
      },design={panel.performLongClick()})
     }
    }
    panel.addView(strip,LinearLayout.LayoutParams(-1,-1))
    if(shortcutMotion && temporaryShortcuts){
     val ms=(prefs.getInt("motionDuration",400)*.75f).toLong().coerceIn(180L,380L)
     val spring=prefs.getInt("bounce",20).coerceIn(0,20)/20f
     for(index in 0 until strip.childCount){
      val button=strip.getChildAt(index)
      val start=(button.layoutParams as FrameLayout.LayoutParams).leftMargin
      val leftSlot=start==slots[0].start
      val offset=slots[if(leftSlot)0 else 1].shortcutOffset(iconSize,leftSlot)
      // Animate only drawing so both tap targets stay in their final positions.
      val overshoot=android.view.animation.OvershootInterpolator(1.65f*spring)
      val center=android.view.animation.Animation.RELATIVE_TO_SELF
      button.startAnimation(android.view.animation.AnimationSet(false).apply{
       addAnimation(android.view.animation.TranslateAnimation(offset,0f,0f,0f).apply{
        duration=ms;interpolator=overshoot
       })
       addAnimation(android.view.animation.ScaleAnimation(.4f,1f,.4f,1f,center,.5f,center,.5f).apply{
        duration=ms;interpolator=overshoot
       })
       addAnimation(android.view.animation.AlphaAnimation(.12f,1f).apply{duration=ms/2})
      })
     }
    }
   }
  }else{
  var mainDown=0f;var mainMoving=false
  if(modeOnly)panel.setOnClickListener{events.remove("mode");render()}
  panel.setOnTouchListener{v,ev->if(key==null && compactHold(v,ev))true else if(modeOnly){if(ev.actionMasked==MotionEvent.ACTION_UP)panel.performClick();true}else when(ev.actionMasked){
   MotionEvent.ACTION_OUTSIDE->{if(expanded!=null){collapseIsland();true}else false}
   MotionEvent.ACTION_DOWN->{if(key==null){careTouch=true;mainDown=ev.rawX;mainMoving=false;true}else false}
   MotionEvent.ACTION_MOVE->{if(key==null&&visible.size==2){val dx=ev.rawX-mainDown;if(dx>ViewConfiguration.get(this).scaledTouchSlop){mainMoving=true;secondaryDragging=true};if(mainMoving){secondary?.translationX=-dx.coerceIn(0f,(h+gap).toFloat());panel.translationX=0f};true}else key==null}
   MotionEvent.ACTION_UP,MotionEvent.ACTION_CANCEL->{if(key==null){careTouch=false;secondaryDragging=false;secondary?.translationX=0f;if(mainMoving){if(ev.actionMasked==MotionEvent.ACTION_UP&&ev.rawX-mainDown>h/2f)manualMain=visible[1].key;lastSignature=null;render()}else if(ev.actionMasked==MotionEvent.ACTION_UP){
    panel.performClick()
   };true}else false};else->false}}
  }
  panel.translationX=0f;panel.translationY=0f;panel.scaleX=1f;panel.scaleY=1f;panel.alpha=if(ready||entering)0f else 1f
  if(Build.VERSION.SDK_INT>=31 && prefs.getBoolean("glass",false) && prefs.getInt("glass_blur",GlassOptics.blur)>0){
   val before=nativeBlur.attached

   val power=prefs.getInt("glass_blur",GlassOptics.blur)

   val owner=IslandTouchService.instance?:this
   nativeBlur.update(owner,layout,blurHeight,blurCorner,power,ready||entering)
   val more=tileBlur.bind(IslandTouchService.instance?:this,panel,glassTiles,layout,prefs.getInt("glass_blur",GlassOptics.blur),ready||entering)
   if(((!before && nativeBlur.attached)||more) && panel.isAttachedToWindow)runCatching{wm.removeViewImmediate(panel)}
  }else {nativeBlur.close();tileBlur.close()}
  try{if(panel.isAttachedToWindow)wm.updateViewLayout(panel,layout)else wm.addView(panel,layout);tileBlur.listen();lastSignature=signature;lastContent=contentIds
   // Expanded changes stay on the existing surface: no bitmap capture,
   // forced layout, transient WindowManager window or global animation lock.
   if(urgent){
    SignalReport.display=if(key=="bt")"Bluetooth · expanded" else "Call · expanded"
   }
   if(!entering && !ready && liveSwap && swap && oldKey!=key){
    val scroll=panel.getChildAt(0) as? ScrollView
    val content=scroll?.getChildAt(0) as? LinearLayout
    val primary=(content?.getChildAt(0) as? LinearLayout)?:panel
    val ms=(prefs.getInt("motionDuration",400)*.36f).toLong().coerceIn(100L,180L)
    fun incoming(child:View,offset:Float){
     child.alpha=.40f
     child.translationY=offset
     child.animate().alpha(1f).translationY(0f).setDuration(ms)
      .setInterpolator(android.view.animation.DecelerateInterpolator(1.6f)).start()
    }
    for(i in 0 until primary.childCount)incoming(primary.getChildAt(i),dp(5).toFloat())
    if(content!=null)for(i in 1 until content.childCount)incoming(content.getChildAt(i),-dp(3).toFloat())
   }
  }catch(err:Exception){tileBlur.close();nativeBlur.close();SignalReport.display=err.javaClass.simpleName;lastSignature=null}

  if(key==null&&visible.size==2){val sub=visible[1];val v=secondary?:FrameLayout(this).apply{background=bg(50)}.also{secondary=it};if(v is FrameLayout){v.removeAllViews();v.addView(if(ChatPolicy.isChat(sub.value.kind))chatImage(sub.value,false).apply{setPadding(dp(5),dp(5),dp(5),dp(5))} else if(sub.value.kind=="charging")label(sub.value.detail,(h/resources.displayMetrics.density*.30f).coerceIn(9f,16f)).apply{setTypeface(null,android.graphics.Typeface.BOLD)} else if(sub.value.kind=="music"&&artwork()!=null)albumIcon(h,h/2f,3) else if(sub.value.kind in setOf("timer","stopwatch"))label(timerText(sub.key),10f).apply{setAutoSizeTextTypeUniformWithConfiguration(7,11,1,android.util.TypedValue.COMPLEX_UNIT_SP)}.also{timerLabel=it;timerRefresh(sub.key)} else glyph(sub.value.deviceIcon?:sub.value.hint?.glyph?:sub.value.kind,relativeScale=if(sub.value.deviceIcon in setOf("earbuds","solid_buds"))1f else if(sub.value.kind=="bluetooth")0.75f else 1f),FrameLayout.LayoutParams(-1,-1));v.setOnClickListener{expanded=sub.key;render()};var start=0f;var moved=false;var origin=0;v.setOnTouchListener{view,ev->val lp=view.layoutParams as? WindowManager.LayoutParams;if(compactHold(view,ev))true else when(ev.actionMasked){MotionEvent.ACTION_DOWN->{careTouch=true;start=ev.rawX;origin=lp?.x?:0;moved=false;true};MotionEvent.ACTION_MOVE->{if(kotlin.math.abs(ev.rawX-start)>ViewConfiguration.get(this).scaledTouchSlop){moved=true;secondaryDragging=true};if(moved&&lp!=null){lp.x=(origin+(ev.rawX-start).toInt()).coerceIn(cameraX-h/2,width-h);runCatching{wm.updateViewLayout(view,lp)}};true};MotionEvent.ACTION_UP,MotionEvent.ACTION_CANCEL->{careTouch=false;secondaryDragging=false;if(moved){if(ev.actionMasked==MotionEvent.ACTION_UP&&lp!=null&&lp.x+h/2<=x+w-dp(8)){manualMain=sub.key;lp.x=origin;runCatching{wm.updateViewLayout(view,lp)};lastSignature=null;render()}else{if(lp!=null){lp.x=origin;runCatching{wm.updateViewLayout(view,lp)}};lastSignature=null;render()}}else if(ev.actionMasked==MotionEvent.ACTION_UP)view.performClick();true};else->true}}};val sp=params(h,h,(x+w+gap).coerceAtMost(width-h),top);v.alpha=if(ready||entering)0f else 1f;v.translationX=0f;v.translationY=0f;v.scaleX=1f;v.scaleY=1f;runCatching{if(v.isAttachedToWindow)wm.updateViewLayout(v,sp)else wm.addView(v,sp)}}else{secondary?.let{runCatching{wm.removeView(it)}};secondary=null}
  careX=0;careY=0
  handler.removeCallbacks(standbyProbe)
  if(standby)handler.postDelayed(standbyProbe,1800)
  if(key!=null || standby)careTouch=false
  if(key!=null||!prefs.getBoolean("screen_care",true))careStep=0L
  // Keep the nearest icon edge outside the camera clearance on either side.
  val contentWidth=when(e.kind){
   "standby"->0
   "music"->waveWidth
   "charging"->maxOf(batteryWidth,iconSize)
   "bluetooth"->maxOf(earWidth,iconSize)
   "timer","stopwatch","navigation","quickshare","download"->dp(48)
   in ChatPolicy.byKind,"line","discord","instagram","unlock","alarm"->iconSize
   else->maxOf(iconSize,dp(48))
  }
  val roomBesideCamera=minOf(cameraX-x,x+w-cameraX)-clearance
  marginX=if(leftLayout)0 else minOf(dp(ScreenCare.rangeDp),(roomBesideCamera-contentWidth-(h*.27f).toInt().coerceIn(dp(8),dp(16))).coerceAtLeast(0))
  marginY=if(cut!=null)minOf(cut.top-top-1,top+h-cut.bottom-1,dp(ScreenCare.rangeDp)).coerceAtLeast(0) else minOf(top,dp(ScreenCare.rangeDp))
  if(key==null && prefs.getBoolean("screen_care",true)){
   applyCare()
   if(!careScheduled){careScheduled=true;handler.postDelayed(careTick,ScreenCare.interval)}
  }else{handler.removeCallbacks(careTick);careScheduled=false}
  if(entering)animatePresence(true) else if(ready)startCameraMotion(from,listOfNotNull(snapshot(panel,true,key!=null),snapshot(secondary,true)),cameraX.toFloat(),motionCameraY,swap,key==null,unchanged)
 }
 override fun onConfigurationChanged(newConfig:Configuration){super.onConfigurationChanged(newConfig);render()}
 override fun onDestroy(){soundArtwork.close();EarLevels.clear();modes.close();signals.close();onHint=null;chatIcons.close();onMusicAccess=null;MusicRemote.island(null);running=false;handler.removeCallbacksAndMessages(null);controller?.unregisterCallback(callback);runCatching{media.removeOnActiveSessionsChangedListener(sessions)};if(registered)runCatching{unregisterReceiver(receiver)};removeViews();super.onDestroy()}
 override fun onBind(intent:Intent?):IBinder?=null
}
