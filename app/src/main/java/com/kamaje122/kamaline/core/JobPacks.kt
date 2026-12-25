package com.kamaje122.kamaline.core

import com.kamaje122.kamaline.data.Alert
import com.kamaje122.kamaline.data.AppSettings
import com.kamaje122.kamaline.data.FolderRule
import com.kamaje122.kamaline.data.Sort
import com.kamaje122.kamaline.data.Theme

/** 一鍵套用的職業設定。只會補上範本、關鍵字、分組和偏好，不會動到聊天室資料。 */
data class JobPack(
    val name: String,
    val summary: String,
    val templates: List<String> = emptyList(),
    val urgent: List<String> = emptyList(),
    val folders: List<FolderRule> = emptyList(),
    val tweak: (AppSettings) -> AppSettings = { it },
) {
    /** 職業的內容放前面，使用者原有的保留在後面。 */
    fun apply(s: AppSettings): AppSettings = tweak(
        s.copy(
            job = name,
            templates = (templates + s.templates).distinct(),
            urgentWords = (urgent + s.urgentWords).distinct(),
            folders = s.folders + folders.filter { f -> s.folders.none { it.name == f.name } },
        )
    )
}

object JobPacks {
    private val P = Avatars.PALETTE
    private fun h(hour: Int, min: Int = 0) = hour * 60 + min
    private fun f(name: String, color: Int = 0, block: (FolderRule) -> FolderRule = { it }) = block(FolderRule(name, P[color]))

    val all = listOf(
        JobPack("影片剪輯師", "案子資料夾、改稿變色、範本一點就送",
            listOf("收到，今晚給粗剪", "已更新，請看 v[版本]", "約 {+30分} 前給你"), listOf("急", "改"),
            listOf(f("進行中的案子", 0), f("已結案", 6))) { it.copy(autoArchiveDays = 60) },
        JobPack("高職教師", "家長群放學後收起，洗版訊息不往上跳",
            listOf("下課後回電", "收到，謝謝家長", "明天請記得帶[物品]"), listOf("受傷", "請假", "急"),
            listOf(f("家長群", 3) { it.copy(start = h(7), end = h(17), hideOutside = true) }, f("科內群", 0), f("學生", 2))) {
            it.copy(lowWords = (it.lowWords + listOf("謝謝老師", "老師好")).distinct())
        },
        JobPack("護理師", "上鎖、隱藏預覽、交班時段只看交班群",
            listOf("收到", "已完成，{時間}", "請稍等，處理中"), listOf("急救", "999", "跌倒"),
            listOf(f("交班群", 1) { it.copy(start = h(7, 30), end = h(8, 30), soloInside = true, topInside = true) }, f("病房", 0))) {
            it.copy(theme = Theme.DARK, bigButtons = true, clearPreviewDays = 1, confirmOpen = true, hidePreview = true)
        },
        JobPack("急診醫師", "「大量傷患」用特別鈴聲，禁止截圖",
            listOf("到", "五分鐘後到", "請先會診[科別]"), listOf("大量傷患", "急救", "OHCA"),
            listOf(f("值班群", 1) { it.copy(topInside = true, alert = Alert.NORMAL) })) {
            it.copy(secureScreen = true, haptics = true, urgentAlert = Alert.INSIST)
        },
        JobPack("餐廳主廚", "供應商分類、語音叫貨、大按鈕不關螢幕",
            listOf("明天要 [品項] [數量]", "幾點到貨？", "今天不用送，謝謝"), listOf("缺貨", "漲價"),
            listOf(f("海鮮", 0), f("蔬菜", 2), f("肉品", 1)).map { it.copy(start = h(4), end = h(8), alert = Alert.NORMAL) }) {
            it.copy(bigButtons = true, bigCount = 6, bigKeepOn = true, staleDays = 3)
        },
        JobPack("外送員", "臨時客人隔天自動刪，最近三位置頂",
            listOf("已到樓下", "約 [分鐘:5] 分鐘到", "放在門口了，謝謝"), listOf("取消", "地址錯"),
            listOf(f("臨時客人", 3) { it.copy(dropNextDay = true) })) { it.copy(recentThree = true, fontScale = 1.3f, compact = false) },
        JobPack("計程車司機", "四格大按鈕、念出訊息、分開鈴聲",
            listOf("我在 [出口:3] 號出口，車號 [車號]", "約 [分鐘:5] 分鐘到", "到了，請慢慢來"), listOf("取消", "機場"),
            listOf(f("派單", 3) { it.copy(alert = Alert.SPECIAL) }, f("家人", 1) { it.copy(alert = Alert.NORMAL) }, f("預約客人", 0))) {
            it.copy(bigCount = 4, speakOnOpen = true, sort = Sort.DUE)
        },
        JobPack("房仲", "屋主和買方分色，三天沒聯絡會標出來",
            listOf("{稱呼}您好，這週[時間]方便看屋嗎？", "{稱呼}您好，物件資料稍後傳給您"), listOf("議價", "斡旋", "退訂"),
            listOf(f("屋主", 3), f("買方", 0))) { it.copy(staleDays = 3, confirmOpen = true) },
        JobPack("保險業務", "續保月份、生日置頂、App 上鎖",
            listOf("{稱呼}生日快樂！", "1月：{稱呼}新年快樂，平安健康", "2月：{稱呼}新春愉快", "9月：{稱呼}中秋佳節愉快", "12月：{稱呼}聖誕快樂"),
            listOf("理賠", "住院", "車禍"), listOf(f("本月續保", 1), f("保戶", 0), f("潛在客戶", 2))) { it.copy(staleDays = 30) },
        JobPack("電商老闆", "工廠、倉庫、客服三個分頁，送出前確認",
            listOf("您好，訂單今天出貨", "您好，請提供訂單編號", "退換貨請寄回：[地址]"), listOf("缺貨", "客訴", "退款"),
            listOf(f("工廠", 6), f("倉庫", 0), f("客服", 2))) { it.copy(confirmSend = true, dailyMode = 1) },
        JobPack("社群小編", "依品牌分色，深夜訊息早上集中看",
            listOf("收到，馬上處理 🙏", "明天上班後回覆您", "請協助審稿：[連結]"), listOf("下架", "負評", "急"),
            listOf(f("審稿群", 1), f("內部", 5))) { it.copy(compact = true, dailyMode = 1, quietStart = h(22), quietEnd = h(9)) },
        JobPack("律師", "指紋鎖、匿名案號、開啟和送出都先確認",
            listOf("已收到，將於[日期]前回覆", "請勿在通訊軟體傳送證物原件"), listOf("羈押", "開庭", "搜索"),
            listOf(f("訴訟", 1), f("諮詢", 0))) {
            it.copy(anonymous = true, hidePreview = true, secureScreen = true, confirmOpen = true, confirmSend = true, storePreview = false)
        },
        JobPack("會計師", "催件範本、待補件標記、依名稱排序",
            listOf("請補 [月份:11、12] 月發票", "{稱呼}您好，尚缺：[文件]", "資料已收齊，謝謝"), listOf("國稅局", "補稅"),
            listOf(f("5月營所稅", 1), f("單月營業稅", 0))) { it.copy(sort = Sort.NAME, dailyMode = 2) },
        JobPack("水電師傅", "高對比、大按鈕、今天的客人自己排",
            listOf("在路上，約 [分鐘:20] 分鐘", "到了，請開門", "完工，費用 [金額] 元"), listOf("漏水", "跳電", "瓦斯"),
            listOf(f("今天", 1), f("待報價", 3))) { it.copy(theme = Theme.CONTRAST, bigButtons = true, sort = Sort.CUSTOM) },
        JobPack("農夫", "字放大、按鈕會念說明、警報排第一",
            listOf("今天可出 [箱數:30] 箱", "明天採收", "價格多少？"), listOf("颱風", "豪雨", "警報", "農會公告", "寒害"),
            listOf(f("農會與產銷班", 2) { it.copy(topInside = true) })) { it.copy(fontScale = 1.3f, speakHelp = true, bigButtons = true) },
        JobPack("髮型設計師", "插入空檔、依預約排序、一年沒來自動收",
            listOf("今天滿了，[時段:週四兩點] 可以嗎？", "提醒您明天 [時間] 有預約", "到了可以直接上樓"), listOf("取消", "改時間"),
            listOf(f("今天的客人", 4), f("舊客", 6))) { it.copy(sort = Sort.DUE, autoArchiveDays = 365) },
        JobPack("健身教練", "依上課時間排、痛或不舒服標紅、回完跳下一位",
            listOf("今天 [時間] 上課，記得吃點東西", "收到，下堂課調整", "回家記得伸展"), listOf("痛", "不舒服", "受傷", "暈"),
            listOf(f("學員", 2), f("停課", 6))) { it.copy(sort = Sort.DUE, nextAfterReply = true, oneHand = true, dailyMode = 2) },
        JobPack("軟體工程師", "on-call 連續響鈴、外部自動化",
            listOf("在看了", "已回滾，持續觀察", "PR 已開"), listOf("P0", "P1", "down", "告警", "alert"),
            listOf(f("on-call", 1) { it.copy(alert = Alert.INSIST) })) { it },
        JobPack("導遊", "每團一個資料夾、集合通知、雙時區",
            listOf("[時間] 在 [地點] 集合", "請確認護照在身上", "請傳你的位置給我"), listOf("迷路", "走失", "護照", "受傷"),
            listOf(f("本團", 0), f("司機與飯店", 3))) { it.copy(sort = Sort.DUE, urgentAlert = Alert.INSIST) },
        JobPack("警察", "勤務不留預覽、特殊震動、夜間紅光",
            listOf("{時間} 回報：[內容]", "{時間} 到達現場", "{時間} 狀況解除"), listOf("支援", "緊急"),
            listOf(f("勤務", 1) { it.copy(alert = Alert.VIBRATE, noPreview = true) }, f("轄區", 0), f("家人", 2))) {
            it.copy(theme = Theme.RED, storePreview = false, secureScreen = true)
        },
        JobPack("社工", "個案代號、不存預覽、危機字眼立刻提醒",
            listOf("我在，先確認你現在安全嗎？", "需要立刻協助請撥 1925（安心專線）或 113（保護專線）", "我們約 [時間] 談"),
            listOf("想死", "自殺", "不想活", "打我", "救我"),
            listOf(f("高危機", 1) { it.copy(topInside = true) }, f("中危機", 3) { it.copy(start = h(8), end = h(18), hideOutside = true) }, f("一般", 0) { it.copy(start = h(8), end = h(18), hideOutside = true) })) {
            it.copy(anonymous = true, storePreview = false, confirmOpen = true, deleteDays = 90)
        },
        JobPack("退休長輩", "大頭照大按鈕、按鈕會說話、早安圖不洗版",
            listOf("平安", "吃飽了", "等等打給你"), emptyList(), listOf(f("家人", 1) { it.copy(topInside = true) })) {
            it.copy(fontScale = 1.5f, bigButtons = true, speakHelp = true, bigCount = 4, lowWords = (it.lowWords + listOf("早安", "午安", "晚安", "平安喜樂")).distinct())
        },
    )

    fun of(name: String) = all.firstOrNull { it.name == name }
}
