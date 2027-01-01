package com.example.nothingisland
fun main(){
 for(enabled in listOf(false,true))for(useAlbum in listOf(false,true))
 for(cover in listOf(null,"album"))for(photo in listOf(null,"photo")){
  var albumCalls=0
  var photoCalls=0
  val result=GlassOptics.reflection(enabled,useAlbum,{albumCalls++;cover},{photoCalls++;photo})
  val hasCover=useAlbum && cover!=null
  check(result==when{!enabled->null;hasCover->cover;else->photo})
  check(albumCalls==if(enabled && useAlbum)1 else 0)
  check(photoCalls==if(enabled && !hasCover)1 else 0)
 }
 println("PASS 16 reflection combinations and lazy photo loading")
 for(radius in listOf(0f,12f,19f,32f)){
  val image=GlassOptics.Band(64,64,64f,64f,radius).sample(IntArray(4096){0xffaadd66.toInt()})
  for(y in 16..47)for(x in 16..47)check(image[y*64+x]==0)
  check((image[63*64+32] ushr 24)>0)
  check((image[32*64+1] ushr 24)>0)
 }
 println("PASS photo and album reflection leaves the middle of square and round tiles clear")
 for(i in 0..64){
  val k=GlassOptics.ramp(i/64f)
  var last=255
  for(percent in 0..100){
   val end=GlassOptics.veil(162,percent)
   val previous=(end*.8f+30f*(1f-k)).toInt().coerceAtMost(230)
   val alpha=GlassOptics.tileAlpha(end,k)
   check(alpha in (previous+10)..(previous+21) && alpha<=last && alpha<=240)
   last=alpha
  }
 }
 check(GlassOptics.tileAlpha(162,0f)==179 && GlassOptics.tileAlpha(162,1f)==149)
 println("PASS 6565 secondary tile opacity checks, monotone slider and default contrast")
 for(density in listOf(1f,2.625f,3f,4f)){
  val radii=(0..100).map{GlassOptics.blurRadius(it,density)}
  check(radii.first()==0 && radii.last()>0 && radii.last()<=150)
  check(radii.zipWithNext().all{(a,b)->b>=a})
 }
 check(GlassOptics.pulse(0L)==1f && GlassOptics.pulse(400L)==0f)
 for(i in 1L..500L)check(GlassOptics.pulse(i) in 0f..GlassOptics.pulse(i-1))
 println("PASS uniform blur targets for 101 slider values and touch falloff")
 for(original in listOf(240,193,162)){
  check(GlassOptics.veil(original,GlassOptics.transparency)==original)
  check(GlassOptics.veil(original,0)==255)
  check(GlassOptics.veil(original,100)==0)
  for(n in 1..100)check(GlassOptics.veil(original,n)<=GlassOptics.veil(original,n-1))
 }
 for(d in listOf(1f,1.5f,2f,2.625f,3f,4f)){
  check(GlassOptics.blurRadius(0,d)==0)
  for(n in 1..100)check(GlassOptics.blurRadius(n,d) in GlassOptics.blurRadius(n-1,d)..150)
 }
 check(GlassOptics.ramp(0f)==0f && GlassOptics.ramp(.21f)==0f && GlassOptics.ramp(1f)==1f)
 for(i in 1..1000){
  val delta=GlassOptics.ramp(i/1000f)-GlassOptics.ramp((i-1)/1000f)
  check(delta in 0f..0.002f)
 }
 check(GlassOptics.trackTint ushr 24 in 60..100)
 check(GlassOptics.rainbow in .9f.. .97f)
 var tilt=0f
 repeat(35){
  val prev=tilt
  tilt=GlassOptics.follow(prev,9f)
  check(tilt in prev..1f && tilt-prev<=.241f)
 }
 check(tilt>.99f)
 println("PASS smooth ramp, frosted track alpha, subtle rainbow, damped tilt, native blur range")
 val source=IntArray(160*64){i->(255 shl 24) or ((i%160) shl 16) or (i/160)}
 for(radius in listOf(0f,20f,32f,48f)){
  val band=GlassOptics.Band(160,64,320f,96f,radius)
  val map=band.sample(source)
  fun at(x:Int,y:Int)=map[y*160+x]
  check(at(80,32)==0)
  check((at(80,63) ushr 24)>160)
  check((at(80,63) and 255)<55)
  check(((at(0,32) ushr 16) and 255)>7)
  check(((at(159,32) ushr 16) and 255)<152)
  check((at(80,63) ushr 24)>(at(80,56) ushr 24))
  check(band.sample(IntArray(160*64){-1})[63*160+80] and 0xffffff==0xffffff)
 }
 println("PASS refraction on three edges, unmodified center, source changes, four corner radii")
 val lens=GlassOptics.Mesh(320f,96f,48f)
 lens.frame(0f)
 val shift=(0 until lens.points.size/2).maxOf{ kotlin.math.abs(lens.points[2*it]-(it%41)*8f) }
 check(shift>10f)
 println("PASS horizontal lens displacement: $shift pixels at 320x96")
 val a=IntArray(160*64){ if(it%160<80)0xff000000.toInt() else -1 }
 val b=a.clone()
 GlassOptics.soften(b,160,64,0)
 check(a.contentEquals(b))
 var prev=0
 for(i in listOf(10,40,70,100)){
  val data=a.clone()
  GlassOptics.soften(data,160,64,i)
  val spread=data.count{it!=-1&&it!=0xff000000.toInt()}
  check(spread>prev && data.all{it ushr 24==255})
  prev=spread
 }
 println("PASS transparency range and blur spread, 0% preserves source")
 val stride=2*(GlassOptics.columns+1)
 for(h in listOf(66f,76f,92f,126f,180f))for(w in listOf(240f,320f,400f))for(r in listOf(20f,h/2)){
  val m=GlassOptics.Mesh(w,h,r)
  m.frame(0f)
  val first=m.points.clone()
  for(t in 1..100){
   m.frame(t*.0628f,if(t%2==0)1f else -1f,if(t%4<2)1f else -1f)
   val p=m.points
   check(!first.contentEquals(p))
   for(i in p.indices step 2){
    check(p[i] in 0f..w && p[i+1] in 0f..h)
    if(i%stride==0||i<stride)continue
    val dx=p[i]-p[i-2];val dy=p[i+1]-p[i-1]
    val ex=p[i]-p[i-stride];val ey=p[i+1]-p[i-stride+1]
    check(dx*ey>dy*ex)
   }
  }
 }
 println("PASS 3000 mesh frames, bounded coordinates and positive cell orientation")
}
