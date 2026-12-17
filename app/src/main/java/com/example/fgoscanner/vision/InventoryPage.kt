package com.example.fgoscanner.vision

import android.graphics.Bitmap
import com.example.fgoscanner.data.GridGeometry
import kotlin.math.abs
import kotlin.math.roundToInt

/** 比 16:9 窄的横屏上下有装饰边。定位使用游戏区坐标，OCR 和手势使用整屏坐标。 */
internal class InventoryViewport(private val width: Int, private val screenHeight: Int) {
    val height = minOf(screenHeight, (width * 9f / 16).roundToInt())
    val offsetY = (screenHeight - height) / 2
    fun x(offset: Float) = (width / 2f + offset * height).roundToInt()
    fun screenY(fraction: Float) = offsetY + height * fraction
    fun gridY(localY: Float) = (offsetY + localY.coerceIn(0f, height.toFloat())) / screenHeight
}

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

        fun detect(image: Bitmap, viewport: InventoryViewport): InventoryPage =
            detect(BitmapPixels(image), viewport)

        internal fun detect(image: InventoryPixels, viewport: InventoryViewport): InventoryPage {
            require(image.width > image.height) { "请保持横屏后重新截取。" }
            val h = viewport.height
            val pixels = IntArray(h)
            fun bands(column: Int, white: Boolean): List<IntRange> {
                if (column !in 0 until image.width) return emptyList()
                image.readLine(column, viewport.offsetY, pixels, vertical = true)
                return findBands(pixels, white)
            }

            // 在预期滑块附近找白色竖条，优先选择中心附近、连续长度足够的候选。
            val bar = offsets(12).firstNotNullOfOrNull { i ->
                val x = viewport.x(.851f + i * .005f)
                bands(x, true).singleOrNull()?.let { x to it }
            } ?: run {
                val black = (1..7).all { i -> (1..5).all { j ->
                    image.getPixel(image.width * i / 8, image.height * j / 6) and 0xf8f8f8 == 0
                } }
                throw PageNotFound(if (black) "系统返回黑屏，请保持游戏可见，检查截图权限或模拟器渲染设置。"
                    else "未找到右侧滚动条，请打开「持有道具一览」并关闭遮挡窗口。")
            }
            val (barX, thumb) = bar
            val shift = barX - viewport.x(.851f)
            // 蓝色数量框中部通常没有文字。多点采样，取最多完整行的连续序列。
            val centers = listOf(-.26f, -.30f, -.23f, .356f, .316f).map { x ->
                rowCenters(bands(viewport.x(x) + shift, false), h)
            }.maxBy { it.size }
            if (centers.size < 2) throw PageNotFound("未识别到连续的道具卡片，请关闭弹窗并检查游戏布局。")
            val step = (centers.last() - centers.first()) / (centers.size - 1)
            val top = centers.first() - .58f * step

            // 沿数量框中线测量左右两列的起点，使用多行中位数降低文字干扰。
            fun panelStart(expected: Float): Int? {
                val from = (viewport.x(expected - .08f) + shift).coerceAtLeast(0)
                val until = (viewport.x(expected + .08f) + shift).coerceAtMost(image.width)
                if (until <= from) return null
                val line = IntArray(until - from)
                val starts = centers.mapNotNull { center ->
                    image.readLine(from, viewport.offsetY + center.roundToInt(), line, vertical = false)
                    var run = 0
                    val minRun = maxOf(2, (h * .012f).roundToInt())
                    for (i in line.indices) {
                        run = if (isBlue(line[i])) run + 1 else 0
                        if (run == minRun) return@mapNotNull from + i - run + 1
                    }
                    null
                }.sorted()
                return starts.getOrNull(starts.size / 2)
            }
            val first = panelStart(-.45f)
            val second = panelStart(.166f)
            val pitch = if (first != null && second != null &&
                second - first in (.59f * h).roundToInt()..(.64f * h).roundToInt()
            ) (second - first).toFloat() else .616f * h
            val scale = pitch / .616f
            val left = if (first != null && abs(first - viewport.x(-.45f) - shift) < .04f * h)
                first - .185f * scale else viewport.x(-.635f) + shift.toFloat()
            val right = left + 1.213f * scale
            if (left < 0 || right > image.width) throw PageNotFound("道具列表显示不完整，请全屏打开游戏。")
            val grid = GridGeometry(
                left = left / image.width, right = right / image.width,
                top = viewport.gridY(top), bottom = viewport.gridY(top + centers.size * step),
                rows = centers.size
            )
            val rows = centers.map { center ->
                IntArray(2 * 48 * 12) { i ->
                    val col = i / (48 * 12)
                    val px = (left + col * pitch + (.01f + (i % 48) * .012f) * scale).roundToInt()
                    val py = (center + (i / 48 % 12 * .06f - .5f) * step).roundToInt()
                    val c = image.getPixel(px, viewport.offsetY + py)
                    ((c shr 16 and 255) + (c shr 8 and 255) + (c and 255)) / 3
                }
            }
            return InventoryPage(grid, barX.toFloat(), viewport.offsetY + (thumb.first + thumb.last) / 2f,
                isAtTop(thumb.first, h, top / h), thumb.last >= .947f * h, rows)
        }

        private fun offsets(limit: Int) = listOf(0) + (1..limit).flatMap { listOf(-it, it) }

        private fun isBlue(c: Int): Boolean {
            val r = c shr 16 and 255
            val g = c shr 8 and 255
            val b = c and 255
            return r in 40..140 && g in 80..170 && b in 130..220 && b > r + 30
        }

        internal fun findBands(pixels: IntArray, white: Boolean): List<IntRange> {
            val result = mutableListOf<IntRange>()
            var start = -1
            for (y in (pixels.size * .14f).toInt()..pixels.size) {
                val c = pixels.getOrNull(y) ?: 0
                val hit = if (white) minOf(c shr 16 and 255, c shr 8 and 255, c and 255) > 205 else isBlue(c)
                if (hit && start < 0) start = y
                if (!hit && start >= 0) {
                    if (y - start >= .054f * pixels.size) result += start until y
                    start = -1
                }
            }
            return result
        }

        internal fun rowCenters(bands: List<IntRange>, h: Int): List<Float> {
            val centers = bands.filter { it.count() in (.075f * h).toInt()..(.096f * h).toInt() }
                .map { (it.first + it.last) / 2f }
                .filter { it >= .247f * h && it <= .922f * h }
            if (centers.zipWithNext().any { (a, b) -> abs(b - a - .20f * h) > .008f * h }) return emptyList()
            return centers
        }
    }
}

/** 按需读取行列，避免为定位复制整张截图。 */
internal interface InventoryPixels {
    val width: Int
    val height: Int
    fun getPixel(x: Int, y: Int): Int
    fun readLine(x: Int, y: Int, out: IntArray, vertical: Boolean)
}

private class BitmapPixels(private val bitmap: Bitmap) : InventoryPixels {
    override val width = bitmap.width
    override val height = bitmap.height
    override fun getPixel(x: Int, y: Int) = bitmap.getPixel(x, y)
    override fun readLine(x: Int, y: Int, out: IntArray, vertical: Boolean) {
        val stride = if (vertical) 1 else out.size
        bitmap.getPixels(out, 0, stride, x, y, stride, if (vertical) out.size else 1)
    }
}

internal class PageNotFound(message: String) : Exception(message)
