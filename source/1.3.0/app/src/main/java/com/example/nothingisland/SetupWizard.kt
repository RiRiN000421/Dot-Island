package com.example.nothingisland

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable internal fun SetupWizard(step:Int, change:(Int)->Unit, locale:String, overlay:Boolean, listener:Boolean, touch:Boolean, bt:Boolean, phone:Boolean, openBt:()->Unit, openPhone:()->Unit, openOverlay:()->Unit, openListener:()->Unit, openTouch:()->Unit, finish:()->Unit){
 fun tr(j:String,e:String)=if(locale.startsWith("ja"))j else IslandLanguages.translate(locale,e)
 fun granted(p:Int)=when(p){1->overlay;2->listener;3->touch;4->bt;5->phone;else->true}
 val colors=MaterialTheme.colorScheme
 val permission=step in 1..5
 Column(Modifier.fillMaxSize().padding(horizontal=12.dp,vertical=16.dp),horizontalAlignment=Alignment.CenterHorizontally){
  if(permission){
   Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
    TextButton(onClick={change(step-1)}){Text(tr("戻る","Back"))}
    Spacer(Modifier.weight(1f))
    Text("${step+1} / 7",color=colors.onSurfaceVariant)
   }
  }
  Box(Modifier.weight(1f).fillMaxWidth(),contentAlignment=Alignment.Center){
   Crossfade(targetState=step,label="setup"){p->
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal=8.dp,vertical=16.dp),horizontalAlignment=Alignment.CenterHorizontally){
     val title=when(p){
      0->"Welcome to\nDot Island"
      1->tr("他のアプリの上に表示","Display over other apps")
      2->tr("通知へのアクセス","Notification access")
      3->tr("ユーザー補助","Accessibility")
      4->tr("付近のデバイス（任意）","Nearby devices (optional)")
      5->tr("電話の状態（任意）","Phone state (optional)")
      else->tr("セットアップ完了","Setup complete")
     }
     Text(title,fontSize=if(p==0)36.sp else 28.sp,lineHeight=if(p==0)44.sp else 36.sp,textAlign=TextAlign.Center)
     if(p in 1..5){
      Spacer(Modifier.height(24.dp))
      val detail=when(p){
       1->tr("Islandを画面上部に表示するために、この権限を許可してください。","Allow this permission to show the Island at the top of your screen.")
       2->tr("音楽の再生状況やアプリからの通知をIslandに表示するために、この権限を許可してください。","Allow this permission to show music playback and app notifications on the Island.")
       4->tr("Bluetoothイヤホンなどが接続されたときに、機器名をIslandに表示します。","Show the device name when Bluetooth headphones or other devices connect.")
       5->tr("通常電話の着信中はIslandを大きく表示し、応答や終了を検出します。通話履歴は読みません。","Keep the Island expanded while the phone rings. Call history is not read.")
       else->tr("Islandのタップやスワイプなどの操作を有効にするために、この権限を許可してください。","Allow this permission to enable taps and swipes on the Island.")
      }
      Text(detail,fontSize=16.sp,lineHeight=25.sp,textAlign=TextAlign.Center,color=colors.onSurfaceVariant)
      if(granted(p)){
       Spacer(Modifier.height(16.dp))
       Text(tr("設定済み","Enabled"),style=MaterialTheme.typography.labelLarge)
      }
     }
    }
   }
  }
  val ready=granted(step)
  Button(modifier=Modifier.fillMaxWidth().heightIn(min=56.dp),onClick={
   when{
    step==6->finish()
    ready->change(step+1)
    step==1->openOverlay()
    step==2->openListener()
    step==3->openTouch()
    step==4->openBt()
    else->openPhone()
   }
  }){
   Text(when{
    !permission->tr("はじめる","Get started")
    ready->tr("次へ","Next")
    step>=4->tr("許可をリクエスト","Request permission")
    else->tr("設定を開く","Open settings")
   },fontSize=18.sp)
  }
  if(permission){
   if(!ready)TextButton(onClick={change(step+1)}){Text(tr("後で設定する","Set up later"))}
   else Spacer(Modifier.height(48.dp))
  }
 }
}

internal fun releaseHistory(ja:Boolean)=listOf(
  Triple("1.3.0",130,if(ja)"着信時は左の赤いボタンで拒否、右の緑のボタンで応答できます。LINEで直接操作できない場合は「通知欄を開く」または「LINEを開く」を表示します。↗ は元のアプリでの操作です。展開したIslandを左右にスワイプすると、その項目だけを一時的に隠せます。常時表示の左右にアプリを割り当てられます。デザイン設定でショートカットをオンにしてください。カメラ下のコンパクト表示を従来の配置に戻しました。通知は1回タップで展開、もう一度タップでアプリを開きます。" else "Decline on the left (red) or answer on the right (green). For LINE, use the notification shade or app if direct controls are unavailable. Swipe an expanded Island left or right to hide that activity temporarily. Assign left and right app shortcuts under Always show Island in Design. Restored the classic Compact layout below the camera. Tap a notification to preview it, then tap again to open its app."),
  Triple("1.2.1",121,if(ja)"DiscordやLINEなどの通知は、1回タップすると内容を表示し、展開した通知をもう一度タップするとアプリが開きます。サブIslandも同じ操作です。" else "Tap a notification once to preview it, then tap the expanded notification to open its app. This also works on secondary Islands."),
  Triple("1.2.0",120,if(ja)"ヨルシカ、Netflix、メルカリ、少年ジャンプ＋、Grokなど21アプリの通知に対応しました。LINE MUSICとAmazon Musicは通知と再生表示を個別に設定できます。通知のタップでアプリを開き、縮小中のメイン通知は長押しでプレビューできます。曲名・アーティスト名・メッセージの数字をNTypeに揃えました。" else "Added notifications from 21 apps including Netflix, Prime Video, Grok and Muse. LINE MUSIC and Amazon Music now have separate controls for notifications and playback display. Tap a notification to open its app or hold the main compact notification to preview it. Numbers in track names, artists and messages now use NType."),
  Triple("1.1.1",111,if(ja)"ホームからユーザー補助の状態を確認し、設定を開けるようになりました。「アップデートを確認」もホームに追加しました。" else "Check accessibility status, open accessibility settings and check for updates directly from the home screen."),
  Triple("1.1.0",110,if(ja)"コンパクトサイズを選ぶと「カメラと一体化」が表示されます。オフにすると、カメラの下に従来の横長プレーヤーを表示します。再生時間と総時間も見やすくしました。" else "Select Compact size to reveal the camera integration switch. Turn it off to use the classic wide player below the camera. Elapsed and total times are easier to read."),
  Triple("1.0.9",109,if(ja)"Compactをカメラと一体化するか、カメラの下に表示するか選べます。曲名とアーティスト名を大きくし、行間と再生バーまでの余白を詰めました。" else "Choose whether Compact appears around or below the camera. Compact now uses larger track and artist text with tighter spacing above the progress bar."),
  Triple("1.0.8",108,if(ja)"Compactの曲情報を下げ、再生時間と操作ボタンを同じ段に配置しました。下段の角丸アイコンを少し四角くしました。" else "Compact now places track details lower and times beside playback controls. Rounded secondary icons have slightly squarer corners."),
  Triple("1.0.7",107,if(ja)"Compactのジャケットと下段のサブIslandの角丸を外枠に合わせました。SoundCloudのジャケット画像の取得方法を追加しました。" else "Matched Compact artwork and secondary tile corners to the Island and added more SoundCloud cover sources."),
  Triple("1.0.6",106,if(ja)"SoundCloudを音楽アプリ一覧に追加しました。\nCompactはジャケットの右に曲情報と操作をまとめ、Dynamicはジャケットの横に曲名とアーティスト名を揃えました。" else "Added SoundCloud to the music app list.\nCompact now groups info and controls beside the cover. Dynamic aligns track and artist next to the cover."),
  Triple("1.0.5",105,if(ja)"IslandのChatGPT通知をタップすると、縮小表示からも直接ChatGPTを開けるようにしました。" else "Tap a ChatGPT notification to open ChatGPT directly, even from the compact Island."),
  Triple("1.0.4",104,if(ja)"常時表示で音楽を再開した際、Islandが黒いままになる問題に対処しました。\n「デザイン」で常時表示を選べます。待機中の長押しで設定が開きます。\nGitHubの更新確認と通知は初期設定でオンです。ダウンロードは手動です。" else "Improved music recovery after standby.\nEnable Always show Island in Design. Hold the idle Island to open settings.\nDaily GitHub checks are enabled by default. Downloads remain manual."),
  Triple("1.0.3",103,if(ja)"「デザイン」で「Islandを常に表示」をオンにできます。待機中に長押しするとデザイン設定が開きます。\n約1日1回、GitHubで更新を確認して通知します。初期設定はオンです。ダウンロードは手動です。\n更新後の初回起動時に変更内容を表示します。" else "Turn on Always show Island in Design. Hold the empty Island to open Design.\nDaily GitHub update checks are on by default. Downloads remain manual.\nSee what changed on first launch after an update."),
  Triple("1.0.2",102,if(ja)"システム設定から更新の確認とダウンロードができるようになりました。イヤホンの残量表示も調整しました。" else "Check and download updates in System settings. Improved earphone battery spacing."),
  Triple("1.0.1",101,if(ja)"イヤホンのバッテリー残量が右端に寄る問題を修正しました。" else "Fixed earphone battery percentages appearing too close to the right edge."),
  Triple("1.0.0",100,if(ja)"初の一般公開版。音楽、着信、充電、アプリの通知を画面上部にまとめて表示します。" else "First public release. Music, calls, charging and notifications at the top of your screen."),Triple("Beta 0.7.7",95,if(ja)"通知対応アプリを5つ追加。ゲームとAIの通知表示を整理し、フィードバックを一本化しました。" else "Five more notification apps, simpler icons and a single feedback form."),Triple("Beta 0.7.6",94,if(ja)"ホームから要望や不具合をメールで報告できます。イヤホンの形を調整しました。" else "Send feedback from Home. Updated earbud silhouette."),Triple("Beta 0.7.5",93,if(ja)"イヤホンのアイコンを共通のシルエットに統一。" else "Use the same silhouette for all earbuds."),Triple("Beta 0.7.4",92,if(ja)"左上カメラの配置と独自のイヤホンアイコンを追加。" else "Top-left camera layout and new earbud icons."),Triple("Beta 0.7.3",91,if(ja)"アラームのスイッチを復元。一時優先を整理し、メール招待によるテスターモードを追加。" else "Alarm toggle, grouped notifications and invited tester mode."),Triple("Beta 0.7.2",90,if(ja)"優先順位を8項目に整理。対応アプリの検索とホームからの不具合報告を追加。" else "Streamlined priority settings, app search and faster access to tester feedback."),Triple("Beta 0.7.1",89,if(ja)"アプリ別の表示スイッチを対応アプリ一覧に移動。未対応アプリの一括表示を廃止。" else "Moved per-app switches to Supported apps. Removed the catch-all notification option."),Triple("Beta 0.7.0",88,if(ja)"設定画面を標準に統一。11アプリの通知を追加。X・TikTok・TikTok LiteはDMのみ。" else "Standard settings UI and 11 new apps. DMs only for X, TikTok and TikTok Lite."),Triple("Beta 0.6.9",87,if(ja)"Liquid Glassのスイッチと選択部分、戻る・検索ボタンに触れたときの変形と反射を追加。" else "Responsive Liquid Glass switches, selectors and navigation controls."),Triple("Beta 0.6.8",86,if(ja)"アプリのデザインをシステム設定に移動。画面共有機能を削除。" else "Moved app style to System settings and removed screen sharing."),Triple("Beta 0.6.7",85,if(ja)"設定一覧を整理し、検索と戻るボタンに背景の屈折を追加。" else "Grouped settings, section search and refractive navigation controls."),Triple("Beta 0.6.6",84,if(ja)"アプリのデザインにLiquid Glassを追加。反射用の写真をサブアイコンの縁にも表示。" else "Liquid Glass for settings and custom photo reflections on sub-icon rims."),Triple("Beta 0.6.5",83,if(ja)"0.6.4で拡大・縮小が最初のフレームで止まる不具合を修正。" else "Fix opening and closing getting stuck on the first frame in 0.6.4."),Triple("Beta 0.6.4",82,if(ja)"拡大・縮小時の横ずれを抑え、カメラから滑らかに広がるよう調整。" else "Steadier window handoff and smoother expansion from the camera."),Triple("Beta 0.6.3",81,if(ja)"カメラを中心に中身ごと拡大・縮小し、横方向の揺れを抑えました。" else "Camera-anchored expansion with a vertical settle."),Triple("Beta 0.6.2",80,if(ja)"拡大時のぼかしの先走りを修正。開閉の動きと途中で閉じる操作を改善。" else "Synchronised glass blur, smoother motion and reversible expansion."),Triple("Beta 0.6.1",79,if(ja)"LINE・Discord・Instagram の拡大通知に相手の画像と本文を表示。横向きライト調節とイヤホン別のアイコンに対応。" else "Chat previews with sender photos, a horizontal flashlight beam and distinct earbud silhouettes."),Triple("Beta 0.6.0",78,if(ja)"イヤホンとライトを Island 内で操作。ジャケットの反射と開閉の動きを調整。空白タップで縮小、ジャケットから再生アプリを開けます。" else "Dedicated earphone and light controls, smoother motion, edge reflections and artwork shortcuts."),Triple("Beta 0.5.9",77,if(ja)"イヤホン残量と音声出力、ライトの明るさ、ダウンロード進捗に対応。ジャケットをサブアイコンにも反映。" else "Headset battery, audio output, torch strength, download progress and album reflections on secondary tiles."),Triple("Beta 0.5.8",76,if(ja)"Liquid Glass のサブアイコンの背景を少し濃くして、明るい画面でも見やすくしました。" else "Slightly darkened secondary glass tiles for better contrast on bright screens."),Triple("Beta 0.5.7",75,if(ja)"カメラ付近の濃い黒を残し、ガラスへのグラデーションを上から下端まで広げました。" else "Kept the camera surround dark and extended the glass fade to the bottom edge."),Triple("Beta 0.5.6",74,if(ja)"カメラ中央の丸い影をなくし、上辺全体からガラスへ均一にグラデーション。" else "Replaced the dark camera spot with an even fade across the top edge."),Triple("Beta 0.5.5",73,if(ja)"拡大表示の英字をNType、数字をNdotに統一。カメラ周囲は透明度にかかわらず黒を維持。" else "Expanded text uses NType for Latin letters and Ndot for digits, with a dark camera surround even at maximum transparency."),Triple("Beta 0.5.4",72,if(ja)"イヤホンの表示を、まっすぐな軸と丸いヘッドの白いアイコンに統一。" else "Monochrome earbud icon with round earpieces and straight stems."),Triple("Beta 0.5.3",71,if(ja)"イヤホンのアイコンを刷新。消音・バイブ・着信音とライトの変化を表示。開閉時の残像を軽減し、描画ペースの目安を追加。" else "New earbud icon, ringer and flashlight animations, cleaner transitions and draw rate estimates."),Triple("Beta 0.5.2",70,if(ja)"ガラスの内側の黒い影を削除。開閉の出だしと止まり際をなめらかに調整。" else "Removed the dark inner rim and softened opening and closing motion."),Triple("Beta 0.5.1",69,if(ja)"拡大時の上と左右の余白を統一し、端末の角に沿うよう調整。開閉時の描画負荷を軽減。" else "Aligned expanded corners and margins with the display and reduced transition work."),Triple("Beta 0.5.0",68,if(ja)"ガラスの光とぼかしを刷新。画面共有なしでジャケットや指定した画像を縁に映す機能を追加。" else "Layered glass with touch lighting and optional local image refraction."),Triple("Beta 0.4.19",67,if(ja)"端末の角丸に合わせた拡大表示、サブアイコンの背景ぼかし、ガラスの縁の屈折と光を調整。" else "Display corner matching, frosted secondary icons, refraction and continuous edge lighting."),Triple("Beta 0.4.18",66,if(ja)"Liquid Glassのグラデーションと下端の光を調整。傾きに応じた反射と半透明の再生バーを追加。" else "Smoother glass gradient, softer colors, tilt reflections and a frosted seek track."),Triple("Beta 0.4.17",65,if(ja)"初期のLiquid Glassを復元。対応端末で画面共有なしの背景ぼかしを追加。" else "Original Liquid Glass and native window blur on supported devices."),Triple("Beta 0.4.16",64,if(ja)"上部の黒と縁の発色を強化。画面共有時のぼかしと屈折、設定プレビューを修正。" else "Stronger upper shading and rim. Updated live blur, lens distortion and preview."),Triple("Beta 0.4.15",63,if(ja)"Liquid Glassの黒をカメラ周辺に絞り、色の反射を細い縁に変更。透明度の調整範囲を拡大。" else "Clearer glass, localized camera shading and a finer rim."),Triple("Beta 0.4.14",62,if(ja)"Liquid Glassの透明度・ぼかし調整と屈折プレビュー、任意の画面共有を追加。音楽の自動非表示を廃止。" else "Glass transparency, blur and optional live screen refraction. Removed automatic music hiding."),Triple("Beta 0.4.13",61,if(ja)"拡大時のLiquid Glass、着信表示の改善、接続時のカメラからの展開、初回の任意権限設定を追加。" else "Liquid Glass, call expansion, camera-origin Bluetooth animation and optional permissions during setup."),Triple("Beta 0.4.12",60,if(ja)"通常電話の着信状態とBluetooth音声出力の検出、表示テストを追加。" else "Cellular ringing and Bluetooth audio detection plus display tests."),Triple("Beta 0.4.11",59,if(ja)"Instagramとイヤホンに対応。着信中の拡大表示とBluetoothの自動展開を追加。" else "Instagram, headset indicators, pinned incoming calls and automatic Bluetooth panels."),Triple("Beta 0.4.10",58,if(ja)"展開時の角と充電の配置を調整。出現と消去の動きを統一し、展開中の切り替えを軽量化。" else "Rounded expanded panels, balanced charging layout, mirrored entry and exit, faster expanded switching."),Triple("Beta 0.4.9",57,if(ja)"消えるときのアニメーションを追加。展開時の背景を修正。タイマー・ストップウォッチ・マップの表示を休止。" else "Added exit motion, corrected expansion background and suspended timer, stopwatch and map overlays."),Triple("Beta 0.4.8",56,if(ja)"コンパクト音楽プレーヤーを独立表示。時計の一時停止・時間表示とマップの案内を調整。" else "Detached compact player, clock pause handling and navigation updates."),Triple("Beta 0.4.7",55,if(ja)"音楽の上余白と展開の弾力を調整。時計の時刻取得とマップのメートル表示を改善。" else "Compact music header, spring expansion, clock timing and metric navigation."),Triple("Beta 0.4.6",54,if(ja)"Google 時計の通知に対応。ナビの案内、左右の余白、カメラ位置での展開を改善。" else "Added Google Clock notifications and improved navigation, edge spacing and expansion at the camera."),Triple("Beta 0.4.5",53,if(ja)"カメラ周りの焼き付き防止移動を上下各2px以内に制限。" else "Limited vertical pixel shift around the camera to ±2 px."),Triple("Beta 0.4.4",52,if(ja)"Dot Islandに名称変更。サブのIslandが現れるときにも水滴の動きを追加。" else "Renamed to Dot Island. Added droplet motion when a second Island appears."),Triple("Beta 0.4.3",51,if(ja)"定期休止を廃止。サブのIslandが水滴のように中央に吸い込まれるアニメーションを追加。" else "Removed periodic breaks and added a liquid merge animation for the secondary Island."),Triple("Beta 0.4.2",50,if(ja)"表示切り替えアニメーションを追加。画面焼け対策の移動幅を広げ、音楽・充電の定期休止を追加。" else "Animated content switches, wider pixel shifts and periodic breaks for music and charging."),Triple("Beta 0.4.1",49,if(ja)"LINE・Discordの縮小表示で左にアプリ、右に相手やグループのアイコンを表示。" else "Compact LINE and Discord notifications show the app on the left and the sender or group on the right."),Triple("Beta 0.4.0",48,if(ja)"LINE・Discordの通話と新着通知、Google マップのナビ、Quick Shareの転送通知に対応。ジャケットの角丸を拡大中も維持。" else "Added LINE and Discord notifications and calls, Maps directions, Quick Share transfers and consistent album corners."),Triple("Beta 0.3.5",47,if(ja)"テスター専用タブに再生位置テスト、初期セットアップの再表示、ロック画面のプレビューをまとめました。" else "Grouped the seek test, setup replay and lock screen preview in the Tester tab."),Triple("Beta 0.3.4",46,if(ja)"初期セットアップの表示と権限の説明を整理。システム設定から何度でも見直せます。" else "Simplified setup and permission prompts. Revisit setup from System settings."),Triple("Beta 0.3.3",45,if(ja)"アプリ名を「Nothing Island」に統一。アイコンのBを外し、テーマに合わせた単色表示を維持しました。" else "Unified the app name as Nothing Island and removed the B badge while keeping themed icons."),Triple("Beta 0.3.2",44,if(ja)"ホーム画面のアイコンに単色表示用のロゴを追加。共存版は単色でもBマークを表示。" else "Added a themed launcher icon and retained the Side edition B cutout."),Triple("Beta 0.3.1",43,if(ja)"画面焼け対策の自動減光を廃止。縮小表示とロック画面の位置を1ピクセルずつ調整し、表記をIslandに統一。" else "Replaced automatic dimming with gradual pixel shifts and standardized the Island name."),Triple("Beta 0.3.0",42,if(ja)"アプリ内アップデート、画面焼け対策、再生バーの操作可否の自動切り替えを追加。" else "Private updates, screen protection and adaptive seek controls."),Triple("Beta 0.2.11",41,if(ja)"再生中のアプリの音楽サービスに接続してから再生位置を指定。動作診断で接続状態を確認できます。" else "Connect to the active music service before seeking and show connection state."),Triple("Beta 0.2.10",40,if(ja)"再生バーの送信方法を接続先に合わせて選択。通知アクセスの接続時に音楽を再検出。" else "Select supported seek commands and reconnect on notification access."),Triple("Beta 0.2.9",39,if(ja)"音楽操作にMedia3を導入。診断でIslandの現在位置と操作結果を分けて表示。" else "Media3 controls and separate live position and seek history."),Triple("Beta 0.2.8",38,if(ja)"再生位置を直接指定し、呼び出し後に確認を開始。標準通知との比較に対応。" else "Direct seek with post-call timing and comparison with system controls."),Triple("Beta 0.2.7",37,if(ja)"動作診断に曲の中央への移動テストを追加。再生位置の確認処理を修正。" else "Added a midpoint seek test and revised position checks."),Triple("Beta 0.2.6",36,if(ja)"一時停止後の表示時間と常時表示を追加。再生位置の指定を標準の操作に変更。" else "Added paused player timeout and always-show settings. Restored native seeking."),Triple("Beta 0.2.5",35,if(ja)"ロック画面のタップ表示を円形に変更。再生位置の指定と診断を更新。" else "Circular lock-screen touch feedback and revised seek handling."),Triple("Beta 0.2.4",34,if(ja)"音楽の拡大表示を調整。5×5の白いドット波形とシーク結果の表示を追加。" else "Refined player, white 5×5 dot meters and local seek status."),Triple("Beta 0.2.3",33,if(ja)"上下する白いドットを縮小時と拡大時に表示。音楽の再生位置を変更する処理を更新。" else "Bottom-aligned dot meters in both sizes and revised seek handling."),Triple("Beta 0.2.2",32,if(ja)"再生位置の反映待ち処理、ドット波形、コンパクト表示の配置を改善" else "Seek confirmation, dot meter and compact music layout"),Triple("Beta 0.2.1",31,if(ja)"ロック画面と拡大表示の音楽操作、再生バーのドラッグ処理を改善" else "Updated media controls and seeking on the lock screen and expanded Island"),Triple("Beta 0.2.0",30,if(ja)"Alpha09.8.8の変更をベータ版に反映。下段アイコンの並べ替え、タップによるパネル切り替え、拡大・縮小の動作を改善。" else "Includes Alpha09.8.8 improvements to icon reordering, tap-to-switch panels and expand/collapse motion."),Triple("Alpha09.8.8",29,if(ja)"下段アイコンのドラッグ終了処理を修正" else "Deferred secondary icon drag updates"),Triple("Alpha09.8.7",28,if(ja)"カメラ基準の共通座標で拡大・縮小を再設計\n中央位置の固定・軌道の修正" else "Unified camera-relative motion\nStable centre and corrected path"),Triple("Alpha09.8.6",27,if(ja)"カメラへの吸収と下方向への展開\n慣性・弾力を反映した切り替え" else "Camera absorption and downward expansion\nInertial transition and adjustable bounce"),Triple("Alpha09.8.5",26,if(ja)"選択式のデザイン設定\n双方向ドラッグ・サブアイコン並べ替え\nロック画面フォント統一\n拡大縮小時の描画改善" else "Radio selection for design\nBidirectional drag and icon reorder\nLock player fonts\nTransition rendering improvements"),Triple("Alpha09.8.4",25,if(ja)"音楽の表示スタイル切り替え\nサブアイコンとドラッグ操作\n充電表示幅の調整" else "Music layout options\nSecondary icons and drag switching\nAutomatic battery width"),Triple("Alpha09.8.3",24,if(ja)"拡大表示の横幅調整\n充電表示の改善\nBluetoothアイコンの小型化\nセットアップのチェックアイコン刷新" else "Adjusted expanded width\nRedesigned charging panel\nSmaller Bluetooth icons\nNew setup check icon"),Triple("Alpha09.8.2",23,if(ja)"拡大表示の横幅拡大\n再生バーの端の描画修正\n初回セットアップ刷新\n変更履歴・多言語化の基盤追加" else "Wider expanded panels\nSeek thumb clipping fix\nNew onboarding\nHistory and localization foundation"),Triple("Alpha09.8.1",22,if(ja)"Bluetooth表示・角丸の改善\nホーム画面と更新確認の改善\nメール報告の追加\n時計・マップ対応の一時停止" else "Bluetooth and corner improvements\nHome and update screens\nEmail feedback\nPaused clock and map support"),Triple("Alpha09.8",21,if(ja)"フォント・音楽プレーヤー・設定画面の改善" else "Font, music player and settings improvements"),Triple("Alpha09.7",19,if(ja)"優先順位・設定画面の改善" else "Priority and settings improvements"))
@Composable internal fun HistoryPanel(ja:Boolean){
 releaseHistory(ja).forEach{(version,build,notes)->Card(Modifier.fillMaxWidth()){Column(Modifier.padding(16.dp)){Text(version,fontSize=20.sp);Text("Build $build",color=MaterialTheme.colorScheme.onSurfaceVariant);Spacer(Modifier.height(12.dp));notes.lines().forEach{Text("• $it")}}};Spacer(Modifier.height(10.dp))}
}
