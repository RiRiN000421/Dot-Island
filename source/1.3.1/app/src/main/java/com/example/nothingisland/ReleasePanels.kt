package com.example.nothingisland

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.BackHandler
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.saveable.rememberSaveable
import android.content.ClipData
import android.content.ClipboardManager

private const val SUPPORT_EMAIL = "dotdot000101@gmail.com"
@Composable internal fun FeedbackPanel(ja:Boolean,close:()->Unit) {
 val context=LocalContext.current
 fun tr(j:String,e:String)=if(ja)j else e

 var title by rememberSaveable { mutableStateOf("") }
 var detail by rememberSaveable { mutableStateOf("") }
 var device by rememberSaveable { mutableStateOf(false) }
 var status by rememberSaveable { mutableStateOf("") }
 var returned by rememberSaveable { mutableStateOf(false) }
 var done by rememberSaveable { mutableStateOf(false) }
 val mail=rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()){
  returned=true
 }
 if(done){
  Card(Modifier.fillMaxWidth(),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface)){
   Column(Modifier.padding(24.dp),verticalArrangement=Arrangement.spacedBy(16.dp)){
    Text("✓",style=MaterialTheme.typography.displayMedium)
    Text(tr("送信ありがとうございました","Thanks for sending feedback"),style=MaterialTheme.typography.titleLarge)
    Text(tr("いただいた内容は、Dot Islandの改善に役立てます。","Your feedback helps improve Dot Island."))
    Button(onClick=close,modifier=Modifier.fillMaxWidth()){Text(tr("完了","Done"))}
   }
  }
  return
 }
 if(returned){
  BackHandler { returned=false }
  AlertDialog(onDismissRequest={returned=false},
   title={Text(tr("メールを送信しましたか？","Did you send the email?"))},
   text={Text(tr("まだ送信していない場合は、入力内容を残して編集に戻れます。","You can return to your draft if you haven’t sent it."))},
   confirmButton={TextButton(onClick={returned=false;done=true;title="";detail="";device=false}){Text(tr("送信しました","I sent it"))}},
   dismissButton={TextButton(onClick={returned=false}){Text(tr("編集に戻る","Edit draft"))}})
 }
 OutlinedTextField(title,{title=it},modifier=Modifier.fillMaxWidth(),label={Text(tr("タイトル","Title"))},singleLine=true)
 OutlinedTextField(detail,{detail=it},modifier=Modifier.fillMaxWidth(),label={Text(tr("内容","Details"))},minLines=5)
 Row(Modifier.fillMaxWidth().padding(vertical=12.dp),verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){Text(tr("端末情報を含める","Include device information"),Modifier.weight(1f));Switch(device,{device=it})}
 Text(tr("メールアプリで内容を確認して送信してください。画像はメールアプリで添付できます。","Review and send in your email app. Attach images there if desired."))
 Text(tr("宛先　","To  ")+SUPPORT_EMAIL)
 Button(modifier=Modifier.fillMaxWidth(),enabled=title.isNotBlank()&&detail.isNotBlank(),onClick={
  val subject="[Dot Island] $title"
  val body=detail+if(device) "\n\nDevice: ${Build.MANUFACTURER} ${Build.MODEL}\nAndroid: ${Build.VERSION.RELEASE}\nDot Island: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})" else ""
  val uri=Uri.parse("mailto:$SUPPORT_EMAIL?subject=${Uri.encode(subject)}&body=${Uri.encode(body)}")
  runCatching{status="";mail.launch(Intent(Intent.ACTION_SENDTO,uri))}.onFailure{status=tr("メールアプリを開けませんでした。内容をコピーして上記の宛先に送信できます。","Unable to open an email app.")}
 }){Text(tr("メールアプリを開く","Open email app"))}
 if(status.isNotEmpty())Text(status)
 TextButton(onClick={
  val message=title+"\n\n"+detail
  context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Dot Island",message))
  status=tr("タイトルと内容をコピーしました。","Title and details copied.")
 }){Text(tr("内容をコピー","Copy feedback"))}
}

