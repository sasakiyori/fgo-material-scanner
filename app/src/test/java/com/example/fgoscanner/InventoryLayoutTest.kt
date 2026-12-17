package com.example.fgoscanner

import com.example.fgoscanner.vision.InventoryPage
import com.example.fgoscanner.vision.InventoryPixels
import com.example.fgoscanner.vision.InventoryViewport
import com.example.fgoscanner.vision.PageNotFound
import org.junit.Assert.*
import org.junit.Test

class InventoryLayoutTest {
    // 仅合成检测需要的颜色块，不使用玩家截图。
    private class Frame(
        override val width: Int,
        override val height: Int,
        val pixel: (Int, Int) -> Int
    ) : InventoryPixels {
        override fun getPixel(x: Int, y: Int): Int {
            require(x in 0 until width && y in 0 until height)
            return pixel(x, y)
        }

        override fun readLine(x: Int, y: Int, out: IntArray, vertical: Boolean) {
            for (i in out.indices) out[i] = if (vertical) getPixel(x, y + i) else getPixel(x + i, y)
        }
    }

    @Test fun locateShiftedCardsAndScrollBarAcrossScreens() {
        for ((w, h) in listOf(960 to 540, 1280 to 800, 1600 to 1200, 2400 to 1080, 2560 to 1080)) {
            val viewport = InventoryViewport(w, h)
            val size = minOf(w * 9 / 16, h)
            for (shift in listOf(-.035f, 0f, .02f)) {
                val frame = Frame(w, h) { x, y ->
                    val dx = (x - w / 2f) / size - shift
                    val dy = (y - (h - size) / 2f) / size
                    when {
                        dx in .843f..0.859f && dy in .162f..0.225f -> 0xffffff
                        (dx in -.45f..-0.08f || dx in .166f..0.536f) &&
                            (0..3).any { dy - it * .20f in .236f..0.323f } -> 0x4064a0
                        else -> 0
                    }
                }
                val page = InventoryPage.detect(frame, viewport)
                assertTrue(page.atTop)
                assertFalse(page.atBottom)
                assertEquals(4, page.grid.rows)
                assertEquals(w / 2f + (shift - .635f) * size, page.grid.left * w, 2f)
                assertEquals((h - size) / 2f + .1635f * size, page.grid.top * h, 2f)
                assertEquals(w / 2f + (.851f + shift) * size, page.thumbX, .01f * size)
            }
        }
    }

    @Test fun useMeasuredPitchAndRowHeightWhenOneColumnIsObscured() {
        val frame = Frame(1920, 1080) { x, y ->
            when {
                x in 1871..1887 && y in 960..1026 -> 0xffffff
                x in 670..690 -> 0
                (x in 474..890 || x in 1154..1570) &&
                    (0..2).any { y - it * 221 in 310..403 } -> 0x4064a0
                else -> 0
            }
        }
        val page = InventoryPage.detect(frame, InventoryViewport(1920, 1080))
        assertFalse(page.atTop)
        assertTrue(page.atBottom)
        assertEquals(3, page.grid.rows)
        assertEquals(221f, (page.grid.bottom - page.grid.top) * 1080 / 3, .01f)
        assertEquals(680f / .616f * 1.213f, (page.grid.right - page.grid.left) * 1920, .01f)
    }

    @Test fun explainWhyDetectionFailed() {
        fun reason(frame: Frame) = assertThrows(PageNotFound::class.java) {
            InventoryPage.detect(frame, InventoryViewport(frame.width, frame.height))
        }.message.orEmpty()
        assertTrue(reason(Frame(1280, 720) { _, _ -> 0 }).contains("黑屏"))
        assertTrue(reason(Frame(1280, 720) { _, _ -> 0x888888 }).contains("滚动条"))
        assertTrue(reason(Frame(1280, 720) { _, y -> if (y in 120..165) 0xffffff else 0 }).contains("卡片"))
        assertThrows(IllegalArgumentException::class.java) {
            InventoryPage.detect(Frame(720, 1280) { _, _ -> 0 }, InventoryViewport(720, 1280))
        }
    }
}
