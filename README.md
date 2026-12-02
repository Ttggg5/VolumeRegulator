# VolumeRegulator（音量微調）

給 Android TV / Google TV 與 Android 手機（Android 9 以上）用的音量微調 App。系統媒體音量只有十幾到二十幾格，這個 App 把每一格再細分成
更小的段數（預設每格 5 段）。

## 原理

一般 App 無法改變系統的音量段數（那需要 root 或改韌體），所以這個 App 用兩層組合出細段：

1. **系統音量**：設到目標音量所在的那一格（或上一格）。
2. **軟體衰減**：用 `DynamicsProcessing` 音效把多出來的部分降掉幾 dB。

例如每格細分 4 段、每格差 4 dB：細段 7 = 系統第 2 格 − 1 dB，細段 6 = 系統第 2 格 − 2 dB。

遙控器的音量鍵由無障礙服務（AccessibilityService）攔截，改成一次調一個細段，並在右上角顯示音量條。

## 安裝

```bash
./gradlew assembleDebug
adb connect <電視 IP>:5555
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

（Google TV 需先在「設定 > 系統 > 關於」連按「Android TV 作業系統版本」開啟開發人員選項，
再到「開發人員選項」開啟「USB 偵錯 / 無線偵錯」。）

## 設定

1. 開啟 App「音量微調」，按「開啟『無障礙』設定」，在清單中啟用「音量微調」。
2. 播放影片或音樂，按「測試：降低 20 dB」。聲音明顯變小代表有效；
   沒變化的話，按「衰減方式」切換成「個別 App 播放器」後再測一次。
3. 調整「每格細分段數」。
4. **校準每格音量差**（藍牙耳機必做）：藍牙「絕對音量」由耳機自己調整音量，系統無法回報一格是幾 dB，
   App 只能用「每格音量差」的設定值（預設 6 dB）。若這個值比耳機實際的一格小，細段之間幾乎聽不出差別，
   只有跨到下一格時才會明顯變化。校準方法：播放影片時按「校準」，在「上一格」與「本格 −X dB」之間來回切換，
   用「每格音量差」的 −/+ 調整到兩邊聽起來一樣大即可。
   - 替代做法：在開發人員選項開啟「停用藍牙絕對音量」，改由 Android 自己衰減，系統就能回報每格實際 dB，
     不用校準（耳機本身的音量要先調到適當的固定大小）。

## TV 介面

TV 使用 Compose for TV 介面，專為遙控器設計：左側選單（音量、微調與校準、音效、音量條外觀、更新與診斷），
聚焦的項目用 ◀ ▶ 直接調整數值或切換選項，OK 切換開關或執行；按返回回到左側選單。
「音量條外觀」右半邊有即時預覽；「校準」頁按 OK 切換 A / B、◀ ▶ 調整每格 dB。

## App 更新

打開 App 時（最多每 6 小時一次）會檢查 GitHub Releases，有新版本會顯示版本與說明，按「更新」才下載並交給系統安裝。
第一次需要允許本 App「安裝不明應用程式」；之後每次更新仍會由系統請你確認。也可以在「更新與診斷」手動檢查。

## 手機版介面

手機使用 Material 3（Jetpack Compose）介面，Android 12 以上會套用系統主題色（Material You）並跟隨深淺色；TV 仍使用原本的遙控器介面。

- 首頁：拖曳滑桿直接設定細段音量（含觸覺回饋）、−/+ 微調；服務未啟用時有逐步引導。
- 「校準每格音量差」以底部面板顯示，A / B 切換加滑桿，關閉面板自動恢復原音量。
- 「音量條外觀」有固定在上方的即時預覽，點選式樣式卡、色票、位置格點、開關與滑桿。
- 手機預設音量條：右側垂直條、跟隨系統深淺色。

## 音量條外觀

設定頁的「音量條外觀」可自訂按音量鍵時顯示的音量條，並可預覽進場、數值變化與退場動畫：

- **樣式**：圓角卡片、簡約細條（帶光暈）、垂直條、分段格（一段 = 一個系統格）、圓環、膠囊島、大數字
- **顏色**：系統主題色（Android 12 以上，跟著桌布配色）或 8 種固定色；**明暗**：深色 / 淺色 / 跟隨系統
- **毛玻璃**：關 / 弱 / 中 / 強。Android 12 以上且系統允許跨視窗模糊時（省電模式或部分裝置、電視會關閉），
  會即時模糊音量條後方的畫面；不支援時自動改用半透明效果。外觀頁會列出模糊被關閉的原因（省電模式、
  開發人員選項「允許視窗層級模糊處理」、輔助功能「降低透明度和模糊效果」或廠商停用）並提供設定捷徑。
  Samsung 裝置若系統模糊被停用，會改試 Samsung 自家的模糊（實驗性，可關閉）。
- 動畫不受系統「移除動畫」/ 動畫縮放比例影響；不想要動畫請選「無」。
- **背景不透明度**、**位置**（九宮格）、**大小**（75–150%）
- **顯示內容**：圖示、百分比、系統格 / dB 細節
- **停留時間**（1–5 秒）、**過渡動畫**（滑入、淡入淡出、縮放、無）與**速度**

截圖測試（Paparazzi，含音量條與手機畫面）：`./gradlew recordPaparazziDebug` 重新產生、
`./gradlew verifyPaparazziDebug` 比對，圖片在 `app/src/test/snapshots/images/`。

## 手機注意事項

- 音量條會自動避開狀態列、導覽列與瀏海。
- 若 App（例如語音通話軟體）結束後讓系統停在通話模式，播放媒體時音量鍵仍會由本 App 處理。
- 音量條無法顯示時會改用系統音量面板，錯誤會記錄在「更新與診斷」。
- 按住音量鍵會連續調整（0.4 秒後開始，1.5 秒後加速）。
- 「拖曳音量條調整音量」開啟時，音量條顯示期間可以直接拖曳它；音量條以外的觸控照常傳給下面的 App。
- 「更新與診斷」有最近的事件紀錄，可複製後回報問題。

- **Android 13 以上側載安裝**：無障礙清單裡的「音量微調」可能是灰色（受限制的設定）。到「設定 > 應用程式 > 音量微調」，
  點右上角 ⋮ 選「允許受限制的設定」後，再到「設定 > 無障礙」開啟。App 設定頁也有按鈕可直接開啟 App 資訊。
- 通話、網路通話與來電響鈴時，音量鍵交給系統處理，不會被攔截。
- 螢幕關閉時，無障礙服務收不到按鍵，由系統直接調整；下次按鍵時 App 會同步回系統的音量。
- 戴耳機調大音量時若碰到系統的「安全音量」警告，App 會顯示系統對話框，確認前音量停在系統允許的格數。
- 手機內建喇叭與有線耳機通常能回報每格實際 dB，不需要校準；藍牙耳機同樣需要校準（見上方）。

## 限制

- 遙控器的音量鍵若設定成用紅外線 / HDMI-CEC 直接控制電視、聲霸或擴大機，按鍵不會進到 Android，App 攔不到。
  請到「設定 > 遙控器與配件」確認。
- 輸出為 Dolby / DTS 直通（passthrough）時，軟體衰減無效。
- 全域（session 0）音效已被 Android 標為過時，各機型支援度不同；「個別 App 播放器」模式只對會發出
  音效 session 廣播的播放器有效。

## 專案結構

| 檔案 | 用途 |
| --- | --- |
| `VolumeEngine.kt` | 細段 ↔（系統格、衰減 dB）換算，純 Kotlin，有單元測試 |
| `GlobalEffects.kt` | 管理 `DynamicsProcessing` 音效（全域或個別 session） |
| `VolumeController.kt` | 保存設定與目前音量、同步系統音量 |
| `VolumeKeyService.kt` | 無障礙服務：攔截音量鍵 |
| `VolumeOverlay.kt` | 右上角音量條 |
| `MainActivity.kt` | 設定頁 |

測試：`./gradlew test`

## CI/CD 與發佈

`.github/workflows/android.yml`：

- 每次 push / PR：跑單元測試與 lint。
- 推到預設分支：若 `gradle.properties` 的 `appVersionName` 還沒有對應的 `v<版本>` tag，
  就用固定 key 建置簽章的 release APK，由 CI 建立 tag 與 GitHub Release，附上 `VolumeRegulator-<版本>.apk`；
  版本已發佈過則略過。versionCode 為 workflow 執行編號（遞增）。
- 推 `v*` tag：同樣建置並發佈，版本名稱取自 tag（`v0.2.0` → `0.2.0`）。
- 手動執行（Actions > Android CI > Run workflow）：建置簽章 APK，存成 Actions artifact。

發佈新版：把 `gradle.properties` 的 `appVersionName` 改成新版本（例如 `0.2.0`），commit 後推到預設分支即可。

需要的 repo secrets（Settings > Secrets and variables > Actions）：

| Secret | 內容 |
| --- | --- |
| `RELEASE_KEYSTORE_BASE64` | keystore 檔的 base64（`base64 -w0 release.jks`） |
| `RELEASE_KEYSTORE_PASSWORD` | keystore 密碼 |
| `RELEASE_KEY_ALIAS` | key alias |
| `RELEASE_KEY_PASSWORD` | key 密碼 |

本機建置簽章版：設定 `RELEASE_KEYSTORE_FILE`（keystore 路徑）與上面三個密碼 / alias 環境變數後執行
`./gradlew assembleRelease`；沒設定時會產出未簽章的 `app-release-unsigned.apk`。
