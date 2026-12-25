package com.kamaje122.kamaline.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/** 一個聊天室。通知帶來的欄位和使用者自己填的欄位分開更新，互相不會蓋掉。 */
@Entity(tableName = "chats")
data class ChatEntity(
    @PrimaryKey val key: String,
    /** 原始識別值（shortcutId／群組名／人名），方便除錯 */
    val rawKey: String,
    val keySource: String,
    /** 通知上的名稱 */
    val displayName: String,
    /** 使用者自訂名稱，有值時優先顯示 */
    val customName: String? = null,
    val isGroup: Boolean,
    val lastPreview: String?,
    val lastSeenAt: Long,
    /** 入口失效（點連結時發現 PendingIntent 不能用） */
    val entryBroken: Boolean = false,

    // ── 使用者填的資料 ──
    /** 備註：地址、保單、染膏色號、統編… */
    @ColumnInfo(defaultValue = "") val note: String = "",
    /** 標籤，用逗號分隔 */
    @ColumnInfo(defaultValue = "") val tags: String = "",
    @ColumnInfo(defaultValue = "") val folder: String = "",
    /** 顏色標記，0 = 沒有 */
    @ColumnInfo(defaultValue = "0") val color: Int = 0,
    @ColumnInfo(defaultValue = "0") val status: Int = Status.NONE,
    @ColumnInfo(defaultValue = "0") val pinned: Boolean = false,
    @ColumnInfo(defaultValue = "0") val archived: Boolean = false,
    @ColumnInfo(defaultValue = "0") val sortOrder: Int = 0,
    /** 預約／出團／到期時間，0 = 沒有 */
    @ColumnInfo(defaultValue = "0") val dueAt: Long = 0,
    @ColumnInfo(defaultValue = "0") val expire: Int = Expire.NONE,
    /** 生日 MM-dd */
    @ColumnInfo(defaultValue = "") val birthday: String = "",
    @ColumnInfo(defaultValue = "") val phone: String = "",
    /** 匿名模式顯示的代號，例如案號 */
    @ColumnInfo(defaultValue = "") val codeName: String = "",
    /** 這個聊天室不存預覽，只留時間 */
    @ColumnInfo(defaultValue = "0") val noPreview: Boolean = false,
    @ColumnInfo(defaultValue = "0") val alert: Int = Alert.NONE,
    @ColumnInfo(defaultValue = "0") val confirmOpen: Boolean = false,

    // ── 自動統計 ──
    @ColumnInfo(defaultValue = "0") val unread: Int = 0,
    @ColumnInfo(defaultValue = "0") val todayCount: Int = 0,
    @ColumnInfo(defaultValue = "") val todayDate: String = "",
    /** 最新訊息含有緊急關鍵字，開啟後解除 */
    @ColumnInfo(defaultValue = "0") val urgent: Boolean = false,
    /** 入口最後一次更新的時間 */
    @ColumnInfo(defaultValue = "0") val entryAt: Long = 0,
    /** 已經通知過「入口不見了」，避免重複打擾 */
    @ColumnInfo(defaultValue = "0") val lostNotified: Boolean = false,
    @ColumnInfo(defaultValue = "0") val lastRepliedAt: Long = 0,
    /** 排序用時間：「收到」「早安」這類訊息不會更新它 */
    @ColumnInfo(defaultValue = "0") val bumpAt: Long = 0,
    /** 有兩個以上同名的人，開啟前要先選 */
    @ColumnInfo(defaultValue = "0") val ambiguous: Boolean = false,
    /** 使用者確認過「這些都是同一個人」，不再詢問 */
    @ColumnInfo(defaultValue = "0") val samePerson: Boolean = false,
    /** 只能用名字分辨時的輔助特徵（人物代碼或頭像指紋） */
    @ColumnInfo(defaultValue = "") val identity: String = "",
    /** 使用者自訂的連結代號，例如 brand-a */
    @ColumnInfo(defaultValue = "") val slug: String = "",
    /** 網頁連結用的隨機代號；用名字當識別的聊天室才有，避免被反推出姓名 */
    @ColumnInfo(defaultValue = "") val linkCode: String = "",
) {
    val shownName: String get() = customName?.takeIf { it.isNotBlank() } ?: displayName
    val tagList: List<String> get() = tags.split(',', '，', '、').map { it.trim() }.filter { it.isNotEmpty() }
    /** 連結裡用的代號：自訂 → 隨機 → 原本的 key */
    val linkId: String get() = slug.ifEmpty { linkCode.ifEmpty { key } }
    val sortTime: Long get() = if (bumpAt > 0) bumpAt else lastSeenAt
    val needsChoice: Boolean get() = ambiguous && !samePerson
    val byName: Boolean get() = keySource != "SHORTCUT_ID"
}

object Status {
    const val NONE = 0; const val REPLY = 1; const val DOCS = 2; const val DONE = 3
    val labels = listOf("無", "待回覆", "待補件", "已完成")
}

object Expire {
    const val NONE = 0; const val ARCHIVE = 1; const val DELETE = 2
    val labels = listOf("不處理", "過期後收起來", "過期後刪除（臨時聊天室）")
}

object Alert {
    const val NONE = 0; const val NORMAL = 1; const val SPECIAL = 2; const val VIBRATE = 3; const val INSIST = 4
    val labels = listOf("不另外提醒", "一般提示音", "特別鈴聲", "只震動", "連續響鈴")
}

/** 舊連結代號 → 現在的聊天室。合併、自訂代號、隨機代號都靠這張表。 */
@Entity(tableName = "aliases")
data class AliasEntity(@PrimaryKey val code: String, val target: String)
