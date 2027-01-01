package com.example.nothingisland

class IslandApp:android.app.Application(){
 override fun onCreate(){
  super.onCreate()
  val prefs=getSharedPreferences("island",MODE_PRIVATE)
  if(!prefs.contains("notes_seen_build")){
   val info=packageManager.getPackageInfo(packageName,0)
   val upgraded=prefs.getBoolean("public_76",false) || info.lastUpdateTime>info.firstInstallTime
   prefs.edit().putInt("notes_seen_build",if(upgraded)0 else BuildConfig.VERSION_CODE).apply()
  }
  if(!prefs.getBoolean("public_76",false)){
   deleteSharedPreferences("tester_invite")
   getSystemService(android.app.job.JobScheduler::class.java).cancel(41731)
   getSystemService(android.app.NotificationManager::class.java).cancel(41731)
   prefs.edit().remove("sealed_gh").remove("auto_update").remove("notified").remove("checked").putBoolean("public_76",true).apply()
  }
 }
}
internal const val INTERNAL_DIAGNOSTICS=false
