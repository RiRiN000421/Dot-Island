# Dot Island 1.3.1

[English](#english) · [日本語](#日本語)

## English

Skip a track or check who's calling without leaving your current app. Dot Island brings music controls, incoming calls, charging status, and notifications to the top of your Android screen.

### Installation

1. Download [DotIsland-1.3.1.apk](https://github.com/RiRiN000421/Dot-Island/releases/download/v1.3.1/DotIsland-1.3.1.apk).
2. Open the APK on a device running Android 8.0 or later.
3. During setup, review why Dot Island requests permission to display over other apps and access notifications. If your device restricts a permission, features that rely on it will be unavailable.

If you have 1.0.0, open the APK to update in place. For future updates, go to **System settings → Software update** and confirm installation in Android.

Under **Design**, select **Compact size** and turn off **Integrate with camera** to place the player below the camera. For missing SoundCloud artwork, Dot Island may request the image from SoundCloud’s image servers, which receive your IP address and the image URL.

On the home screen, **Accessibility settings** shows whether Dot Island’s accessibility service is on and opens Android settings. Tap **Check for updates** to check GitHub for a newer version.

Daily GitHub checks are enabled by default when notifications are allowed. Disable them under **System settings → Software update**. Enable **Design → Always show Island** to keep the capsule visible while idle. You can also assign left and right app shortcuts there.

### Using Dot Island

- **Charging** — Expand to view estimated battery power, current, temperature and time to full when available.
- **Shortcuts** — Under **Design**, choose your apps. Hold a compact Island to show them for up to 10 seconds, even with Always show Island off. Launching an app restores the previous display.
- **Music** — Tap the Island to open playback controls. Tap the album art to open your music app.
- **Calls** — The Island expands when it detects an incoming call. Answer and decline buttons appear when the calling app provides them. Tap outside to collapse. An arrow opens the app or notification shade.
- **Notifications** — Choose which apps to show under **Displayed apps → Supported apps**. Tap a supported notification to preview it. Tap again to open the app. Swipe an expanded item left or right to hide it from both views. Content depends on the sending app. LINE MUSIC and Amazon Music are listed under **Music** only, with separate switches for notifications and playback.
- **Design** — Choose Black or Liquid Glass. Under **Position & size**, align the Island with a centered or top-left camera cutout.

The standard Island appears in portrait mode while your phone is unlocked. Compatibility varies by device, Android version, and app. Enable burn-in protection if you keep the Island visible for long periods.

### Source code

[Browse the Android project for version 1.3.1](source/1.3.1). Open this folder in Android Studio with JDK 17 and Android SDK 35. The release signing key is private.

### License

Dot Island's original code, including [1.3.0](source/1.3.0) and [1.3.1](source/1.3.1), is available under the [MIT License](LICENSE). You may modify, redistribute and sell it without publishing your changes. Include the copyright and permission notices in all copies or substantial portions of the software. Third-party components remain subject to their own licenses.

### Feedback

Tap **Feedback** on the home screen to draft an email. Remove any personal details or private notification content before sending.

[Privacy and permissions (Japanese)](PRIVACY.md) · [APK checksum](SHA256SUMS.txt)

Dot Island is an independent, unofficial app. It is not affiliated with Nothing or the providers of supported services.

---

## 日本語

音楽を聴きながら、次の曲へ。作業を続けながら、着信を確認。Dot Island は、画面上部に再生中の曲や着信、充電状況などをまとめる Android アプリです。

### インストール

[DotIsland-1.3.1.apk をダウンロード](https://github.com/RiRiN000421/Dot-Island/releases/download/v1.3.1/DotIsland-1.3.1.apk)して開いてください。

- Android 8.0 以上が対象です。端末やOSによって利用できる機能は異なります。
- 画面上部の表示と通知アクセスについて、初回設定で用途を確認してください。端末の制限で許可できない場合は、該当機能は利用できません。
- 1.0.0 からは上の APK で上書き更新してください。次回からは「システム設定 → ソフトウェアアップデート」で更新を確認し、Android の画面でインストールを承認できます。

「デザイン」で「コンパクトサイズ」を選び、「カメラと一体化」をオフにすると、カメラの下に従来の横長プレーヤーを表示できます。SoundCloudのジャケット画像がない場合、画像配信サーバーから取得することがあります。

ホームの「ユーザー補助設定」でDot Islandのオン・オフを確認し、Androidの設定を開けます。「アップデートを確認」をタップすると、GitHubで最新版を確認します。

通知を許可すると、初期設定では約1日1回GitHubに接続して更新を確認します。「システム設定 → ソフトウェアアップデート」で停止できます。「デザイン → Islandを常に表示」で待機中も表示できます。左右のショートカットに好きなアプリを割り当てられます。

### 使い方

- **充電**　展開すると、バッテリー側の推定電力、電流、電池温度、満充電までの目安のうち取得できる項目を表示します。
- **ショートカット**　「デザイン」でアプリを選び、縮小中のIslandを長押しすると、常時表示がオフでも最大10秒間表示します。アプリを開くと元の表示に戻ります。
- **音楽**　Islandをタップして再生操作を開き、ジャケットをタップすると再生元アプリへ移動できます。
- **着信**　着信として認識した通知を拡大します。応答・拒否は通知元が対応する場合に使えます。枠外をタップすると縮小します。↗付きの操作は元のアプリや通知欄を開きます。
- **通知**　「表示アプリ」→「対応アプリ一覧」でアプリ別に切り替えられます。対応通知はタップで内容を確認し、もう一度タップするとアプリが開きます。展開した項目を左右にスワイプすると縮小時も非表示になります。通知の分類や内容は通知元の仕様によって変わります。LINE MUSICとAmazon Musicは「音楽」にまとめ、通知と再生表示を別々に設定できます。
- **デザイン**　ブラックとLiquid Glassを選択できます。「位置・サイズ調節」で中央・左上のカメラ位置に合わせられます。

通常のIslandは縦画面のロック解除中に表示されます。全機種・全アプリでの動作保証はありません。長時間同じ場所に表示するときは画面焼け対策を有効にしてください。

### ソースコード

[バージョン1.3.1のAndroidプロジェクト](source/1.3.1)を公開しています。JDK 17とAndroid SDK 35を用意し、このフォルダをAndroid Studioで開いてください。配布用の署名鍵は含まれません。

### ライセンス

[1.3.0](source/1.3.0) と [1.3.1](source/1.3.1) を含む Dot Island 独自のコードには [MIT ライセンス](LICENSE) を適用します。改変・再配布・販売などの商用利用が可能で、変更したソースコードの公開は任意です。ソフトウェアのコピーまたはその重要な部分には、著作権表示と許諾表示を含めてください。第三者のコンポーネントには、それぞれのライセンスが適用されます。

### お問い合わせ

ホームの「フィードバック」からメールを作成できます。個人情報や通知の内容は必要に応じて伏せてください。

[プライバシーポリシーと権限](PRIVACY.md) ・ [配布ファイルの照合](SHA256SUMS.txt)

Dot Island は独立した非公式アプリです。Nothingおよび各サービスの提供元との提携はありません。
