# VolumeRegulator（音量微調）

給 Android TV / Google TV 用的音量微調 App。Google TV 系統音量只有十幾格，這個 App 把每一格再細分成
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
3. 調整「每格細分段數」和「每格音量差」。每格音量差在系統能回報音量曲線時會自動使用實際值；
   藍牙絕對音量通常無法回報，就用你設定的值（預設 3 dB）。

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
