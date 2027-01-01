package com.example.nothingisland

import android.app.*
import android.app.job.*
import android.content.*
import kotlinx.coroutines.*

internal object UpdateAlerts {
    const val ID=41732
    const val CHANNEL="dot_updates"
    const val KEY="daily_release_check"
    const val OPEN="io.github.ririn000421.dotisland.OPEN_UPDATES"
    private fun prefs(c:Context)=c.getSharedPreferences("island",Context.MODE_PRIVATE)
    fun enabled(c:Context)=prefs(c).getBoolean(KEY,true)
    fun allowed(c:Context):Boolean {
        val manager=c.getSystemService(NotificationManager::class.java)
        return manager.areNotificationsEnabled() &&
            manager.getNotificationChannel(CHANNEL)?.importance!=NotificationManager.IMPORTANCE_NONE
    }
    fun configure(c:Context,on:Boolean):Boolean {
        val scheduler=c.getSystemService(JobScheduler::class.java)
        val success=if(on) runCatching {
            scheduler.schedule(JobInfo.Builder(ID,ComponentName(c,UpdateJob::class.java))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPersisted(true).setPeriodic(86400000L).build())==JobScheduler.RESULT_SUCCESS
        }.getOrDefault(false) else {
            scheduler.cancel(ID)
            c.getSystemService(NotificationManager::class.java).cancel(ID)
            true
        }
        if(success)prefs(c).edit().putBoolean(KEY,on).apply()
        return success
    }
    fun restore(c:Context){
        if(enabled(c) && c.getSystemService(JobScheduler::class.java).getPendingJob(ID)==null) configure(c,true)
    }
    fun post(c:Context,version:String){
        val p=prefs(c)
        if(!enabled(c) || !allowed(c) || p.getString("alerted_version",null)==version)return
        val lang=p.getString("lang","system")
        val ja=if(lang=="system")java.util.Locale.getDefault().language=="ja" else lang?.startsWith("ja")==true
        val manager=c.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL,
            if(ja)"アプリの更新" else "App updates",NotificationManager.IMPORTANCE_DEFAULT))
        val intent=Intent(c,MainActivity::class.java).setAction(OPEN)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val tap=PendingIntent.getActivity(c,ID,intent,PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val alert=Notification.Builder(c,CHANNEL).setSmallIcon(R.drawable.island_mono)
            .setContentTitle(if(ja)"Dot Island $version が利用できます" else "Dot Island $version is available")
            .setContentText(if(ja)"タップして更新画面を開く" else "Tap to open Software update")
            .setContentIntent(tap).setAutoCancel(true).build()
        manager.notify(ID,alert)
        p.edit().putString("alerted_version",version).apply()
    }
}

class UpdateJob:JobService(){
    private var check:Job?=null
    override fun onStartJob(params:JobParameters):Boolean{
        if(!UpdateAlerts.enabled(this) || !UpdateAlerts.allowed(this))return false
        check=CoroutineScope(Dispatchers.Main).launch {
            try{
                val offer=withContext(Dispatchers.IO){ PublicUpdates.latest() }
                if(offer!=null) UpdateAlerts.post(this@UpdateJob,offer.version)
            }catch(e:CancellationException){throw e}
            catch(_:Exception){ /* Retry at the next scheduled check. */ }
            if(isActive)jobFinished(params,false)
        }
        return true
    }
    override fun onStopJob(params:JobParameters):Boolean{
        check?.cancel()
        return false
    }
    override fun onDestroy(){check?.cancel();super.onDestroy()}
}
