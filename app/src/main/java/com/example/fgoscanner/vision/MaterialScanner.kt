package com.example.fgoscanner.vision

import android.content.Context
import android.graphics.Bitmap
import com.example.fgoscanner.data.CellRead
import com.example.fgoscanner.data.GridGeometry
import com.example.fgoscanner.data.Materials
import com.example.fgoscanner.data.ScanSnapshot
import com.example.fgoscanner.data.mergeCounts
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min

/**
 * 两阶段识别：
 * 1) 中文 OCR 一次读取整块素材网格，按文字框坐标把「素材名」和「数量」分配到格子；
 *    素材与格子位置无关，缺素材留空也不会让后面的素材错位。
 * 2) OCR 没读到名字的格子再用图标归一化互相关匹配兜底。
 */
class MaterialScanner(context: Context) {
    private val recognizer = TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())
    private val templates = IconTemplates(context)
    private val namesByLength = Materials.BY_NAME.keys.sortedByDescending { it.length }

    suspend fun scan(
        full: Bitmap,
        geometry: GridGeometry,
    ): ScanSnapshot = withContext(Dispatchers.Default) {
        val left = max(0, min(full.width - 1, (geometry.left * full.width).toInt()))
        val right = max(left + 1, min(full.width, (geometry.right * full.width).toInt()))

        val gridTop = (geometry.top * full.height).toInt()
        val gridBottom = (geometry.bottom * full.height).toInt()
        // 固定每行 216 像素，与 1080p 的游戏区相同。保留原始截图供翻页定位。
        val crop = Bitmap.createBitmap(full, left, gridTop, right - left, gridBottom - gridTop)
        val grid = Bitmap.createScaledBitmap(crop, GRID_WIDTH, ROW_HEIGHT * geometry.rows, true)
        if (crop !== grid && crop !== full) crop.recycle()
        try {
            scanGrid(full, grid, geometry)
        } finally {
            if (grid !== full) grid.recycle()
        }
    }

    private suspend fun scanGrid(full: Bitmap, grid: Bitmap, geometry: GridGeometry): ScanSnapshot {
        val cells = readCellTexts(grid, geometry)
        check(cells.values.any { it.count != null }) { "未读到道具数量，请提高游戏分辨率或关闭画面遮挡后重试。" }
        val reads = mutableListOf<CellRead>()

        val cellWidth = grid.width.toFloat() / geometry.columns
        val cellHeight = grid.height.toFloat() / geometry.rows
        for (row in 0 until geometry.rows) {
            for (col in 0 until geometry.columns) {
                val index = row * geometry.columns + col
                val y0 = (row * cellHeight).toInt()
                val y1 = min(grid.height, ((row + 1) * cellHeight).toInt())
                // 只取米色图标框：左侧留白 + 排除底部「道具」标签与右侧数字区，
                // 与游戏内裁出的图标模板构图一致（见 IconTemplates）。
                val cellX = col * cellWidth
                val iconLeft = (cellX + cellWidth * geometry.iconLeftRatio).toInt()
                val iconRight = min(grid.width, (cellX + cellWidth * geometry.iconRightRatio).toInt())
                val iconTop = y0 + ((y1 - y0) * geometry.iconTopRatio).toInt()
                val iconBottom = y0 + ((y1 - y0) * geometry.iconBottomRatio).toInt()

                val ocrId = cells[index]?.name?.let { Materials.BY_NAME[it]?.id }
                val (iconId, confidence) = if (ocrId == null) {
                    // 在整个图标框上做小幅平移，取最佳相关度（对齐误差容忍）。
                    val cropW = max(1, iconRight - iconLeft)
                    val cropH = max(1, iconBottom - iconTop)
                    var bestId: String? = null
                    var bestScore = -1f
                    // 稀有素材图标细节复杂，不同格子裁图的构图/缩放仍有差异，
                    // 需要更大的位移范围 + 少量缩放搜索才能把匹配分提到 0.9 以上。
                    for ((scale, heightScale) in SCALES) {
                        val sw = max(8, (cropW * scale).toInt())
                        // 有的模板纵向留白更少，保持宽度并单独缩短高度。
                        val sh = max(8, (cropH * heightScale).toInt())
                        for (dy in if (heightScale == 1f) VERTICAL_OFFSETS else OFFSETS) {
                            for (dx in OFFSETS) {
                                val x = (iconLeft + (dx * cellHeight / 252f).toInt() - (sw - cropW) / 2).coerceIn(0, grid.width - sw)
                                val y = (iconTop + (dy * cellHeight / 252f).toInt() - (sh - cropH) / 2).coerceIn(0, grid.height - sh)
                                val iconCrop = Bitmap.createBitmap(grid, x, y, sw, sh)
                                val (cid, score) = templates.classify(iconCrop)
                                iconCrop.recycle()
                                if (cid != null && score > bestScore) {
                                    bestScore = score
                                    bestId = cid
                                }
                            }
                        }
                    }
                    bestId to bestScore.coerceIn(0f, 1f)
                } else null to 1f

                reads += CellRead(
                    col = col,
                    row = row,
                    materialId = ocrId ?: iconId,
                    count = cells[index]?.count ?: 0,
                    confidence = confidence,
                    hasCountUnit = cells[index]?.hasUnit == true
                )
            }
        }
        return ScanSnapshot(
            timestamp = System.currentTimeMillis(),
            imageWidth = full.width,
            imageHeight = full.height,
            reads = reads,
            counts = mergeCounts(reads),
            classItems = cells.values.mapNotNull { it.classItem }.toSet()
        )
    }

    fun close() = recognizer.close()

    private data class CellText(
        val name: String?, val count: Int?, val hasUnit: Boolean = false,
        val classItem: String? = null
    )

    private suspend fun readCellTexts(
        grid: Bitmap,
        geometry: GridGeometry
    ): Map<Int, CellText> {
        val result = recognizer.process(InputImage.fromBitmap(grid, 0)).await()
        val found = mutableMapOf<Int, CellText>()
        for (block in result.textBlocks) {
            for (line in block.lines) {
                val box = line.boundingBox ?: continue
                val cx = (box.centerX().toFloat() / grid.width).coerceIn(0f, 1f)
                val cy = (box.centerY().toFloat() / grid.height).coerceIn(0f, 1f)
                val col = (cx * geometry.columns).toInt().coerceIn(0, geometry.columns - 1)
                val row = (cy * geometry.rows).toInt().coerceIn(0, geometry.rows - 1)
                val index = row * geometry.columns + col
                val text = line.text.trim()

                val name = namesByLength.firstOrNull { text.contains(it) }
                // 游戏里大数字带千分位（如 "1,374个"），必须去掉逗号再转整数，
                // 否则 \d+ 只会取到逗号前的 "1"，把 1374 记成 1。
                val inQuantityArea = cy * geometry.rows - row in 0.42f..0.86f
                val count = if (inQuantityArea) NUMBER.find(text)?.value?.replace(",", "")?.toIntOrNull() else null
                val previous = found[index] ?: CellText(null, null)
                found[index] = CellText(
                    name = name ?: previous.name,
                    count = count ?: previous.count,
                    hasUnit = if (count != null) text.endsWith("个") else previous.hasUnit,
                    classItem = ClassItem.find(text)?.value ?: previous.classItem
                )
            }
        }
        return found
    }

    private companion object {
        const val GRID_WIDTH = 1310
        const val ROW_HEIGHT = 216
        val ClassItem = Regex("[剑弓枪骑术暗杀狂]阶(?:银棋|金像)")
        val NUMBER = Regex("[\\d,]+")
        val OFFSETS = intArrayOf(-12, -9, -6, -3, 0, 6, 12)
        // 部分实拍模板（如封魔之灯）起点比卡片顶端低约 10% 行高。
        val VERTICAL_OFFSETS = OFFSETS + intArrayOf(15, 18, 21, 24)
        val SCALES = listOf(.9f to .9f, 1f to 1f, 1f to .93f, 1.1f to 1.1f)
    }

}
