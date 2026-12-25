package com.kamaje122.kamaline.core

import android.content.ContentUris
import android.content.Context
import android.provider.CalendarContract.Instances
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** 從手機行事曆找出空檔，插進回覆。 */
object FreeSlots {
    data class Busy(val start: LocalDateTime, val end: LocalDateTime)

    fun find(
        busy: List<Busy>, from: LocalDateTime, days: Int = 7, open: Int = 9, close: Int = 21, minutes: Long = 60, max: Int = 6,
    ): List<LocalDateTime> {
        val out = mutableListOf<LocalDateTime>()
        for (d in 0 until days) {
            val day: LocalDate = from.toLocalDate().plusDays(d.toLong())
            var t = day.atTime(open, 0)
            var perDay = 0
            while (!t.plusMinutes(minutes).isAfter(day.atStartOfDay().plusHours(close.toLong())) && out.size < max && perDay < 2) {
                val e = t.plusMinutes(minutes)
                val hit = busy.firstOrNull { it.start < e && it.end > t }
                if (t.isAfter(from) && hit == null) { out += t; perDay++; t = t.plusHours(3) } else t = t.plusMinutes(60)
            }
        }
        return out
    }

    fun text(slots: List<LocalDateTime>): String = slots.joinToString("、") {
        "${it.monthValue}/${it.dayOfMonth}（${"一二三四五六日"[it.dayOfWeek.value - 1]}）%02d:%02d".format(it.hour, it.minute)
    }

    /** 需要 READ_CALENDAR 權限，由畫面先要求。 */
    fun fromCalendar(context: Context, days: Int = 7): List<LocalDateTime> {
        val zone = ZoneId.systemDefault(); val now = System.currentTimeMillis()
        val uri = Instances.CONTENT_URI.buildUpon().also {
            ContentUris.appendId(it, now); ContentUris.appendId(it, now + days * 86_400_000L)
        }.build()
        val busy = mutableListOf<Busy>()
        context.contentResolver.query(uri, arrayOf(Instances.BEGIN, Instances.END, Instances.ALL_DAY), null, null, null)?.use { c ->
            while (c.moveToNext()) if (c.getInt(2) == 0) busy += Busy(
                Instant.ofEpochMilli(c.getLong(0)).atZone(zone).toLocalDateTime(), Instant.ofEpochMilli(c.getLong(1)).atZone(zone).toLocalDateTime(),
            )
        }
        return find(busy, LocalDateTime.now(), days)
    }
}
