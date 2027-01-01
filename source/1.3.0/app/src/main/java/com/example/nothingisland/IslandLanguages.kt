package com.example.nothingisland

// Partial localization: missing strings fall back to English.
internal object IslandLanguages {
 val names=linkedMapOf("ja" to "日本語","en" to "English","zh-CN" to "简体中文","zh-TW" to "繁體中文","ko" to "한국어","fr" to "Français","de" to "Deutsch","es" to "Español","it" to "Italiano","pt-BR" to "Português (Brasil)","ru" to "Русский","uk" to "Українська","hi" to "हिन्दी","bn" to "বাংলা","id" to "Bahasa Indonesia","th" to "ไทย","vi" to "Tiếng Việt","ms" to "Bahasa Melayu","ar" to "العربية","tr" to "Türkçe","nl" to "Nederlands","pl" to "Polski","sv" to "Svenska","cs" to "Čeština","he" to "עברית")
 private val keys=listOf("Design","Displayed apps","Lock screen","System settings","Language","Theme","Check for updates","App info","Change history","System","Get started","Next","Open settings","Set up later","Setup complete","Enable Dot Island")
 private val rows=mapOf(
 "zh-CN" to "设计|显示应用|锁屏|系统设置|语言|主题|检查更新|应用信息|更新记录|跟随系统|开始使用|下一步|打开设置|稍后设置|设置完成|启用 Dot Island",
 "zh-TW" to "設計|顯示應用程式|鎖定畫面|系統設定|語言|主題|檢查更新|應用程式資訊|更新記錄|跟隨系統|開始使用|下一步|開啟設定|稍後設定|設定完成|啟用 Dot Island",
 "ko" to "디자인|표시 앱|잠금 화면|시스템 설정|언어|테마|업데이트 확인|앱 정보|변경 내역|시스템 설정 따르기|시작하기|다음|설정 열기|나중에 설정|설정 완료|Dot Island 활성화",
 "fr" to "Design|Applications affichées|Écran de verrouillage|Paramètres système|Langue|Thème|Rechercher des mises à jour|Infos de l’application|Historique des modifications|Système|Commencer|Suivant|Ouvrir les paramètres|Configurer plus tard|Configuration terminée|Activer Dot Island",
 "de" to "Design|Angezeigte Apps|Sperrbildschirm|Systemeinstellungen|Sprache|Designmodus|Nach Updates suchen|App-Info|Änderungsverlauf|System|Loslegen|Weiter|Einstellungen öffnen|Später einrichten|Einrichtung abgeschlossen|Dot Island aktivieren",
 "es" to "Diseño|Aplicaciones mostradas|Pantalla de bloqueo|Ajustes del sistema|Idioma|Tema|Buscar actualizaciones|Información de la app|Historial de cambios|Sistema|Empezar|Siguiente|Abrir ajustes|Configurar más tarde|Configuración completada|Activar Dot Island",
 "it" to "Design|App visualizzate|Schermata di blocco|Impostazioni di sistema|Lingua|Tema|Controlla aggiornamenti|Informazioni app|Cronologia modifiche|Sistema|Inizia|Avanti|Apri impostazioni|Configura più tardi|Configurazione completata|Attiva Dot Island",
 "pt-BR" to "Design|Apps exibidos|Tela de bloqueio|Configurações do sistema|Idioma|Tema|Verificar atualizações|Informações do app|Histórico de alterações|Sistema|Começar|Avançar|Abrir configurações|Configurar depois|Configuração concluída|Ativar Dot Island",
 "ru" to "Дизайн|Отображаемые приложения|Экран блокировки|Системные настройки|Язык|Тема|Проверить обновления|О приложении|История изменений|Системный|Начать|Далее|Открыть настройки|Настроить позже|Настройка завершена|Включить Dot Island",
 "uk" to "Дизайн|Відображувані застосунки|Екран блокування|Системні налаштування|Мова|Тема|Перевірити оновлення|Про застосунок|Історія змін|Системний|Почати|Далі|Відкрити налаштування|Налаштувати пізніше|Налаштування завершено|Увімкнути Dot Island",
 "hi" to "डिज़ाइन|दिखाए गए ऐप|लॉक स्क्रीन|सिस्टम सेटिंग|भाषा|थीम|अपडेट देखें|ऐप की जानकारी|बदलाव का इतिहास|सिस्टम|शुरू करें|आगे|सेटिंग खोलें|बाद में सेट करें|सेटअप पूरा|Dot Island चालू करें",
 "bn" to "ডিজাইন|প্রদর্শিত অ্যাপ|লক স্ক্রিন|সিস্টেম সেটিংস|ভাষা|থিম|আপডেট দেখুন|অ্যাপের তথ্য|পরিবর্তনের ইতিহাস|সিস্টেম|শুরু করুন|পরবর্তী|সেটিংস খুলুন|পরে সেট করুন|সেটআপ সম্পন্ন|Dot Island চালু করুন",
 "id" to "Desain|Aplikasi ditampilkan|Layar kunci|Pengaturan sistem|Bahasa|Tema|Periksa pembaruan|Info aplikasi|Riwayat perubahan|Sistem|Mulai|Berikutnya|Buka pengaturan|Atur nanti|Penyiapan selesai|Aktifkan Dot Island",
 "th" to "การออกแบบ|แอปที่แสดง|หน้าจอล็อก|การตั้งค่าระบบ|ภาษา|ธีม|ตรวจสอบการอัปเดต|ข้อมูลแอป|ประวัติการเปลี่ยนแปลง|ระบบ|เริ่มต้น|ถัดไป|เปิดการตั้งค่า|ตั้งค่าภายหลัง|ตั้งค่าเสร็จแล้ว|เปิดใช้งาน Dot Island",
 "vi" to "Thiết kế|Ứng dụng hiển thị|Màn hình khóa|Cài đặt hệ thống|Ngôn ngữ|Giao diện|Kiểm tra cập nhật|Thông tin ứng dụng|Lịch sử thay đổi|Hệ thống|Bắt đầu|Tiếp theo|Mở cài đặt|Thiết lập sau|Thiết lập hoàn tất|Bật Dot Island",
 "ms" to "Reka bentuk|Aplikasi dipaparkan|Skrin kunci|Tetapan sistem|Bahasa|Tema|Semak kemas kini|Maklumat aplikasi|Sejarah perubahan|Sistem|Mula|Seterusnya|Buka tetapan|Tetapkan kemudian|Persediaan selesai|Aktifkan Dot Island",
 "ar" to "التصميم|التطبيقات المعروضة|شاشة القفل|إعدادات النظام|اللغة|المظهر|التحقق من التحديثات|معلومات التطبيق|سجل التغييرات|النظام|البدء|التالي|فتح الإعدادات|الإعداد لاحقًا|اكتمل الإعداد|تفعيل Dot Island",
 "tr" to "Tasarım|Gösterilen uygulamalar|Kilit ekranı|Sistem ayarları|Dil|Tema|Güncellemeleri denetle|Uygulama bilgisi|Değişiklik geçmişi|Sistem|Başla|İleri|Ayarları aç|Daha sonra ayarla|Kurulum tamamlandı|Dot Island'ı etkinleştir",
 "nl" to "Ontwerp|Weergegeven apps|Vergrendelscherm|Systeeminstellingen|Taal|Thema|Controleren op updates|App-info|Wijzigingsgeschiedenis|Systeem|Aan de slag|Volgende|Instellingen openen|Later instellen|Installatie voltooid|Dot Island inschakelen",
 "pl" to "Wygląd|Wyświetlane aplikacje|Ekran blokady|Ustawienia systemowe|Język|Motyw|Sprawdź aktualizacje|Informacje o aplikacji|Historia zmian|System|Rozpocznij|Dalej|Otwórz ustawienia|Skonfiguruj później|Konfiguracja zakończona|Włącz Dot Island",
 "sv" to "Design|Visade appar|Låsskärm|Systeminställningar|Språk|Tema|Sök efter uppdateringar|Appinfo|Ändringshistorik|System|Kom igång|Nästa|Öppna inställningar|Konfigurera senare|Konfiguration klar|Aktivera Dot Island",
 "cs" to "Vzhled|Zobrazené aplikace|Zamykací obrazovka|Nastavení systému|Jazyk|Motiv|Zkontrolovat aktualizace|Informace o aplikaci|Historie změn|Systém|Začít|Další|Otevřít nastavení|Nastavit později|Nastavení dokončeno|Zapnout Dot Island",
 "he" to "עיצוב|אפליקציות מוצגות|מסך נעילה|הגדרות מערכת|שפה|ערכת נושא|בדיקת עדכונים|פרטי האפליקציה|היסטוריית שינויים|מערכת|התחלה|הבא|פתיחת הגדרות|הגדרה מאוחר יותר|ההגדרה הושלמה|הפעלת Dot Island"
 )
 private val dictionary=rows.mapValues{(_,row)->keys.zip(row.split('|')).toMap()}
 fun translate(locale:String, english:String):String {
  val tag=java.util.Locale.forLanguageTag(locale);val code=when(tag.language){"zh"->if(tag.script=="Hant"||tag.country in listOf("TW","HK","MO"))"zh-TW" else "zh-CN";"pt"->"pt-BR";"iw"->"he";else->tag.language}
  return dictionary[code]?.get(english)?:english
 }
}
