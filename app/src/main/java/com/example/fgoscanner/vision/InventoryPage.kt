package com.example.fgoscanner.vision

import android.graphics.Bitmap
import com.example.fgoscanner.data.GridGeometry
import kotlin.math.abs
import kotlin.math.roundToInt

/** 仅采样卡片内部，避开动态背景。滚动条只判断首尾，不用它估算翻页距离。 */
internal class InventoryPage internal constructor(
    val grid: GridGeometry,
    val thumbX: Float,
    val thumbY: Float,
    val atTop: Boolean,
    val atBottom: Boolean,
    private val rows: List<IntArray>
) {
    fun overlap(next: InventoryPage): Int {
        // 相似图标可能同时匹配多个偏移量，选整段平均误差最小的那个。
        var best = 0
        var lowest = Float.MAX_VALUE
        for (n in minOf(rows.size, next.rows.size) downTo 1) {
            val errors = (0 until n).map { difference(rows[rows.size - n + it], next.rows[it]) }
            val mean = errors.average().toFloat()
            if (errors.all { it < 11f } && mean < lowest) {
                best = n
                lowest = mean
            }
        }
        return best
    }

    private fun difference(a: IntArray, b: IntArray): Float {
        var diff = 0
        for (i in a.indices) diff += abs(a[i] - b[i])
        return diff.toFloat() / a.size
    }

    companion object {
        fun isAtTop(thumbStart: Int, height: Int, firstRowTop: Float): Boolean =
            thumbStart <= .166f * height && firstRowTop in .15f..0.175f

        fun detect(image: Bitmap): InventoryPage? {
            val w = image.width
            val h = image.height
            // 横屏游戏的卡片和滚动条相对屏幕中线按高度缩放。
            fun x(offset: Float) = (w / 2f + offset * h).roundToInt()
            val barX = x(.851f)
            if (barX !in 0 until w) return null
            val pixels = IntArray(h)
            fun bands(column: Int, white: Boolean): List<IntRange> {
                image.getPixels(pixels, 0, 1, column, 0, 1, h)
                val result = mutableListOf<IntRange>()
                var start = -1
                for (y in (h * .14f).toInt() until h) {
                    val c = pixels[y]
                    val r = c shr 16 and 255
                    val g = c shr 8 and 255
                    val b = c and 255
                    val hit = if (white) minOf(r, g, b) > 205
                        else r in 40..140 && g in 80..170 && b in 130..220 && b > r + 30
                    if (hit && start < 0) start = y
                    if (!hit && start >= 0) {
                        if (y - start >= .054f * h) result += start until y
                        start = -1
                    }
                }
                return result
            }

            val thumb = bands(barX, true).singleOrNull() ?: return null
            // 左列探测可覆盖最后只剩一个道具的情况。过滤视口上下被截断的行。
            val step = .20f * h
            val centers = bands(x(-.26f), false)
                .filter { it.count() in (.075f * h).toInt()..(.096f * h).toInt() }
                .map { (it.first + it.last) / 2f }
                .filter { it >= .247f * h && it <= .922f * h }
            if (centers.size < 2 || centers.zipWithNext().any { (a, b) -> abs(b - a - step) > .008f * h }) return null
            val top = centers.first() - .58f * step
            val grid = GridGeometry(
                left = x(-.635f).toFloat() / w, right = x(.578f).toFloat() / w,
                top = top / h, bottom = minOf(1f, (top + centers.size * step) / h),
                rows = centers.size
            )
            val rows = centers.map { center ->
                // 两列图标和文字的亮度样本，允许少量抗锯齿误差。
                IntArray(2 * 48 * 12) { i ->
                    val col = i / (48 * 12)
                    val px = x(-.625f + col * .616f + (i % 48) * .012f)
                    val py = (center - .10f * h + (i / 48 % 12) * .012f * h).roundToInt()
                    val c = image.getPixel(px, py)
                    ((c shr 16 and 255) + (c shr 8 and 255) + (c and 255)) / 3
                }
            }
            return InventoryPage(grid, barX.toFloat(), (thumb.first + thumb.last) / 2f,
                isAtTop(thumb.first, h, grid.top), thumb.last >= .947f * h, rows)
        }
    }
}
