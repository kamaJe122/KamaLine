package com.kamaje122.kamaline.core

import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * 回覆範本。可用的寫法：
 * - `{時間}` `{日期}` `{星期}` `{稱呼}`：自動帶入
 * - `{+10分}`：十分鐘後的時間
 * - `[地點]`、`[箱數:30]`：送出前要填的空格，冒號後是預設值
 * - `1月：新年快樂`：只在那個月出現
 */
object Templates {
    data class Blank(val label: String, val default: String)

    private val BLANK = Regex("\\[([^\\[\\]:：]+)(?:[:：]([^\\[\\]]*))?]")
    private val PLUS = Regex("\\{\\+(\\d{1,4})分?\\}")
    private val MONTH = Regex("^(\\d{1,2}(?:,\\d{1,2})*)月[:：]\\s*(.+)$", RegexOption.DOT_MATCHES_ALL)
    private val HM = DateTimeFormatter.ofPattern("HH:mm")
    private const val WEEK = "一二三四五六日"

    /** 這個月該出現的範本（已去掉月份前綴）。 */
    fun forMonth(all: List<String>, month: Int): List<String> = all.mapNotNull { t ->
        val m = MONTH.find(t.trim()) ?: return@mapNotNull t
        m.groupValues[2].takeIf { month.toString() in m.groupValues[1].split(',').map { it.trim() } }
    }

    fun blanks(t: String): List<Blank> = BLANK.findAll(t).map { Blank(it.groupValues[1], it.groupValues[2]) }.distinctBy { it.label }.toList()

    fun fill(t: String, name: String, now: LocalDateTime = LocalDateTime.now(), values: Map<String, String> = emptyMap()): String {
        var s = BLANK.replace(t) { m -> values[m.groupValues[1]] ?: m.groupValues[2] }
        s = PLUS.replace(s) { m -> now.plusMinutes(m.groupValues[1].toLong()).format(HM) }
        return s.replace("{時間}", now.format(HM))
            .replace("{日期}", "${now.monthValue}/${now.dayOfMonth}")
            .replace("{星期}", "星期" + WEEK[now.dayOfWeek.value - 1])
            .replace("{稱呼}", name)
    }
}
