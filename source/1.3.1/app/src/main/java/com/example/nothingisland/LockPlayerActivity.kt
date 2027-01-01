package com.example.nothingisland

import android.app.*
import android.content.*
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.*
import android.view.*
import android.widget.*

/** User-opened player above keyguard; never dismisses or replaces keyguard. */
class LockPlayerActivity : Activity() {
 private val handler=Handler(Looper.getMainLooper())
 private var controller:MediaController?=null
 private lateinit var art:ImageView
 private lateinit var backdrop:ImageView
 private var lastTrack:String?=null
 private val prefs by lazy { getSharedPreferences("island",MODE_PRIVATE) }
 private lateinit var title:TextView
 private lateinit var artist:TextView
 private lateinit var elapsed:TextView
 private lateinit var total:TextView
 private lateinit var clock:TextView
 private lateinit var seek:SeekBar
 private lateinit var play:View
 private val preview get()=INTERNAL_DIAGNOSTICS && intent.getBooleanExtra("preview",false)
 private var samplePlaying=true
 private var samplePosition=84000L
 private var sampleIndex=0
 private var touching=false
 override fun dispatchTouchEvent(event:MotionEvent):Boolean{
  touching=event.actionMasked!=MotionEvent.ACTION_UP && event.actionMasked!=MotionEvent.ACTION_CANCEL
  return super.dispatchTouchEvent(event)
 }
 private var dragging=false
 private var dragTrack:Any?=null
 private var registered=false
 private val soundArtwork by lazy{SoundArtwork(this){}}
 private var lastArt:android.graphics.Bitmap?=null
 private val white get()=prefs.getString("lock_background","black")=="white"
 private val ink get()=if(white)Color.BLACK else Color.WHITE
 private val paper get()=if(white)Color.WHITE else Color.BLACK
 private fun dp(n:Int)=(n*resources.displayMetrics.density).toInt()
 private fun text(s:String,size:Float)=TextView(this).apply{text=s;textSize=size;setTextColor(ink);gravity=Gravity.CENTER}
 private fun time(ms:Long):String {val s=ms.coerceAtLeast(0)/1000;return "%d:%02d".format(s/60,s%60)}
 private val receiver=object:BroadcastReceiver(){override fun onReceive(c:Context?,i:Intent?){finish()}}
 private val tick=object:Runnable{override fun run(){
  if(!preview && !getSharedPreferences("island",MODE_PRIVATE).getBoolean("lock_player",false)){finish();return}
  val manager=getSystemService(MediaSessionManager::class.java)
  val sessions=runCatching{manager.getActiveSessions(ComponentName(this@LockPlayerActivity,IslandNotificationListener::class.java))}.getOrDefault(emptyList())
  controller=MusicRemote.pick(MusicRemote.sessions(this@LockPlayerActivity,sessions).filter{prefs.getBoolean(ChatPolicy.mediaKey(it.packageName),true)},controller)
  val c=controller;val m=MusicRemote.metadata(c);val st=c?.playbackState
  if(m==null||st==null||st.state==PlaybackState.STATE_STOPPED||st.state==PlaybackState.STATE_NONE){if(preview){controller=null;showSample();handler.postDelayed(this,500)}else finish();return}
  title.text=m.getString(MediaMetadata.METADATA_KEY_TITLE)?:"Music";artist.text=m.getString(MediaMetadata.METADATA_KEY_ARTIST)?:""
  val bitmap=m.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)?:m.getBitmap(MediaMetadata.METADATA_KEY_ART)?:m.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)?:soundArtwork.get(c,m)
  val track=listOf(c?.sessionToken,m.getString(MediaMetadata.METADATA_KEY_MEDIA_ID),title.text,artist.text).joinToString("|")
  if(track!=lastTrack || (bitmap!=null && lastArt?.generationId!=bitmap.generationId)){art.setImageBitmap(bitmap);lastArt=bitmap;lastTrack=track; if(prefs.getBoolean("lock_blur",false)){backdrop.animate().cancel();backdrop.setImageBitmap(bitmap);backdrop.alpha=0f;backdrop.animate().alpha(1f).setDuration(300).start()}}
  val playing=st.state==PlaybackState.STATE_PLAYING;play.tag=if(playing)"Ⅱ" else "▶";play.contentDescription=if(playing)"Pause" else "Play";play.invalidate()
  val duration=m.getLong(MediaMetadata.METADATA_KEY_DURATION);val rawPosition=(st.position+if(playing&&st.lastPositionUpdateTime>0)((SystemClock.elapsedRealtime()-st.lastPositionUpdateTime).coerceAtLeast(0)*st.playbackSpeed).toLong() else 0L).coerceAtLeast(0)
  if(!dragging){val pos=MusicRemote.display(this@LockPlayerActivity,c,rawPosition);seek.progress=if(duration>0)(pos.coerceAtMost(duration)*1000/duration).toInt() else 0;elapsed.text=time(if(duration>0)pos.coerceAtMost(duration) else pos)}
  total.text=if(duration>0)time(duration) else "--:--";seek.isEnabled=duration>0 && SeekBridge.canSeek(c);seek.alpha=if(seek.isEnabled)1f else .52f
  clock.text=android.text.format.DateFormat.getTimeFormat(this@LockPlayerActivity).format(java.util.Date())
  handler.postDelayed(this,500)
 }}
 override fun onCreate(savedInstanceState:Bundle?){super.onCreate(savedInstanceState)
  if(!preview && !getSharedPreferences("island",MODE_PRIVATE).getBoolean("lock_player",false)){finish();return}
  if(!preview){if(Build.VERSION.SDK_INT>=27)setShowWhenLocked(true) else window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED)}
  window.statusBarColor=paper;window.navigationBarColor=paper;window.decorView.systemUiVisibility=if(white) View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR else 0
  val frame=FrameLayout(this).apply{setBackgroundColor(paper)}
  backdrop=ImageView(this).apply{scaleType=ImageView.ScaleType.CENTER_CROP; if(Build.VERSION.SDK_INT>=31 && prefs.getBoolean("lock_blur",false)){val r=dp(prefs.getInt("lock_blur_radius",40)).toFloat();setRenderEffect(android.graphics.RenderEffect.createBlurEffect(r,r,android.graphics.Shader.TileMode.CLAMP))}}
  if(Build.VERSION.SDK_INT>=31 && prefs.getBoolean("lock_blur",false)){frame.addView(backdrop,FrameLayout.LayoutParams(-1,-1));frame.addView(View(this).apply{setBackgroundColor(Color.argb(255-prefs.getInt("lock_brightness",55)*255/100,0,0,0))},FrameLayout.LayoutParams(-1,-1))}
  val scroll=ScrollView(this).apply{setBackgroundColor(Color.TRANSPARENT);isFillViewport=true}
  val col=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;gravity=Gravity.CENTER_HORIZONTAL;setPadding(dp(24),dp(prefs.getInt("lock_offset",140)),dp(24),dp(32))};scroll.addView(col);frame.addView(scroll,FrameLayout.LayoutParams(-1,-1));setContentView(frame)
  if(!preview && prefs.getBoolean("screen_care",true)){
   var step=0L
   handler.postDelayed(object:Runnable{
    override fun run(){
     if(!touching&&!dragging&&col.isShown&&hasWindowFocus()){
      step++
      val (x,y)=ScreenCare.offset(step,dp(ScreenCare.rangeDp),minOf(dp(ScreenCare.rangeDp),col.paddingTop,col.paddingBottom))
      col.translationX=x.toFloat();col.translationY=y.toFloat()
     }
     handler.postDelayed(this,ScreenCare.interval)
    }
   },ScreenCare.interval)
  }
  fun add(v:View,h:Int=-2){col.addView(v,LinearLayout.LayoutParams(-1,if(h<0)h else dp(h)).apply{bottomMargin=dp(10)})}
  val close=TextView(this).apply{gravity=Gravity.CENTER;textSize=36f;setTextColor(ink);text="×";contentDescription="Close player";roundFeedback(this);setOnClickListener{finish()}}
  clock=text("",42f).apply{typeface=IslandFonts.dot()};add(clock);add(text(java.text.DateFormat.getDateInstance(java.text.DateFormat.FULL).format(java.util.Date()),14f).apply{typeface=IslandFonts.type()})
  art=RoundedArtwork(this,dp(16).toFloat()).apply{scaleType=ImageView.ScaleType.CENTER_CROP;background=GradientDrawable().apply{setColor(0xff222222.toInt());cornerRadius=dp(16).toFloat()};clipToOutline=true};val size=minOf(resources.displayMetrics.widthPixels-dp(48),dp(320)).coerceAtLeast(dp(80));col.addView(art,LinearLayout.LayoutParams(size,size).apply{bottomMargin=dp(20)})
  title=text("",22f).apply{gravity=Gravity.START;typeface=IslandFonts.type()};artist=text("",15f).apply{gravity=Gravity.START;typeface=IslandFonts.type();setTextColor(if(white)0xff666666.toInt() else 0xffbbbbbb.toInt())};add(title);add(artist)
  val row=LinearLayout(this).apply{gravity=Gravity.CENTER_VERTICAL};elapsed=text("0:00",12f).apply{typeface=IslandFonts.dot()};total=text("--:--",12f).apply{typeface=IslandFonts.dot()};seek=SeekBar(this).apply{max=1000;progressDrawable=roundedTrack();thumb=android.graphics.drawable.ColorDrawable(Color.TRANSPARENT);setPadding(dp(4),0,dp(4),0)};row.addView(elapsed);row.addView(seek,LinearLayout.LayoutParams(0,dp(48),1f));row.addView(total);add(row)
  MusicRemote.bind(seek,{dragging=it;if(it)dragTrack=MusicRemote.trackKey(controller)},{p->
   val duration=controller?.metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION)?:232000L
   elapsed.text=time(duration*p/1000)
  },{p->if(preview&&controller==null)samplePosition=232000L*p/1000 else if(dragTrack==MusicRemote.trackKey(controller))MusicRemote.seek(this,controller,p) else MusicRemote.note("TRACK_CHANGED")})
  val controls=LinearLayout(this).apply{gravity=Gravity.CENTER};fun button(s:String,action:()->Unit):View=mediaButton(s).apply{roundFeedback(this);setOnClickListener{action()}}.also{controls.addView(it,LinearLayout.LayoutParams(0,dp(64),1f))}
  button("|◀"){if(preview&&controller==null){sampleIndex=(sampleIndex+1)%2;samplePosition=0;showSample(false)}else MusicRemote.button(this,controller,-1)};play=button("▶"){if(preview&&controller==null){samplePlaying=!samplePlaying;showSample(false)}else MusicRemote.button(this,controller,0)};button("▶|"){if(preview&&controller==null){sampleIndex=(sampleIndex+1)%2;samplePosition=0;showSample(false)}else MusicRemote.button(this,controller,1)};add(controls);add(close,64)
  val filter=IntentFilter().apply{addAction(Intent.ACTION_USER_PRESENT);addAction(Intent.ACTION_SCREEN_OFF)};if(Build.VERSION.SDK_INT>=33)registerReceiver(receiver,filter,Context.RECEIVER_NOT_EXPORTED)else registerReceiver(receiver,filter);registered=true
 }
 private fun showSample(advance:Boolean=true){
  val key="preview-$sampleIndex"
  title.text=if(sampleIndex==0)"Sample Track" else "Another Sample"
  artist.text="Dot Island · Preview"
  if(lastTrack!=key){
   val bitmap=android.graphics.Bitmap.createBitmap(480,480,android.graphics.Bitmap.Config.ARGB_8888)
   val canvas=android.graphics.Canvas(bitmap);val paint=android.graphics.Paint(3)
   canvas.drawColor(if(sampleIndex==0)0xff777d8c.toInt() else 0xff657d73.toInt())
   paint.color=0xffe4d9c8.toInt();canvas.drawCircle(335f,135f,70f,paint)
   paint.color=0xff303b48.toInt();val path=android.graphics.Path().apply{moveTo(0f,390f);lineTo(145f,145f);lineTo(290f,335f);lineTo(410f,220f);lineTo(480f,320f);lineTo(480f,480f);lineTo(0f,480f);close()};canvas.drawPath(path,paint)
   art.setImageBitmap(bitmap);lastArt=bitmap;lastTrack=key
   if(prefs.getBoolean("lock_blur",false)){backdrop.animate().cancel();backdrop.setImageBitmap(bitmap);backdrop.alpha=1f}
  }
  if(advance&&samplePlaying&&!dragging)samplePosition=(samplePosition+500L)%232000L
  if(!dragging){seek.progress=(samplePosition*1000/232000L).toInt();elapsed.text=time(samplePosition)}
  total.text=time(232000L);seek.isEnabled=true;play.tag=if(samplePlaying)"Ⅱ" else "▶";play.contentDescription=if(samplePlaying)"Pause" else "Play";play.invalidate()
  clock.text=android.text.format.DateFormat.getTimeFormat(this).format(java.util.Date())
 }
 private fun roundedTrack():android.graphics.drawable.Drawable {
  fun bar(color:Int)=GradientDrawable().apply{setColor(color);cornerRadius=dp(3).toFloat();setSize(dp(100),dp(6))}
  val layers=android.graphics.drawable.LayerDrawable(arrayOf(bar(if(white)0xffcccccc.toInt() else 0xff444444.toInt()),object:android.graphics.drawable.Drawable(){private val p=android.graphics.Paint(3).apply{color=ink};override fun draw(c:android.graphics.Canvas){val b=bounds;val w=b.width()*level/10000f;if(w>0)c.drawRoundRect(b.left.toFloat(),b.top.toFloat(),b.left+w,b.bottom.toFloat(),minOf(w/2,b.height()/2f),b.height()/2f,p)};override fun onLevelChange(level:Int):Boolean{invalidateSelf();return true};override fun setAlpha(a:Int){p.alpha=a};override fun setColorFilter(f:android.graphics.ColorFilter?){p.colorFilter=f};override fun getOpacity()=android.graphics.PixelFormat.TRANSLUCENT}))
  layers.setId(0,android.R.id.background);layers.setId(1,android.R.id.progress);for(i in 0..1){layers.setLayerHeight(i,dp(6));layers.setLayerGravity(i,Gravity.CENTER_VERTICAL or Gravity.FILL_HORIZONTAL)};return layers
 }
 private fun roundFeedback(v:View){
  val mask=object:android.graphics.drawable.Drawable(){
   private val paint=android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply{color=Color.WHITE}
   override fun draw(canvas:android.graphics.Canvas){
    val b=bounds
    val radius=minOf(b.width()/2f,b.height()/2f,dp(28).toFloat())
    canvas.drawCircle(b.exactCenterX(),b.exactCenterY(),radius,paint)
   }
   override fun setAlpha(alpha:Int){paint.alpha=alpha}
   override fun setColorFilter(filter:android.graphics.ColorFilter?){paint.colorFilter=filter}
   override fun getOpacity()=android.graphics.PixelFormat.TRANSLUCENT
  }
  val ripple=android.graphics.drawable.RippleDrawable(
   android.content.res.ColorStateList.valueOf(if(white)0x28000000 else 0x38ffffff),null,mask)
  v.background=ripple
  v.addOnLayoutChangeListener{_,l,t,r,b,_,_,_,_->
   val x=(r-l)/2;val y=(b-t)/2;val radius=minOf(x,y,dp(28))
   ripple.setHotspotBounds(x-radius,y-radius,x+radius,y+radius)
   ripple.radius=radius
  }
 }
 private fun mediaButton(symbol:String)=object:View(this@LockPlayerActivity){
  private val paint=android.graphics.Paint(3).apply{color=ink;strokeCap=android.graphics.Paint.Cap.ROUND;strokeJoin=android.graphics.Paint.Join.ROUND;strokeWidth=3.5f}
  init{tag=symbol;contentDescription=when(symbol){"|◀"->"Previous";"▶|"->"Next";"Ⅱ"->"Pause";else->"Play"}}
  override fun onDraw(c:android.graphics.Canvas){val symbol=tag as? String ?: "▶";val z=dp(34)/24f;c.save();c.translate((width-24*z)/2,(height-24*z)/2);c.scale(z,z);if(symbol=="Ⅱ"){paint.strokeWidth=5f;c.drawLine(8f,5f,8f,19f,paint);c.drawLine(16f,5f,16f,19f,paint)}else{val prev=symbol=="|◀";val next=symbol=="▶|";if(prev){c.translate(24f,0f);c.scale(-1f,1f)};val path=android.graphics.Path().apply{moveTo(if(prev||next)5f else 7f,5f);lineTo(if(prev||next)16f else 19f,12f);lineTo(if(prev||next)5f else 7f,19f);close()};paint.style=android.graphics.Paint.Style.FILL_AND_STROKE;paint.strokeWidth=3f;c.drawPath(path,paint);paint.style=android.graphics.Paint.Style.FILL;if(prev||next){paint.strokeWidth=3.5f;c.drawLine(20f,5f,20f,19f,paint)}};c.restore()}
 }
 override fun onResume(){super.onResume();handler.removeCallbacks(tick);handler.post(tick)}
 override fun onPause(){handler.removeCallbacks(tick);super.onPause()}
 override fun onDestroy(){soundArtwork.close();handler.removeCallbacksAndMessages(null);if(registered)unregisterReceiver(receiver);super.onDestroy()}
}
