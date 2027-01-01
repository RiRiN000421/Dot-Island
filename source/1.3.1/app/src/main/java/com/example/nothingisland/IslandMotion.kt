package com.example.nothingisland

/** Screen-space motion; independent of window layout and frame scheduling. */
internal object IslandMotion {
 fun tileCorner(parent:Float,size:Int,rounded:Boolean)=
  if(rounded)parent.coerceIn(0f,size*.31f) else size/2f
 fun artworkCorner(outer:Float,inset:Int,side:Int)=
  (outer-inset).coerceIn(0f,side*.5f)
 data class DetachedFrame(val left:Int,val top:Int,val width:Int)
 fun detachedFrame(screen:Int,center:Int,islandBottom:Int,cameraBottom:Int,density:Float):DetachedFrame{
  fun dp(v:Int)=(v*density).toInt()
  val width=minOf(screen-dp(20),dp(400)).coerceAtLeast(1)
  return DetachedFrame((center-width/2).coerceIn(0,screen-width),maxOf(islandBottom,cameraBottom)+dp(6),width)
 }
 data class Player(val top:Int,val side:Int,val art:Int,val row:Int,val height:Int,
   val labelTop:Int,val title:Int,val artist:Int,val seek:Int,val time:Int,val buttons:Int)
 fun player(width:Int,density:Float,font:Float,safe:Int,leftCamera:Boolean,dynamic:Boolean,detached:Boolean=false):Player{
  fun dp(v:Int)=(v*density).toInt()
  val scale=font.coerceIn(1f,1.3f)
  val side=if(dynamic) minOf(dp(26),width/12) else dp(10)
  val top=if(dynamic)maxOf(dp(20),safe+dp(3)) else if(leftCamera)maxOf(dp(10),safe) else dp(10)
  val artLimit=(width-2*side-dp(12)-dp(154)).coerceAtLeast(dp(52))
  if(detached && !dynamic){
   val row=dp(maxOf(88,(font*36+55).toInt()))
   val art=minOf(row,artLimit)
   fun part(f:Float)=(row*f+.5f).toInt()
   return Player(dp(10),side,art,row,row+2*dp(10),0,part(.266f),part(.205f),
    part(.274f),part(.168f),part(.26f))
  }
  val title=(dp(if(dynamic)21 else 17)*scale).toInt()
  val artist=(dp(if(dynamic)17 else 14)*scale).toInt()
  val offset=(safe-top).coerceAtLeast(0)
  val seek=if(dynamic)dp(40) else dp(20)
  val buttons=if(dynamic)dp(48) else dp(30)
  val time=if(dynamic)0 else dp(18)
  val row=if(dynamic)maxOf(dp(64),title+artist+dp(10)) else
    maxOf(dp(100),offset+title+artist+seek+buttons)
  val art=minOf(row,artLimit,dp(if(dynamic)64 else 118))
  // Use the empty space above the 5dp track without shrinking the seek touch area.
  val labelTop=if(dynamic)(row-title-artist)/2 else row-title-artist-seek-buttons+dp(4)
  val height=top+row+dp(10)+(if(dynamic)seek+buttons else 0)
  return Player(top,side,art,row,height,labelTop,title,artist,seek,time,buttons)
 }
 data class Anchor(val cx:Int,val left:Boolean,val x:Int,val icon:Int,val limit:Int)
 fun anchor(mode:String,cutX:Int?,width:Int,h:Int,secondary:Int,clearance:Int,pad:Int,fallback:Int):Anchor{
  val nearLeft=cutX!=null && cutX<width/4
  val left=mode=="left" || (mode=="auto" && nearLeft)
  val cx=when{left && !nearLeft->fallback;mode=="center"->width/2;else->cutX?:width/2}
  val x=(cx-h/2).coerceAtLeast(0)
  return Anchor(cx,left,x,cx-x+clearance+pad,(width-x-secondary-pad).coerceAtLeast(1))
 }

 data class Slot(val start:Int,val width:Int){
  // Launch from the inner edge of each slot, clear of the physical camera.
  fun shortcutOffset(icon:Int,left:Boolean):Float{
   val travel=(width-icon).coerceAtLeast(0)*.48f
   return if(left)travel else -travel
  }
 }
 fun slots(w:Int,camera:Int,clearance:Int,leftLayout:Boolean):List<Slot>{
  val right=(camera+clearance).coerceIn(0,w)
  val split=if(leftLayout)right+(w-right)/2 else right
  return listOf(if(leftLayout)Slot(right,split-right) else Slot(0,(camera-clearance).coerceIn(0,w)),
    Slot(split,w-split))
 }
 fun insideTile(x:Float,y:Float,size:Float,radius:Float):Boolean{
  if(size<=0f||x<0f||y<0f||x>=size||y>=size)return false
  val r=radius.coerceIn(0f,size*.31f)
  val dx=x-x.coerceIn(r,size-r)
  val dy=y-y.coerceIn(r,size-r)
  return dx*dx+dy*dy<=r*r
 }
 data class Frame(val gap:Int,val width:Int,val radius:Float)
 // A parallel curve has the same corner centre as the display.
 fun expandedFrame(width:Int,inset:Int,outer:Float):Frame{
  val gap=inset.coerceIn(0,((width-1)/2).coerceAtLeast(0))
  val inner=width-2*gap
  return Frame(gap,inner,(outer-gap).coerceIn(0f,inner/2f))
 }
 // Never paint the tile grid, even if the animated mask overshoots.
 fun backdropHeight(mask:Float,firstPanel:Float,whole:Float):Float=
  if(firstPanel<whole)minOf(mask,firstPanel.coerceAtLeast(0f)) else mask
 data class Exit(val pose:Pose,val alpha:Float)
 // A single timeline for both directions. Keep the small spring inside the
 // transparent animation surface, even at the highest bounce setting.
 fun presence(p:Pose,x:Float,y:Float,diameter:Float,progress:Float,entering:Boolean,bounce:Float):Exit{
  val t=(if(entering)progress else 1f-progress).coerceIn(0f,1f)
  if(t>=1f)return Exit(p,1f)
  val move=expandProgress(t,0f)
  val scale=expandProgress(t,bounce).coerceIn(0f,1.065f)
  val end=minOf(diameter,p.width,p.height)
  if(t==0f)return Exit(Pose(x,y,end,end),0f)
  fun size(target:Float)=end+(target-end)*scale
  return Exit(Pose(x+(p.cx-x)*move,y+(p.cy-y)*move,end+(p.width-end)*move,size(p.height)),switchProgress(t/.32f))
 }
 fun radius(height:Float,compactMusic:Boolean,corner:Float,screen:Float=height/2)=
  minOf(height/2,if(compactMusic)corner else screen.coerceAtLeast(0f))
 fun expandProgress(progress:Float,bounce:Float):Float{
  val t=progress.coerceIn(0f,1f)
  // Travel finishes before the size-only rebound. No translation during settle.
  val travel=switchProgress(t/COVERED)
  val pulse=if(t<COVERED)switchProgress((t-.66f)/(COVERED-.66f))
    else 1f-switchProgress((t-COVERED)/(1f-COVERED))
  return travel+.011f*bounce.coerceIn(0f,1f)*pulse
 }
 private const val COVERED=.84f
 // A blur window always spans the final bounds. Allow a frame for compositing.
 fun blurPixels(t:Float,radius:Int)=when{
  t<.90f->0
  t<.96f->radius/2
  else->radius
 }
 // Group transform about the cutout. Width and centre never inherit spring displacement.
 data class Lift(val small:Float,val wide:Float,val tall:Float,val hub:Float)
 fun softness(width:Float)=when{width<.34f->3;width<.55f->2;width<.73f->1;else->0}
 fun lift(progress:Float,bounce:Float):Lift{
  val t=progress.coerceIn(0f,1f)
  // Overlap the two silhouettes. Accelerate early, then coast into place.
  val small=1f-switchProgress(t/.32f)
  val u=((t-.15f)/(COVERED-.15f)).coerceIn(0f,1f)
  val v=1f-u
  val wide=(1f-v*v*v*v*(1f+4f*u)).coerceIn(0f,1f)
  val settle=if(t<COVERED)switchProgress((t-.61f)/.23f)
   else 1f-switchProgress((t-COVERED)/(1f-COVERED))
  return Lift(small,wide,wide+.017f*bounce.coerceIn(0f,1f)*settle,
   switchProgress(t/.20f)*(1f-switchProgress((t-.24f)/.24f)))
 }
 fun anchored(p:Pose,cx:Float,cy:Float,sx:Float,sy:Float):Pose{
  if(sx==1f && sy==1f)return p
  val top=cy+(p.cy-p.height/2f-cy)*sx
  return Pose(cx+(p.cx-cx)*sx,top+p.height*sy/2f,p.width*sx,p.height*sy)
 }
 data class Pose(val cx:Float,val cy:Float,val width:Float,val height:Float)
 fun outgoing(t:Float)=1f-switchProgress(t/.38f)
 fun incoming(t:Float)=switchProgress((t-.38f)/.58f)
 fun switchProgress(fraction:Float):Float{
  val t=fraction.coerceIn(0f,1f)
  return t*t*(3f-2f*t)
 }
 fun standbyBoundary(previous:List<String>,current:List<String>)=
  previous.firstOrNull()?.startsWith("standby|")==true || current.firstOrNull()?.startsWith("standby|")==true
 fun shouldSwitch(previous:List<String>,current:List<String>,oldExpanded:String?,expanded:String?):Boolean{
  if(previous.isEmpty()||current.isEmpty()||(oldExpanded==null)!=(expanded==null))return false
  return if(expanded!=null)oldExpanded!=expanded||previous.first()!=current.first() else previous!=current
 }
 data class Drop(val ax:Float,val ay:Float,val cap:Float,val x:Float,val y:Float,
                 val r:Float,val join:Float,val icon:Float,val swell:Float)
 fun absorb(main:Pose,side:Pose,target:Pose,t:Float,bounce:Float):Drop {
  val blend=switchProgress(t)
  val travel=switchProgress(t/.88f)
  val cap=(main.height+(target.height-main.height)*blend)/2f
  val swell=cap*.16f*bounce.coerceIn(0f,1f)*switchProgress((t-.24f)/.33f)*(1f-switchProgress((t-.57f)/.43f))
  val edge=main.cx+main.width/2f
  val ax=edge+(target.cx+target.width/2f-edge)*blend-cap+swell
  val ay=main.cy+(target.cy-main.cy)*blend
  val x=side.cx+(ax-side.cx)*travel
  val y=side.cy+(ay-side.cy)*travel
  val r=side.height*.5f*(1f-.82f*switchProgress((t-.27f)/.58f))
  val gap=kotlin.math.hypot(x-ax,y-ay)-cap-r
  val join=switchProgress((.32f*cap-gap)/(.55f*cap))*switchProgress(t/.24f)
  return Drop(ax,ay,cap,x,y,r,join,1f-switchProgress((t-.12f)/.38f),swell)
 }
 const val SPLIT = .38f
 fun frame(p:Pose, cameraX:Float, cameraY:Float, hub:Float, u:Float, outgoing:Boolean, bounce:Float):Pose {
  val t=u.coerceIn(0f,1f)
  // The same progress drives centre and dimensions. No overshoot on either axis.
  val distance=if(outgoing) t*t else 1f-(1f-t)*(1f-t)*(1f-t)
  val visibility=if(outgoing) 1f-distance else distance
  val tiny=(hub/maxOf(p.width,p.height)).coerceIn(0f,1f)
  // A small, bounded size-only spring near the end. It cannot displace the centre.
  val settle=if(!outgoing && t>.72f && t<1f) {
   val phase=(t-.72f)/.28f
   (kotlin.math.sin(phase*Math.PI).toFloat())*.012f*bounce.coerceIn(0f,1f)
  } else 0f
  val scale=tiny+(1f-tiny)*visibility+settle
  return Pose(cameraX+(p.cx-cameraX)*visibility,cameraY+(p.cy-cameraY)*visibility,p.width*scale,p.height*scale)
 }
}
