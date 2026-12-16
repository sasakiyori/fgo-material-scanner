package com.example.fgoscanner.data

/**
 * 材料网格在截图中的归一化位置（0f..1f）。
 * 根据当前画面的卡片和屏幕尺寸自动计算。
 * iconLeftRatio / iconRightRatio / iconTopRatio / iconBottomRatio 是"单元格内图标框"的四边比例，
 * 只取米色图标框、排除底部「道具」标签与右侧数字区，使其与游戏内裁出的图标模板构图一致。
 */
data class GridGeometry(
    val left: Float = 0.214f,
    val top: Float = 0.14f,
    val right: Float = 0.76f,
    val bottom: Float = 0.96f,
    val columns: Int = 2,
    val rows: Int = 4,
    val iconLeftRatio: Float = 0.01f,
    val iconTopRatio: Float = 0.02f,
    val iconBottomRatio: Float = 0.84f,
    val iconRightRatio: Float = 0.28f,
) {
    init {
        require(columns in 1..12 && rows in 1..12) { "网格行列数超出范围" }
        require(right > left && bottom > top) { "网格区域无效" }
    }
}

data class CellRead(
    val col: Int,
    val row: Int,
    val materialId: String?,
    val count: Int,
    val confidence: Float,
    val hasCountUnit: Boolean = false
)

internal fun mergeCounts(reads: List<CellRead>): Map<String, Int> {
    // OCR 偶尔把「个」当成 1。优先采用带单位的读数，多屏有分歧时先按票数选。
    return reads.filter { it.materialId != null && it.count > 0 }
        .groupBy { it.materialId!! }
        .mapValues { (_, candidates) ->
            val reliable = candidates.filter { it.hasCountUnit }.ifEmpty { candidates }
            reliable.groupingBy { it.count }.eachCount().maxBy { it.value }.key
        }
}

data class ScanSnapshot(
    val timestamp: Long,
    val imageWidth: Int,
    val imageHeight: Int,
    val reads: List<CellRead>,
    val counts: Map<String, Int>,
    val classItems: Set<String> = emptySet()
)
