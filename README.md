# KM KamaLine：LINE 聊天室捷徑小幫手

在 Notion（手機版）點一條連結 → 直接打開 LINE 裡某個聯絡人／群組的聊天室。

```
 ┌──────────┐   點連結    ┌───────────────┐  送出 PendingIntent  ┌──────────┐
 │  Notion  │ ─────────▶ │ KM KamaLine    │ ──────────────────▶ │ LINE 聊天室│
 │ (手機版)  │ kamaline:// │ OpenChatActivity│                     └──────────┘
 └──────────┘            └───────▲───────┘
                                 │ 快取入口（記憶體）
                         ┌───────┴────────┐
                         │ LINE 通知        │ ← 通知存取權（Notification Access）
                         └────────────────┘
```

## 功能一覽

| 功能 | 說明 |
|---|---|
| 🔔 通知監聽 | `NotificationListenerService` 只讀 `jp.naver.line.android` 的通知，快取聊天室入口 |
| 🔗 聊天室連結 | `kamaline://open?c=<key>`，key ＝ 聊天室識別值 SHA-1 前 10 碼 |
| 🌐 Notion 網頁連結 | `https://kamaje122.github.io/KamaLine/?c=<key>`（GitHub Pages 轉址頁 `docs/index.html`） |
| ✉️ 快速回覆 | `kamaline://reply?c=<key>`，透過通知的 RemoteInput 回訊息 |
| 📌 桌面捷徑 | 每個聊天室可釘選到桌面 |
| 🔄 程式內更新 | 設定頁「檢查更新 → 下載 → 安裝」，資料來源為本 repo 的 GitHub Releases |
| 📋 功能總覽 | 設定頁最上方一次列出所有功能與狀態 |

### 設定頁結構（後台）

```
設定與功能總覽
├── 📋 功能總覽   ← 所有功能的狀態一眼看完
├── 🔐 權限       通知存取權／安裝不明應用程式
├── 💬 紀錄設定   儲存訊息預覽／包含群組
├── 🔄 程式內更新 自動檢查／檢查·下載·安裝
├── 🗂️ 資料       統計／清除所有資料
└── ℹ️ 關於       版本、套件、GitHub、轉址網址
```

## 安裝

1. 到 [Releases](../../releases) 下載最新的 `KM-KamaLine-v1.0.N.apk` 安裝。
2. 之後的新版直接在 App：**設定 → 🔄 程式內更新 → 下載並安裝**。

> 每次推送到 `main`，GitHub Actions 會自動跑測試、建置 APK 並發佈 Release（tag `v1.0.<run_number>`）。

## 實機測試步驟

1. 安裝 APK → 開啟通知存取權（主畫面狀態卡「前往開啟」）
2. 請朋友傳一則 LINE
3. App 列表出現該朋友，狀態燈為 🟢
4. 點「測試開啟」→ 應直接進入聊天室
5. 點「複製網頁連結」貼到 Notion → 在手機 Notion 點擊 → 應進入聊天室
6. 重開機 → 狀態燈變 🔴 → 點連結應打開 LINE 首頁並顯示「〇〇 的聊天室入口已失效…」
7. （更新）推送新 commit 等 Actions 跑完 → App 設定頁「檢查更新」應出現新版 → 下載並安裝

## 已知限制

- 只對「最近傳過訊息」的聊天室有效，因為入口來自通知。
- 手機重開機、App 被系統殺掉，或 LINE 主動作廢 `PendingIntent` 時，入口就會失效（列表仍保留，等新訊息恢復）。
- 讀不到聊天紀錄，只看得到通知裡的文字。
- 只能在手機上用；電腦版 Notion 點連結無效。
- 不使用無障礙服務（Accessibility Service），不讀取 LINE 畫面。
- 網路權限只用於「程式內更新」（連到 `api.github.com` 與 GitHub 下載），不上傳任何資料。
- 程式內更新需要 repo 為**公開**（GitHub API 未登入只能讀公開 repo 的 Releases）。

## 簽章說明

APK 使用 repo 內固定的 `app/km-debug.keystore`（debug 等級金鑰），讓每次 CI 建置的簽章一致，才能覆蓋安裝更新。
這把金鑰是公開的，只適合個人側載（Sideload）使用；若要上架 Google Play，請改用存在 GitHub Secrets 的正式金鑰。

## 開發

```bash
./gradlew test           # 單元測試（Parser、KeyUtil、UpdateManager）
./gradlew assembleDebug  # 建置 APK
```

專案結構：

```
app/src/main/java/com/kamaje122/kamaline/
├── KamaLineApp.kt                 簡易 DI 容器
├── service/LineListenerService.kt 通知監聽
├── cache/ChatIntentCache.kt       記憶體入口快取
├── data/                          Room（ChatEntity, ChatDao, AppDatabase, ChatRepository）＋ SettingsStore
├── parser/LineNotificationParser.kt  純函式解析器
├── update/UpdateManager.kt        程式內更新
├── ui/                            MainActivity, OpenChatActivity, QuickReplyActivity, screens/, theme/
└── util/                          KeyUtil, LinkBuilder, PermissionUtil
docs/index.html                    GitHub Pages 轉址頁
```

## Roadmap（第二階段）

- [ ] 把收到的訊息（誰、時間、內容）自動寫進 Notion 資料庫（Notion API ＋ 使用者自填 Integration Token）
- [ ] 主畫面小工具（Widget）：常用聯絡人一鍵開啟
- [ ] 匯出／匯入聯絡人連結清單（CSV）
