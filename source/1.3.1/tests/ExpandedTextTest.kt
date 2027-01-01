package com.example.nothingisland
fun main(){
 val prose=mutableListOf<String>()
 val sample="曲名 2027 A3 1️⃣ ２０時"
 ExpandedText.runs(sample,prose=true){a,b,f->prose.add(f.name+"="+sample.substring(a,b))}
 check(prose==listOf("TYPE=2027","TYPE=A3","TYPE=２０"))
 fun verify(text:String,vararg parts:String){
  val result=mutableListOf<String>()
  ExpandedText.runs(text){a,b,f->result.add(f.name+"="+text.substring(a,b))}
  check(result==parts.toList()){result.toString()}
 }
 verify("曲名 2026 (feat. A3)","DOT=2026","TYPE=feat","TYPE=A","DOT=3")
 verify("Nothing Ear (3) · 98%","TYPE=Nothing","TYPE=Ear","DOT=3","DOT=98")
 verify("着信 +81 90","DOT=81","DOT=90")
 verify("🎧 1️⃣ 日本語")
 verify("Ｂｅｔａ０５ Café e\u0301","TYPE=Ｂｅｔａ","DOT=０５","TYPE=Café","TYPE=e\u0301")
 verify("1:04 / 2:09","DOT=1","DOT=04","DOT=2","DOT=09")
 verify("")
 println("PASS mixed scripts, names, time, battery, phone, emoji and empty labels")
 for(scale in listOf(1f,2f,2.625f,3f,4f)){
  for(height in listOf(66f,84f,92f,126f,180f))for(bottom in listOf(14f,22f,30f,34f,44f)){
  val (r,fade)=GlassOptics.cameraBand(height*scale,bottom*scale,scale)
  check(r<=height*.33f*scale+.001f && r<bottom*scale)
  check(kotlin.math.abs(r+fade-height*scale)<.001f)
  check(fade>=height*.67f*scale-.001f)
  val previous=minOf(36f*scale,(height*scale-minOf((bottom+1.5f)*scale,height*scale*.52f))*.82f)
  check(fade>previous)
  check(GlassOptics.cameraAlpha(r+fade*.5f,r,fade) in 127..128)
  check(GlassOptics.cameraAlpha(r+fade*.02f,r,fade)>=254)
  check(GlassOptics.cameraAlpha(r+fade*.98f,r,fade)<=1)
  check(GlassOptics.cameraAlpha(height*scale,r,fade)==0)
  val alphas=(0..1000).map{GlassOptics.cameraAlpha((r+fade)*it/1000f,r,fade)}
  check(alphas.zipWithNext().all{it.first>=it.second})
  check(alphas.last()==0 && GlassOptics.cameraAlpha(r,r,fade)==255)
  for(p in 0..100){
   val a=GlassOptics.veil(162,p)
   val core=GlassOptics.cameraAlpha(r*.95f,r,fade)
   check(core+a*(255-core)/255==255)
  }
 }
 }
 println("PASS uniform top gradient in 125 layouts, opaque camera band at all 101 transparency values and smooth fade at 5 densities")
}
