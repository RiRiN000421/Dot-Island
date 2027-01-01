package com.example.nothingisland
fun main(){
 check(ChatPolicy.matchCover("Artist - Track","Track",true,true))
 check(ChatPolicy.matchCover("Track"," track ",false,false))
 check(!ChatPolicy.matchCover("Track","Track",true,false))
 check(!ChatPolicy.matchCover("Track 2","Track 1",true,true))
 check(!ChatPolicy.matchCover(null,"Track",false,false))
 check(ChatPolicy.soundImageUrl("https://i1.sndcdn.com/artworks-123-large.jpg"))
 for(url in listOf("http://i1.sndcdn.com/a","https://i1.sndcdn.com.other.net/a","https://example.com/a","https://user@i1.sndcdn.com/a","file:///a"))
  check(!ChatPolicy.soundImageUrl(url))
 println("PASS SoundCloud cover session, track and origin checks")

 run{
  val pkg="com.openai.chatgpt"
  val key="notice:1"
  check(!ChatPolicy.canOpenFromPreview("music",false,key,key))
  for(kind in ChatPolicy.byKind.keys+listOf("line","discord","instagram")){
   val source=checkNotNull(ChatPolicy.appPackage(kind))
   check(!ChatPolicy.canOpenFromPreview(kind,false,key,null))
   check(!ChatPolicy.canOpenFromPreview(kind,false,key,"notice:2"))
   check(ChatPolicy.canOpenFromPreview(kind,false,key,key))
   check(!ChatPolicy.canOpenFromPreview(kind,true,key,key))
   check(ChatPolicy.matchesChatTarget(kind,source,source,42,42,true))
   check(!ChatPolicy.matchesChatTarget(kind,source,source,42,43,true))
   check(!ChatPolicy.matchesChatTarget(kind,source,"other",42,42,true))
   check(!ChatPolicy.matchesChatTarget(kind,source,source,42,42,false))
  }
  println("PASS preview before notification dispatch for 40 apps")
  check(ChatPolicy.matchesChatTarget("chatgpt",pkg,pkg,42,42,true))
  check(!ChatPolicy.matchesChatTarget("chatgpt",pkg,pkg,42,43,true))
  check(!ChatPolicy.matchesChatTarget("chatgpt",pkg,"other",42,42,true))
  check(!ChatPolicy.matchesChatTarget("chatgpt","other","other",42,42,true))
  check(!ChatPolicy.matchesChatTarget("chatgpt",pkg,pkg,42,42,false))
  println("PASS ChatGPT direct tap, call exclusion, stale notification and creator checks")
 }
 val keys=setOf("call","unlock","alarm","download","music","charging","bluetooth")
 for(seed in 0..99){
  val previous=ChatPolicy.priorityOrder(null).shuffled(kotlin.random.Random(seed))
  val saved=previous.joinToString(",")
  val rows=ChatPolicy.visibleOrder(saved)
  check(rows.size==7 && rows.toSet()==keys)
  val changed=ChatPolicy.saveOrder(saved,rows.reversed())
  check(ChatPolicy.visibleOrder(changed)==rows.reversed())
  val after=ChatPolicy.priorityOrder(changed)
  for(i in previous.indices)if(ChatPolicy.fixed(previous[i]))check(after[i]==previous[i])
  check(ChatPolicy.saveOrder(saved,rows.drop(1))==saved)
 }
 println("PASS 100 priority permutations with all 19 notification apps hidden and preserved")
 check(ChatPolicy.boostKey("quickshare")=="boost_quickshare")
 for(kind in ChatPolicy.byKind.keys+setOf("line","discord","instagram"))check(ChatPolicy.boostKey(kind)=="boost_notifications")
 println("PASS seven reorderable events, Quick Share separated, all supported notification boosts grouped")
 val old="discord,notification,line,alarm,line,unknown,instagram,call"
 val new=ChatPolicy.priorityOrder(old)
 check(new.take(5)==listOf("discord","line","alarm","instagram","call"))
 check(new==ChatPolicy.priorityOrder(new.joinToString(",")))
 check("notification" !in new && new.toSet()==ChatPolicy.priorityOrder(null).toSet())
 check(new.filter{ChatPolicy.inAppList(it)}.toSet()==ChatPolicy.byKind.keys+setOf("discord","line","instagram","alarm","quickshare"))
 check(ChatPolicy.mediaKey("com.spotify.music")!=ChatPolicy.mediaKey("com.apple.android.music"))
 println("PASS existing priority migration, removed generic notifications, per-app switches")

 check(ChatPolicy.apps.size==37 && ChatPolicy.byPackage.size==37 && ChatPolicy.byKind.size==37)
 check(ChatPolicy.apps.filter{it.dmOnly}.map{it.kind}.toSet()==setOf("xdm","tiktokdm","tiktoklitedm"))
 val appOnly=setOf("holodreams","holojan","bluearchive","pjsekai","chatgpt","gemini","claude","youtube","twitch","nicovideo","yorushika","netflix","amazonshopping","primevideo","mercari","linemusic","amazonmusic","jumpplus","piccoma","linemanga","magapoke","comicdays","mangaup","grok","muse")
 check(ChatPolicy.apps.filterNot{ChatPolicy.showsAvatar(it.kind)}.map{it.kind}.toSet()==appOnly)
 for(kind in appOnly){
  check(ChatPolicy.candidates(kind,false,false,null,"sender","large","person").isEmpty())
 }
 println("PASS 25 icon-only apps, no fallback avatars")
 for(app in ChatPolicy.apps){
  check(ChatPolicy.appPackage(app.kind)==app.pkg && ActivityHints.handles(app.pkg))
  check(ChatPolicy.isChat(app.kind))
  fun parse(category:String?,channel:String,conversation:Boolean=false)=ActivityHints.classify(
   app.pkg,category,channel,false,"DM","private body","",0,0,true,conversation=conversation)
  val regular=parse("social","general")
  if(app.dmOnly){
   check(regular==null && parse("msg","default")==null)
   for(channel in listOf("likes","mentions","LIVE","tweet_reply","おすすめ","コメント","フォロー","repost","post_likes")){
    check(parse("msg",channel,true)==null)
   }
   for(channel in listOf("direct_messages","account_123_dm","ダイレクトメッセージ","im_message")){
    check(parse("msg",channel)?.kind==app.kind)
    check(parse("call",channel)==null)
   }
   check(parse("msg","default",true)?.kind==app.kind)
  }else check(regular?.kind==app.kind && regular.temporary && !regular.detail.contains("private body"))
  check(parse("transport","default")==null)
  if(app.kind in setOf("amazonmusic","linemusic")){
   check(ChatPolicy.mediaKey(app.pkg)!=app.kind)
   check(!ChatPolicy.accepts(app,null,"playback",true,false))
  }
 }
 println("PASS 37 apps, package lookup, DM-only channels, public posts and ambiguous notifications")
 for(kind in listOf("line","instagram","discord")){
  check(ChatPolicy.appPackage(kind)!=null)
  check(ChatPolicy.candidates(kind,true,false,null,"sender","group",null).first()=="sender")
 }
 check(ChatPolicy.preview("最新","長文","短文",null)=="最新")
 check(ChatPolicy.preview(null,"   "," hello ",null)=="hello")
 check(ChatPolicy.preview(null,null,null,"last")=="last")
 check(ChatPolicy.preview(null,null,null,null)==null)
 check(ChatPolicy.preview("x".repeat(500),null,null,null)?.length==320)
 println("PASS chat preview, sender priority and missing content")
 fun options(kind:String,g:Boolean,c:Boolean)=ChatPolicy.candidates(kind,g,c,"caller","sender","thread","person")
 check(options("line",false,false).first()=="sender")
 check(options("line",true,false)==listOf("sender","thread"))
 check(options("discord",true,false)==listOf("sender","thread"))
 check(options("discord",false,false).first()=="sender")
 check(options("discord",false,true).first()=="caller")
 check(options("line",true,true).first()=="caller")
 check(options("music",false,false).isEmpty())
 check(ChatPolicy.candidates<String>("line",false,false,null,null,null,null).isEmpty())
 check(ChatPolicy.candidates("discord",true,false,null,"sender",null,null)==listOf("sender"))
 check(ChatPolicy.candidates("line",false,false,null,"sender","sender",null).size==1)
 println("PASS chat icons: LINE, Discord, groups, calls, empty and duplicate sources")
}
