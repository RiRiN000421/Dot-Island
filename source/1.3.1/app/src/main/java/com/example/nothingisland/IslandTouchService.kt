package com.example.nothingisland
import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.accessibility.AccessibilityEvent
class IslandTouchService : AccessibilityService() {
 companion object { var instance:IslandTouchService?=null }
 override fun onServiceConnected(){super.onServiceConnected();instance=this;refresh()}
 private fun refresh(){if(IslandOverlayService.running)startService(Intent(this,IslandOverlayService::class.java).setAction("touchChanged"))}
 override fun onAccessibilityEvent(event:AccessibilityEvent?){}
 override fun onInterrupt(){}
 override fun onDestroy(){instance=null;refresh();super.onDestroy()}
}
