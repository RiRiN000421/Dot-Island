package com.example.nothingisland

/** UTF-16 ranges for Android spans. Preserve emoji keycaps and combining marks. */
internal object ExpandedText {
 enum class Face { TYPE, DOT, DEFAULT }
 fun runs(s:String,prose:Boolean=false,emit:(Int,Int,Face)->Unit){
  var face=Face.DEFAULT
  var start=0
  var i=0
  while(i<s.length){
   val cp=s.codePointAt(i)
   val end=i+Character.charCount(cp)
   val next=when{
    Character.isDigit(cp)->if(s.getOrNull(end)=='\uFE0F'||s.getOrNull(end)=='\u20E3')Face.DEFAULT else if(prose)Face.TYPE else Face.DOT
    Character.isLetter(cp)&&Character.UnicodeScript.of(cp)==Character.UnicodeScript.LATIN->Face.TYPE
    Character.getType(cp)==Character.NON_SPACING_MARK.toInt()->face
    else->Face.DEFAULT
   }
   if(next!=face){
    if(face!=Face.DEFAULT)emit(start,i,face)
    start=i;face=next
   }
   i=end
  }
  if(face!=Face.DEFAULT)emit(start,i,face)
 }
}
