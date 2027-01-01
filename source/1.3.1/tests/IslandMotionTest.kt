package com.example.nothingisland

import kotlin.math.abs
fun main(){
 for(w in 76..400)for(clear in 10..28)for(left in listOf(false,true)){
  val camera=if(left)20 else w/2
  val (a,b)=IslandMotion.slots(w,camera,clear,left)
  for(slot in listOf(a,b)){
   val offset=slot.shortcutOffset(20,slot===a)
   check(abs(offset)<=(slot.width-20).coerceAtLeast(0)/2f)
   check(if(slot===a)offset>=0 else offset<=0)
  }
  check(a.width>0 && b.width>0 && a.start+a.width<=b.start && b.start+b.width==w)
  check(b.start>=camera+clear)
  if(left)check(a.start>=camera+clear) else check(a.start+a.width<=camera-clear)
 }
 println("PASS shortcut bounds with centered and left cameras")

 check(IslandMotion.tileCorner(72f,154,true)==154*.31f)
 check(IslandMotion.tileCorner(72f,154,false)==77f)
 check(IslandMotion.tileCorner(72f,100,true)==31f)
 for(size in 50..400)for(radius in 0..220){
  check(IslandMotion.tileCorner(radius.toFloat(),size,true)==minOf(radius.toFloat(),size*.31f))
  check(IslandMotion.tileCorner(radius.toFloat(),size,false)==size*.5f)
 }
 println("PASS 77571 secondary tile sizes and radii in both shape modes")

 check(IslandMotion.artworkCorner(72f,15,177)==57f)
 for(inset in 1..42)for(side in 60..430 step 3)for(r in 0..200){
  val actual=IslandMotion.artworkCorner(r.toFloat(),inset,side)
  check(actual in 0f..side*.5f)
  if(r in inset..(inset+side/2)) check(actual+inset==r.toFloat())
 }
 println("PASS concentric artwork incl. 72px/15px/177px screenshot")

 var layoutChecks=0
 for(d in listOf(1f,1.5f,2.625f,3f,3.5f,4f))
 for(screen in listOf(280,320,360,393,412,480,600,840))
 for(font in listOf(.85f,1f,1.15f,1.3f,1.6f,2f))
 for(hole in listOf(10,20,26,32,40,50,64))
 for(left in listOf(false,true)){
  fun px(n:Int)=(n*d).toInt()
  val frame=IslandMotion.expandedFrame(px(screen),px(10),px(42).toFloat())
  val width=frame.width
  check(frame.gap==px(10) && width==px(screen)-2*px(10))
  val safeTop=maxOf(px(10),px(hole)-frame.gap+px(4))
  for(dynamic in listOf(false,true)){
   val integrated=IslandMotion.player(width,d,font,safeTop,left,dynamic)
   check(frame.gap+integrated.top+integrated.labelTop>=px(hole)+px(4))
   if(left)check(frame.gap+integrated.top>=px(hole)+px(4))
  }
  val detached=IslandMotion.detachedFrame(px(screen),px(screen)/2,px(43),px(hole),d)
  check(detached.top==maxOf(px(43),px(hole))+px(6))
  check(detached.left>=0 && detached.left+detached.width<=px(screen))
  check(detached.width==minOf(px(screen)-px(20),px(400)))
  val classic=IslandMotion.player(detached.width,d,font,px(10),left,false,true)
  check(classic.height==classic.row+2*px(10))
  check(classic.time==(classic.row*.168f+.5f).toInt())
  check(classic.title==(classic.row*.266f+.5f).toInt())
  check(classic.artist==(classic.row*.205f+.5f).toInt())
  check(classic.labelTop==0 && classic.art<=classic.row)
  check(classic.title+classic.artist<classic.row*.578f-px(5)/2f)
  check(classic.row*.578f+classic.seek/2f<=classic.row-classic.buttons)
  check(IslandMotion.radius(classic.height.toFloat(),true,px(20).toFloat(),px(42).toFloat())==px(20).toFloat())
  if(font==1f)check(classic.row==px(91))
  val compact=IslandMotion.player(width,d,font,px(hole),left,false)
  val large=IslandMotion.player(width,d,font,px(hole),left,true)
  check(large==IslandMotion.player(width,d,font,px(hole),left,true,true))
  check(compact.height<large.height)
  for(m in listOf(compact,large)){
   check(m.top+m.labelTop>=px(hole))
   if(left)check(m.top>=px(hole))
   check(m.art<=m.row && m.art>0)
   check(m.labelTop+m.title+m.artist<=m.row)
   check(width-2*m.side-m.art-px(12)-px(39)>=px(60))
   if(m===compact){
    check(m.labelTop+m.title+m.artist==m.row-m.buttons-m.seek+px(4))
    check(m.labelTop+m.title+m.artist < m.row-m.buttons-m.seek+(m.seek-px(5))/2)
    check(px(2)+m.time<=m.buttons)
    check(m.top+m.row+px(10)==m.height)
   }else check(m.top+m.row+m.seek+m.buttons+px(10)==m.height)
   layoutChecks++
  }
 }
 println("PASS $layoutChecks expanded music layouts, camera clearance and row bounds")

 val idle=listOf("standby|standby|")
 val music=listOf("music|music|track")
 repeat(100){ check(IslandMotion.standbyBoundary(idle,music));check(IslandMotion.standbyBoundary(music,idle)) }
 check(!IslandMotion.standbyBoundary(music,listOf("charging|charging|")))
 for(width in listOf(320,360,412,480))for(h in listOf(26,43,60))for(sub in listOf(0,h+16)){
  fun at(mode:String,x:Int?)=IslandMotion.anchor(mode,x,width,h,sub,14,5,27)
  check(!at("auto",width/2).left && at("center",26).cx==width/2)
  check(at("left",null).cx==27 && at("left",width/2).cx==27)
  for(cx in listOf(22,27,35,42)){
   val a=at("auto",cx)
   check(a.left && a.cx==cx && a.x>=0 && a.x+a.icon>=cx+19)
   check(a.x+a.limit+sub+5<=width && a.limit>=a.icon+h/2+70)
  }
 }

 var softness=3
 for(i in 0..1000){
  val f=IslandMotion.lift(i/1000f,1f)
  check(f.small>.10f || f.wide>.10f)
  check(IslandMotion.softness(f.wide)<=softness)
  softness=IslandMotion.softness(f.wide)
 }
 check(softness==0)
 // Sample the opening at 50ms intervals after gathering (400ms preference).
 for((t,range) in listOf(.30f to .25f.. .36f,.425f to .62f.. .74f,.55f to .86f.. .95f,.675f to .97f..1f)){
  val f=IslandMotion.lift(t,1f)
  check(f.wide in range){"t=$t width=${f.wide}"}
 }
 println("PASS silhouette overlap, focus and opening timing")
 for(hz in listOf(60,90,120,144))for(ms in 200..600 step 20)for(b in 0..20){
  val n=hz*ms/1000f
  var lastSmall=1f;var lastWide=0f
  val source=IslandMotion.Pose(360f,360f,648f,520f)
  for(i in 0..kotlin.math.ceil(n).toInt()){
   val t=(i/n).coerceAtMost(1f)
   val f=IslandMotion.lift(t,b/20f)
   check(f.small<=lastSmall && f.wide>=lastWide && f.wide<=1f)
   val dst=IslandMotion.anchored(source,360f,44f,f.wide,f.tall)
   check(dst.cx==360f && f.tall>=f.wide)
   if(IslandMotion.blurPixels(t,80)>0)check(dst.width==source.width)
   if(t==1f)check(dst==source && f.hub==0f)
   val back=IslandMotion.lift(1f-(1f-t),b/20f)
   check(abs(back.wide-f.wide)<.00001f)
   lastWide=f.wide;lastSmall=f.small
  }
 }
 println("PASS centred lift: monotonic width, reverse, endpoints and blur, 1764 configurations")
 for(hz in listOf(60,90,120,144))for(ms in 160..480 step 16)for(b in 0..20){
  val frames=hz*ms/1000f
  var previous=0
  for(i in 0..kotlin.math.ceil(frames).toInt()){
   val t=(i/frames).coerceAtMost(1f)
   val px=IslandMotion.blurPixels(t,64)
   check(px>=previous)
   if(px>0){
    check(IslandMotion.expandProgress(t,b/20f)>=1f)
    check(IslandMotion.expandProgress(t,0f)==1f)
    val p=IslandMotion.Pose(180f,150f,340f,280f)
    val f=IslandMotion.presence(p,180f,20f,20f,t,true,b/20f)
    check(f.pose.width>=p.width && f.pose.height>=p.height && f.pose.cy==p.cy)
   }
   if(t<=.84f)check(px==0)
   previous=px
  }
  check(previous==64)
 }
 println("PASS blur follows coverage at 60/90/120/144 Hz, 21 timings and 21 bounce settings")
 for(i in 0..10000){
  val t=i/10000f
  val a=IslandMotion.outgoing(t);val b=IslandMotion.incoming(t)
  check(a in 0f..1f && b in 0f..1f && a*b==0f)
 }
 check(IslandMotion.outgoing(0f)==1f && IslandMotion.incoming(1f)==1f)
 println("PASS transition content never overlaps at 10001 samples")
 val lights=ModeState()
 check(lights.update("0",false)==null)
 check(lights.update("1",false)==null)
 check(lights.update("0",true)==true)
 check(lights.update("0",true)==null)
 check(lights.update("1",true)==null)
 check(lights.update("0",false)==null)
 check(lights.update("1",false)==false)
 check(ModeState().update("0",true)==null)
 println("PASS flashlight initialization, on/off, duplicates and multiple IDs")
 for(width in listOf(720,1080,1081,1220,1440,2048))for(gap in listOf(10,20,26,30,40)){
  for(outer in listOf(0,8,32,60,101,128)){
   val panel=IslandMotion.expandedFrame(width,gap,outer.toFloat())
   check(panel.gap==gap && width-panel.width-panel.gap==gap)
   check(panel.radius>=0f)
   if(outer>=gap)check(panel.gap+panel.radius==outer.toFloat())
   else check(panel.radius==0f)
  }
 }
 println("PASS symmetric expanded insets and concentric corners (180 cases)")
 for(r in listOf(0f,12f,32f,40f,80f,118f)){
  check(IslandMotion.radius(120f,false,20f,r)==minOf(r,60f))
  check(IslandMotion.radius(120f,true,20f,r)==20f)
 }
 println("PASS display corners, clamping and compact music exception")
 for(h in listOf(66f,108f,116f,180f,223f))for(rows in 1..4){
  val full=h+rows*84
  for(i in 0..1000){
   val mask=43f+(full-43f)*IslandMotion.expandProgress(i/1000f,1f)
   check(IslandMotion.backdropHeight(mask,h,full)<=h)
   check(IslandMotion.backdropHeight(mask,full,full)==mask)
  }
 }
 for(p in listOf(IslandMotion.Pose(190f,21f,151f,43f),IslandMotion.Pose(190f,108f,360f,126f),IslandMotion.Pose(294f,21f,43f,43f))){
  for(b in 0..20)for(i in 0..1000){
   val t=i/1000f
   val enter=IslandMotion.presence(p,190f,19f,20f,t,true,b/20f)
   val leave=IslandMotion.presence(p,190f,19f,20f,1f-t,false,b/20f)
   check(abs(enter.pose.width-leave.pose.width)<.001f && abs(enter.pose.height-leave.pose.height)<.001f)
   check(abs(enter.pose.cx-leave.pose.cx)<.001f && abs(enter.pose.cy-leave.pose.cy)<.001f)
   check(abs(enter.alpha-leave.alpha)<.001f)
   if(i==0)check(enter.alpha==0f && enter.pose==IslandMotion.Pose(190f,19f,20f,20f))
   if(i==1000)check(enter.alpha==1f && enter.pose==p)
   val pad=4f+maxOf(p.width,p.height)*.04f
   check(enter.pose.cx-enter.pose.width/2>=minOf(170f,p.cx-p.width/2)-pad)
   check(enter.pose.cx+enter.pose.width/2<=maxOf(210f,p.cx+p.width/2)+pad)
  }
 }
 for(h in 26..260){
  check(IslandMotion.radius(h.toFloat(),false,20f)==h/2f)
  check(IslandMotion.radius(h.toFloat(),true,20f)==minOf(20f,h/2f))
 }
 println("PASS mirrored presence motion, clipping margins, capsule radii, transparent tile grid")
 for(i in 0..20){
  val frames=(0..1000).map{IslandMotion.expandProgress(it/1000f,i/20f)}
  check(kotlin.math.abs(frames.first())<.00001f && frames.last()==1f)
  check(frames[500] in .49f.. .70f && frames.max()<1.02f)
  val middle=frames[450]-frames[350]
  check(middle>frames[100]*2f && middle>abs(frames[900]-frames[800]))
  check(frames[200]-frames[100]>frames[100])
  check(frames[1]<.00003f && abs(frames[999]-1f)<.000005f)
  check(frames[50] in .006f..0.012f)
  check(frames.all{it>=0f})
  if(i==0)check(frames.max()==1f) else check(frames.max()>1f)
 }
 println("PASS acceleration, deceleration and settle at 21 bounce settings")
 for(r in listOf(0f,20f,40f)){
  check(IslandMotion.insideTile(40f,40f,80f,r))
  check(!IslandMotion.insideTile(82f,40f,80f,r))
  check(!IslandMotion.insideTile(40f,-1f,80f,r))
  check(IslandMotion.insideTile(1f,1f,80f,r)==(r==0f))
 }
 println("PASS tile hit testing, empty cells, rounded corners and gaps")
 var checked=0
 for(density in listOf(1f,2f,2.75f,3.5f)) for(bounce in listOf(0f,.5f,1f)){
  val cx=195*density;val cy=18*density;val hub=18*density
  val poses=listOf(IslandMotion.Pose(cx,21.5f*density,151*density,43*density),IslandMotion.Pose(cx+103*density,21.5f*density,43*density,43*density),IslandMotion.Pose(cx,105*density,370*density,108*density),IslandMotion.Pose(cx,190*density,370*density,280*density))
  for(i in 0..600){
   val t=i/600f
   val drop=IslandMotion.absorb(poses[0],poses[1],poses[0],t,bounce)
   check(drop.join in 0f..1f && drop.icon in 0f..1f && drop.r>0f)
   if(i==0)check(drop.x==poses[1].cx && drop.icon==1f && drop.join==0f)
   if(i==600)check(drop.icon==0f && abs(drop.x-drop.ax)+drop.r<=drop.cap)
  }
  for(p in poses) for(out in listOf(true,false)){
   var prev=IslandMotion.frame(p,cx,cy,hub,0f,out,bounce)
   for(i in 0..600){
    val q=IslandMotion.frame(p,cx,cy,hub,i/600f,out,bounce)
    val epsilon=.002f
    check(q.width>0&&q.height>0)
    check(abs(q.cx-cx)<=abs(p.cx-cx)+epsilon)
    check(abs(q.cy-cy)<=abs(p.cy-cy)+epsilon)
    if(p.cx==cx)check(abs(q.cx-cx)<epsilon)
    if(out){check(abs(q.cx-cx)<=abs(prev.cx-cx)+epsilon);check(abs(q.cy-cy)<=abs(prev.cy-cy)+epsilon);check(q.width<=prev.width+epsilon)}else{check(abs(q.cx-cx)+epsilon>=abs(prev.cx-cx));check(abs(q.cy-cy)+epsilon>=abs(prev.cy-cy));check(q.width<=p.width*1.013f+epsilon)}
    if((out&&i==0)||(!out&&i==600)){check(abs(q.cx-p.cx)<epsilon);check(abs(q.cy-p.cy)<epsilon);check(abs(q.width-p.width)<epsilon);check(abs(q.height-p.height)<epsilon)}
    if((out&&i==600)||(!out&&i==0)){check(abs(q.cx-cx)<epsilon);check(abs(q.cy-cy)<epsilon);check(abs(maxOf(q.width,q.height)-hub)<epsilon)}
    prev=q;checked++
   }
  }
 }
 println("PASS: $checked motion frames, 4 densities, 3 spring levels, 4 panel geometries, both directions")
}
