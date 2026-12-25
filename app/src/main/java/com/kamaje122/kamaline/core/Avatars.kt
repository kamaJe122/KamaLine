package com.kamaje122.kamaline.core

import android.app.Notification
import android.app.Person
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.Icon
import android.os.Bundle
import android.os.Parcelable
import com.kamaje122.kamaline.data.ChatEntity
import java.io.File

/** 頭像：從通知存下縮圖，沒有頭像時用名字第一個字加顏色。 */
object Avatars {
    private const val SIZE = 128
    val PALETTE = intArrayOf(
        0xFF1E88E5.toInt(), 0xFFE53935.toInt(), 0xFF43A047.toInt(), 0xFFFB8C00.toInt(),
        0xFF8E24AA.toInt(), 0xFF00897B.toInt(), 0xFF6D4C41.toInt(), 0xFF3949AB.toInt(),
    )
    val PALETTE_NAMES = listOf("藍", "紅", "綠", "橘", "紫", "青", "咖啡", "靛")

    private fun dir(c: Context) = File(c.filesDir, "avatars").apply { mkdirs() }
    fun file(c: Context, key: String) = File(dir(c), "$key.png")
    fun load(c: Context, key: String): Bitmap? = file(c, key).takeIf { it.exists() }?.let { runCatching { BitmapFactory.decodeFile(it.path) }.getOrNull() }
    fun delete(c: Context, key: String) { file(c, key).delete() }
    fun deleteAll(c: Context) { dir(c).listFiles()?.forEach { it.delete() } }

    fun bitmapOf(c: Context, icon: Icon?): Bitmap? = runCatching {
        val d = icon?.loadDrawable(c) ?: return null
        Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888).also { b ->
            val cv = Canvas(b); d.setBounds(0, 0, SIZE, SIZE); d.draw(cv)
        }
    }.getOrNull()

    fun save(c: Context, key: String, b: Bitmap) = runCatching {
        file(c, key).outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 90, it) }
    }

    /** 差異雜湊（dHash）：同一張頭像會得到幾乎一樣的 64 個位元。 */
    fun fingerprint(b: Bitmap): String {
        val s = Bitmap.createScaledBitmap(b, 9, 8, true)
        var h = 0L
        fun lum(x: Int, y: Int): Int { val p = s.getPixel(x, y); return Color.red(p) * 3 + Color.green(p) * 6 + Color.blue(p) }
        for (y in 0 until 8) for (x in 0 until 8) h = (h shl 1) or (if (lum(x, y) > lum(x + 1, y)) 1L else 0L)
        return "%016x".format(h)
    }

    /** 同名辨識用的特徵；群組的頭像可能是發言者，所以不採用。 */
    fun identityOf(n: Notification, avatar: Bitmap?, isGroup: Boolean): String {
        if (isGroup) return ""
        personKey(n.extras)?.let { return "p:$it" }
        val f = avatar?.let { fingerprint(it) } ?: return ""
        return if (f == "0000000000000000") "" else "a:$f" // 單色圖無法分辨
    }

    @Suppress("DEPRECATION")
    private fun personKey(extras: Bundle): String? = runCatching {
        val last = extras.getParcelableArray(Notification.EXTRA_MESSAGES)?.lastOrNull() as? Bundle
        val p = last?.getParcelable<Parcelable>("sender_person") as? Person
        (p?.key ?: p?.uri)?.takeIf { it.isNotBlank() }
    }.getOrNull()

    fun colorOf(chat: ChatEntity, folderColor: Int = 0): Int = when {
        chat.color != 0 -> chat.color
        folderColor != 0 -> folderColor
        else -> PALETTE[(chat.key.hashCode() and 0x7fffffff) % PALETTE.size]
    }

    /** 圓形圖示：有頭像用頭像（外圈是標記色），否則用第一個字。 */
    fun badge(c: Context, chat: ChatEntity, name: String, color: Int, useAvatar: Boolean = true, size: Int = 144): Bitmap {
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val cv = Canvas(out); val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val r = size / 2f
        p.color = color; cv.drawCircle(r, r, r, p)
        val pic = if (useAvatar) load(c, chat.key) else null
        if (pic != null) {
            val w = size * 0.07f
            cv.save(); cv.clipPath(Path().apply { addCircle(r, r, r - w, Path.Direction.CW) })
            cv.drawBitmap(pic, Rect(0, 0, pic.width, pic.height), RectF(w, w, size - w, size - w), p); cv.restore()
        } else {
            p.color = Color.WHITE; p.textAlign = Paint.Align.CENTER; p.textSize = size * 0.5f; p.isFakeBoldText = true
            val ch = initial(name)
            cv.drawText(ch, r, r - (p.ascent() + p.descent()) / 2, p)
        }
        return out
    }

    fun initial(name: String): String {
        val t = name.trim(); if (t.isEmpty()) return "?"
        return String(Character.toChars(t.codePointAt(0)))
    }
}
