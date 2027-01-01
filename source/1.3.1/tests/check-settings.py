from pathlib import Path
import sys, zipfile
main=Path("app/src/main")
ui=(main/"java/com/example/nothingisland/MainActivity.kt").read_text()
design=ui.split('"design" -> {')[1].split('"motion" -> {')[0]
system=ui.split('"general" -> {')[1].split('"language","theme" ->')[0]
events=ui.split('"events" -> {')[1].split('"lock" -> {')[0]
apps=ui.split('"apps" -> {')[1].split('"diagnostics" -> {')[0]
assert "一般通知" not in ui and '"notification"' not in ui
assert events.index("対応アプリ一覧")<events.index("表示の優先順位")
priority=events.split('"priority" -> {')[1]
assert 'ChatPolicy.visibleOrder' in priority and 'ChatPolicy.saveOrder' in priority
assert 'ChatPolicy.apps' not in priority and '"line"' not in priority
assert '通話全体' not in ui and '音楽全体' not in ui
assert 'tr("通話","Calls")' in priority and 'tr("音楽","Music")' in priority
assert 'アプリ名で検索' in apps and 'key(app.setting)' in apps
assert 'Switch(checked' in priority and 'ChatPolicy.inAppList' not in priority
assert '"quickshare"' not in priority and '"alarm"' in priority
assert 'earControls' not in events and 'lightControls' not in events
assert '"notifications" to tr("通知"' in events and '"quickshare" to "Quick Share"' in events
assert 'TesterEnrollment' not in ui and 'FeedbackPanel(ja)' in ui and 'フィードバック' in ui
for music_package in ("jp.linecorp.linemusic.android","com.amazon.mp3"):
 assert music_package in apps.split("val music=")[1] and "ChatPolicy.mediaKey(pkg)" in apps
assert 'if(app.pkg !in musicPackages)messages.add' in apps
assert 'notificationKey=ChatPolicy.byPackage[pkg]?.kind' in apps
assert 'prefs.edit().putBoolean(notificationKey,on)' in ui
assert 'ChatPolicy.apps.forEach'   in apps and 'app.kind' in apps
assert 'toggleable(value=checked,role=Role.Switch' in ui and 'putBoolean(setting,on)' in ui
assert "app_glass" not in ui and "SettingsViewport" not in ui and "LiquidChoices" not in ui
assert '"Expanded style"' in design and 'GlassControls(ja)' in design
assert all(word in ui for word in ['"glass_album"','"Choose reflection image"','"glass_blur"','"glass_alpha_classic"'])
assert all(word not in ui for word in ['画面共有','shareGlass','Share an app','Share entire screen','glassConsent'])
feedback=(main/"java/com/example/nothingisland/ReleasePanels.kt").read_text()
assert "FilterChip" not in feedback and "if(bug)" not in feedback
assert "returned=true" in feedback and feedback.count("done=true")==1 and "送信しました" in feedback and "編集に戻る" in feedback
assert "Intent.ACTION_SENDTO" in feedback and "rememberSaveable" in feedback
print('PASS separate settings, retained controls and removed sharing UI')
with zipfile.ZipFile(sys.argv[1]) as apk:
 manifest=apk.read('AndroidManifest.xml')
 for key in ['FOREGROUND_SERVICE_MEDIA_PROJECTION','GlassShare','mediaProjection']:
  assert key.encode() not in manifest and key.encode('utf-16le') not in manifest
 import re
 packages=re.findall(r'App\("[^"]+","([^"]+)"',(main/"java/com/example/nothingisland/ChatPolicy.kt").read_text())
 assert len(set(packages))==37
 dex=b''.join(apk.read(f) for f in apk.namelist() if f.endswith('.dex'))
 assert b'New notification' in dex or b'New DM' in dex
 assert '一般通知'.encode() not in dex and b'music_app_' in dex and b'dialer_alerts' in dex
 assert b'app_glass' not in dex and b'LiquidToggle' not in dex
 for pkg in packages:
  assert pkg.encode() in dex and (pkg.encode() in manifest or pkg.encode('utf-16le') in manifest),pkg
 print('PASS 37 notification packages in APK and manifest, no app glass preference')
 for f in apk.namelist():
  if f.endswith('.dex'):
   data=apk.read(f)
   for name in [b'/GlassShare;', b'createScreenCaptureIntent', b'Screen refraction (optional)']:
    assert name not in data,name
print('PASS APK has no capture service, permission or screen capture launch')
