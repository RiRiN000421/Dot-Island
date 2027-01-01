package com.example.nothingisland

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import kotlinx.coroutines.*

@Composable
internal fun UpdatePanel(ja:Boolean,checkOnOpen:Boolean=false) {
    val ctx=LocalContext.current
    val scope=rememberCoroutineScope()
    fun tr(j:String,e:String)=if(ja) j else e
    var offer by remember { mutableStateOf<PublicRelease?>(null) }
    var ready by rememberSaveable { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var progress by remember { mutableIntStateOf(-1) }
    var daily by remember { mutableStateOf(UpdateAlerts.enabled(ctx)) }
    var allowed by remember { mutableStateOf(UpdateAlerts.allowed(ctx)) }
    fun checkLatest(){
        if(busy)return
        busy=true
        message=""
        ready=""
        offer=null
        scope.launch {
            try {
                offer=withContext(Dispatchers.IO){PublicUpdates.latest()}
                if(offer==null) message=tr("新しいバージョンはありません。","No newer version available.")
            }catch(e:CancellationException){throw e}
            catch(_:Exception){message=tr("更新を確認できませんでした。しばらくしてから再度お試しください。","Could not check for updates. Please try again later.")}
            finally {busy=false}
        }
    }
    LaunchedEffect(checkOnOpen){
        if(checkOnOpen && ready.isEmpty())checkLatest()
    }
    fun setDaily(value:Boolean){
        message=if(UpdateAlerts.configure(ctx,value)) "" else tr("自動確認を設定できませんでした。","Could not schedule checks.")
        daily=UpdateAlerts.enabled(ctx)
    }
    val request=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){
        allowed=UpdateAlerts.allowed(ctx)
        if(allowed)setDaily(true)
        else message=tr("更新通知には通知の許可が必要です。","Allow notifications to receive updates.")
    }
    val settings=rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()){
        allowed=UpdateAlerts.allowed(ctx)
    }
    fun install(){
        if(!ctx.packageManager.canRequestPackageInstalls()){
            message=tr("インストールの許可が必要です。","Installation permission is required.")
            return
        }
        if(!ready.matches(Regex("""[0-9]+\.[0-9]+\.[0-9]+"""))) return
        val file=PublicUpdates.file(ctx,ready)
        if(!file.isFile){
            ready=""
            message=tr("もう一度ダウンロードしてください。","Please download again.")
            return
        }
        try {
            val uri=FileProvider.getUriForFile(ctx,ctx.packageName+".updates",file)
            ctx.startActivity(Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri,"application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
            message=""
        }catch(_:Exception){
            message=tr("インストール画面を開けませんでした。","Could not open the installer.")
        }
    }
    val permission=rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()){install()}
    Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(14.dp)){
        Text("Dot Island "+BuildConfig.VERSION_NAME,style=MaterialTheme.typography.headlineSmall)
        Text(tr("更新を確認すると GitHub に接続します。","Checking for updates connects to GitHub."))
        Card(Modifier.fillMaxWidth()){
            Column(Modifier.padding(16.dp)){
                Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){
                    Text(tr("更新を自動で確認","Check automatically"),Modifier.weight(1f))
                    Switch(checked=daily,onCheckedChange={ on ->
                        allowed=UpdateAlerts.allowed(ctx)
                        if(!on || allowed)setDaily(on)
                        else if(android.os.Build.VERSION.SDK_INT>=33 &&
                            ctx.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED)
                            request.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                        else message=tr("通知を許可してからオンにしてください。","Allow notifications first.")
                    })
                }
                Text(tr("約1日1回、GitHubで新版を確認して通知します。ダウンロードは手動です。","Check GitHub about once a day and notify me of new versions. Downloads are manual."),style=MaterialTheme.typography.bodyMedium)
                if(!allowed) TextButton(onClick={
                    val channel=ctx.getSystemService(android.app.NotificationManager::class.java)
                    val individual=channel.areNotificationsEnabled() && channel.getNotificationChannel(UpdateAlerts.CHANNEL)!=null
                    val intent=Intent(if(individual)Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS else Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE,ctx.packageName)
                        .putExtra(Settings.EXTRA_CHANNEL_ID,UpdateAlerts.CHANNEL)
                    try{settings.launch(intent)}catch(_:Exception){message=tr("通知設定を開けませんでした。","Could not open notification settings.")}
                }){Text(tr("通知設定を開く","Open notification settings"))}
            }
        }
        val release=offer
        if(ready.isNotEmpty()){
            Text(tr("検証済み","Verified")+" · Dot Island $ready")
            Text(tr("初回はこのアプリからのインストールを許可し、Androidの確認画面で更新してください。",
                "Allow installs from this app if prompted, then confirm the update in Android."))
            Button(onClick={
                if(ctx.packageManager.canRequestPackageInstalls()) install()
                else try {
                    permission.launch(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+ctx.packageName)))
                } catch(_:Exception) { message=tr("許可設定を開けませんでした。","Could not open settings.") }
            }){Text(tr("インストール","Install"))}
        }else if(release!=null){
            Text("Dot Island "+release.version+" · %.1f MB".format(release.size/1000000.0))
            if(busy){
                LinearProgressIndicator(progress={progress.coerceIn(0,100)/100f},modifier=Modifier.fillMaxWidth())
                Text(if(progress==100)tr("検証中…","Verifying…") else "$progress%")
            }else Button(onClick={
                busy=true
                message=""
                progress=0
                scope.launch {
                    try {
                        withContext(Dispatchers.IO){ PublicUpdates.download(ctx.applicationContext,release){progress=it} }
                        ready=release.version
                    } catch(e:CancellationException){throw e}
                    catch(_:Exception){ message=tr("ダウンロードまたは検証に失敗しました。再度お試しください。","Download or verification failed. Please retry.") }
                    finally { busy=false }
                }
            }){ Text(tr("ダウンロード","Download")) }
        }else if(busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        if(message.isNotEmpty()) Text(message)
        OutlinedButton(enabled=!busy,onClick=::checkLatest){Text(tr("更新を確認","Check for updates"))}
    }
}

@Composable internal fun UpdateWelcome(ja:Boolean,inSetup:Boolean,settings:()->Unit){
    val ctx=LocalContext.current
    val p=remember{ctx.getSharedPreferences("island",android.content.Context.MODE_PRIVATE)}
    val build=BuildConfig.VERSION_CODE
    var showing by rememberSaveable(build){ mutableStateOf(p.getInt("notes_seen_build",build)<build) }
    val permission=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){}
    fun finish(){
        p.edit().putInt("notes_seen_build",build).apply()
        showing=false
    }
    if(showing){
        val notes=remember(ja,build){releaseHistory(ja).firstOrNull{it.second==build}?.third}
        AlertDialog(
            onDismissRequest={finish()},
            title={Text(if(ja)"Dot Island "+BuildConfig.VERSION_NAME+" の更新内容" else "What’s new in Dot Island "+BuildConfig.VERSION_NAME)},
            text={Column(verticalArrangement=Arrangement.spacedBy(12.dp)){
                (notes ?: if(ja)"新しいバージョンに更新しました。" else "Update installed.").lines().forEach{Text(it)}
            }},
            confirmButton={TextButton(onClick={finish()}){Text(if(ja)"閉じる" else "Close")}},
            dismissButton={TextButton(onClick={
                p.edit().putBoolean("update_permission_asked",true).apply()
                finish()
                settings()
            }){Text(if(ja)"更新設定" else "Update settings")}}
        )
    }else if(!inSetup && android.os.Build.VERSION.SDK_INT>=33){
        LaunchedEffect(Unit){
            if(UpdateAlerts.enabled(ctx) && !p.getBoolean("update_permission_asked",false)){
                p.edit().putBoolean("update_permission_asked",true).apply()
                if(ctx.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED)
                    permission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
}
