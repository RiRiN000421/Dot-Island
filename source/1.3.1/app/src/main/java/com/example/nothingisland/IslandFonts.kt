package com.example.nothingisland
import android.graphics.Typeface
import android.graphics.fonts.SystemFonts
import android.os.Build
import android.text.SpannableString
import android.text.Spanned
import android.text.TextPaint
import android.text.style.MetricAffectingSpan
object IslandFonts {
 private val files by lazy {
  if(Build.VERSION.SDK_INT<29)emptyList() else runCatching{
   SystemFonts.getAvailableFonts().mapNotNull{it.file}.distinct().sortedBy{it.name}
  }.getOrDefault(emptyList())
 }
 private fun find(name:String,fallback:Typeface):Typeface {
  val matches=files.filter{it.name.lowercase(java.util.Locale.ROOT).filter{c->c.isLetterOrDigit()}.contains(name)}
  for(file in matches.sortedBy{when{
   it.name.contains("regular",true)->0
   it.name.contains("medium",true)->1
   else->2
  }}){
   runCatching{Typeface.createFromFile(file)}.getOrNull()?.let{return it}
  }
  return fallback
 }
 private class FaceSpan(private val face:Typeface):MetricAffectingSpan(){
  override fun updateMeasureState(p:TextPaint){p.typeface=face}
  override fun updateDrawState(p:TextPaint){p.typeface=face}
 }
 fun expanded(s:String,prose:Boolean=false):CharSequence{
  var result:SpannableString?=null
  ExpandedText.runs(s,prose){start,end,kind->
   val out=result?:SpannableString(s).also{result=it}
   val face=if(kind==ExpandedText.Face.DOT)dot() else type()
   out.setSpan(FaceSpan(face),start,end,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
  }
  return result?:s
 }
 private val typeface by lazy { find("ntype",Typeface.create("sans-serif-medium",Typeface.NORMAL)) }
 private val dots by lazy { find("ndot",Typeface.MONOSPACE) }
 fun type()=typeface
 fun dot()=dots
}
