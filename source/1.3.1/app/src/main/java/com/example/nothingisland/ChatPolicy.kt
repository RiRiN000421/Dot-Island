package com.example.nothingisland

internal object ChatPolicy {
 data class App(val kind:String,val pkg:String,val jaName:String,val enName:String=jaName,val dmOnly:Boolean=false,val avatar:Boolean=true){
  fun name(ja:Boolean)=if(ja)jaName else enName
  fun label(ja:Boolean)=name(ja)+if(dmOnly){if(ja)"（DMのみ）" else " (DMs only)"}else ""
 }
 val apps=listOf(
  App("holoplus","com.cover_corp.holoplus","ホロプラス","holoplus"),
  App("whatsapp","com.whatsapp","WhatsApp"),
  App("snapchat","com.snapchat.android","Snapchat"),
  App("kakao","com.kakao.talk","KakaoTalk"),
  App("gmessages","com.google.android.apps.messaging","Google メッセージ","Google Messages"),
  App("xdm","com.twitter.android","X",dmOnly=true),
  App("holodreams","game.qualiarts.hololive.dreams.jp","ホロライブドリームス","hololive Dreams",avatar=false),
  App("holojan","com.aiming.hololive.mahjong","ホロライブ麻雀 -ホロじゃん-","hololive Mahjong",avatar=false),
  App("bluearchive","com.YostarJP.BlueArchive","ブルーアーカイブ（ブルアカ）","Blue Archive",avatar=false),
  App("pjsekai","com.sega.pjsekai","プロジェクトセカイ（プロセカ）","Project SEKAI",avatar=false),
  App("chatgpt","com.openai.chatgpt","ChatGPT","ChatGPT",avatar=false),
  App("gemini","com.google.android.apps.bard","Gemini","Gemini",avatar=false),
  App("claude","com.anthropic.claude","Claude","Claude",avatar=false),
  App("threads","com.instagram.barcelona","Threads"),
  App("facebook","com.facebook.katana","Facebook"),
  App("bereal","com.bereal.ft","BeReal"),
  App("youtube","com.google.android.youtube","YouTube",avatar=false),
  App("twitch","tv.twitch.android.app","Twitch",avatar=false),
  App("nicovideo","jp.nicovideo.android","ニコニコ動画","Niconico",avatar=false),
  App("yorushika","com.yorushika.sp","ヨルシカ","Yorushika",avatar=false),
  App("netflix","com.netflix.mediaclient","Netflix",avatar=false),
  App("amazonshopping","com.amazon.mShop.android.shopping","Amazon ショッピング","Amazon Shopping",avatar=false),
  App("primevideo","com.amazon.avod.thirdpartyclient","Prime Video","Amazon Prime Video",avatar=false),
  App("mercari","com.kouzoh.mercari","メルカリ","Mercari",avatar=false),
  App("linemusic","jp.linecorp.linemusic.android","LINE MUSIC",avatar=false),
  App("amazonmusic","com.amazon.mp3","Amazon Music",avatar=false),
  App("jumpplus","com.access_company.android.sh_jumpplus","少年ジャンプ＋","Shonen Jump+",avatar=false),
  App("piccoma","jp.kakao.piccoma","ピッコマ","Piccoma",avatar=false),
  App("linemanga","jp.naver.linemanga.android","LINEマンガ","LINE Manga",avatar=false),
  App("magapoke","jp.co.kodansha.android.magazinepocket","マガポケ","Magazine Pocket",avatar=false),
  App("comicdays","jp.co.kodansha.comicdays","コミックDAYS","Comic DAYS",avatar=false),
  App("mangaup","com.square_enix.android_googleplay.mangaup_jp","マンガUP！","Manga UP!",avatar=false),
  App("grok","ai.x.grok","Grok",avatar=false),
  App("muse","com.facebook.aura","Muse from Meta",avatar=false),
  App("setlog","com.newchat.setlog","セットログ","setlog"),
  App("tiktokdm","com.zhiliaoapp.musically","TikTok",dmOnly=true),
  App("tiktoklitedm","com.ss.android.ugc.tiktok.lite","TikTok Lite",dmOnly=true)
 )
 val byKind=apps.associateBy{it.kind}
 val byPackage=apps.associateBy{it.pkg}
 private val direct=Regex("""(?:^|[^a-z])(?:dms?|direct[ _.-]*messag(?:e|es|ing)|private[ _.-]*messages?|im|im[ _.-]*messages?)(?:[^a-z]|$)|ダイレクトメッセージ|プライベートメッセージ""")
 private val publicChannel=Regex("""mention|repl(?:y|ies)|comment|retweet|repost|recommend|follow|likes?|promo|broadcast|(?:^|[^a-z])live(?:[^a-z]|$)|おすすめ|いいね|フォロー|コメント|返信|メンション|リポスト|ライブ配信""")
 fun accepts(app:App,category:String?,channel:String,ongoing:Boolean,conversation:Boolean):Boolean{
  if(category=="transport"||category=="call"||ongoing && category!="msg")return false
  if(!app.dmOnly)return true
  val id=channel.lowercase()
  if(publicChannel.containsMatchIn(id)||category in setOf("promo","missed_call","recommendation","service"))return false
  // Never infer a DM from a post's title, message body or CATEGORY_MESSAGE alone.
  return direct.containsMatchIn(id) || (category=="msg" && conversation)
 }
 fun inAppList(kind:String)=isChat(kind)||kind=="alarm"||kind=="quickshare"
 fun soundImageUrl(address:String):Boolean=runCatching{
  val u=java.net.URI(address)
  u.scheme=="https" && u.userInfo==null && u.port in listOf(-1,443) &&
   u.host in setOf("i1.sndcdn.com","i2.sndcdn.com","i3.sndcdn.com","i4.sndcdn.com")
 }.getOrDefault(false)
 fun matchCover(title:String?,notification:String?,hasToken:Boolean,sameToken:Boolean):Boolean{
  if(hasToken && !sameToken)return false
  fun key(s:String?)=s.orEmpty().trim().lowercase().replace(Regex("""\s+""")," ")
  val a=key(title);val b=key(notification)
  if(a.isEmpty() || b.isEmpty() || a=="soundcloud" || b=="soundcloud")return sameToken
  return a==b || (sameToken && (a.endsWith(" - "+b) || b.endsWith(" - "+a)))
 }
 fun mediaKey(pkg:String)="music_app_"+pkg
 const val defaults="call,unlock,alarm,quickshare,download,line,discord,instagram,music,charging,bluetooth"
 fun priorityOrder(saved:String?):List<String>{
  val supported=defaults.split(',')+byKind.keys
  return (saved.orEmpty().split(',').filter{it in supported}+supported).distinct()
 }
 fun canOpenFromPreview(kind:String,call:Boolean,key:String,expanded:String?)=
  isChat(kind) && !call && expanded==key
 fun matchesChatTarget(kind:String,source:String,creator:String?,posted:Long,current:Long,activity:Boolean)=
  isChat(kind) && source==appPackage(kind) && creator==source && posted==current && activity
 fun showsAvatar(kind:String)=isChat(kind) && byKind[kind]?.avatar!=false
 fun isChat(kind:String)=kind=="line"||kind=="discord"||kind=="instagram"||kind in byKind
 // Keep app positions in storage for upgrades, but only expose system events to drag/reorder.
 fun fixed(kind:String)=isChat(kind)||kind=="quickshare"
 fun boostKey(kind:String)=if(isChat(kind))"boost_notifications" else "boost_"+kind
 fun visibleOrder(saved:String?)=priorityOrder(saved).filterNot(::fixed)
 fun saveOrder(saved:String?,visible:List<String>):String{
  val full=priorityOrder(saved)
  val expected=full.filterNot(::fixed)
  if(visible.size!=expected.size || visible.toSet()!=expected.toSet())return full.joinToString(",")
  val next=visible.iterator()
  return full.joinToString(","){if(fixed(it))it else next.next()}
 }
 fun appPackage(kind:String)=when(kind){
  "line"->ActivityHints.LINE
  "discord"->ActivityHints.DISCORD
  "instagram"->ActivityHints.INSTAGRAM
  else->byKind[kind]?.pkg
 }
 fun preview(latest:CharSequence?,big:CharSequence?,regular:CharSequence?,line:CharSequence?):String?=
  listOf(latest,big,regular,line).firstOrNull{!it.isNullOrBlank()}?.toString()?.trim()?.take(320)
 // A conversation icon belongs to the thread. A message icon belongs to its sender.
 fun <T:Any> candidates(kind:String,group:Boolean,call:Boolean,caller:T?,sender:T?,thread:T?,person:T?):List<T>{
  if(!showsAvatar(kind))return emptyList()

  return listOfNotNull(
   if(call)caller else null,

   sender,
   if(!group)person else null,
   thread
  ).distinct()
 }
}
