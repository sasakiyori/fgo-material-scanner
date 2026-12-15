package com.example.fgoscanner.vision

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.example.fgoscanner.data.Materials
import kotlin.math.sqrt

/**
 * 从 assets/icons/<materialId>.png 读取模板图标，用归一化互相关匹配。
 * 模板来自游戏内截图裁图、运行时也是同一游戏的裁图，但不同格子的渲染尺寸/位置略有差异，
 * 因此对每个格子在少量位移与缩放下搜索最佳相关度。
 */
class IconTemplates(context: Context) {
    private class Template(val id: String, val vector: FloatArray, val coarse: FloatArray)

    private val templates: List<Template> = load(context.applicationContext)

    /**
     * 对已裁好的图标框做纯匹配，返回 (素材 id, 置信度 0..1)，低于阈值时 id 为 null。
     * 小幅位移搜索由调用方 MaterialScanner 平移整个裁框完成，这里保持单一职责。
     */
    fun classify(crop: Bitmap): Pair<String?, Float> {
        if (templates.isEmpty() || crop.width < 8 || crop.height < 8) return null to 0f

        val vector = vectorOf(crop)
        var best: Template? = null
        var bestScore = -1f
        for (template in templates) {
            val score = correlation(vector, template.vector)
            if (score > bestScore) {
                bestScore = score
                best = template
            }
        }
        val match = best ?: return null to 0f
        // 细节受缩放和抗锯齿影响时，用同一候选的分块均值复核整体轮廓。
        if (bestScore in 0.56f..MIN_SCORE) {
            val shape = correlation(pool(vector), match.coarse)
            if (shape >= 0.82f) return match.id to shape.coerceAtMost(1f)
        }
        return (if (bestScore >= MIN_SCORE) match.id else null) to bestScore.coerceIn(0f, 1f)
    }

    private fun load(context: Context): List<Template> {
        val result = mutableListOf<Template>()
        try {
            val names = context.assets.list("icons") ?: return result
            for (name in names) {
                if (!name.endsWith(".png", ignoreCase = true)) continue
                val id = name.removeSuffix(".png")
                if (id !in Materials.BY_ID) continue
                val bitmap = context.assets.open("icons/$name").use { BitmapFactory.decodeStream(it) }
                    ?: continue
                // 模板来自游戏内截图裁图。裁掉底部文字带、保留完整米色框，
                // 使其与 MaterialScanner 运行时的游戏裁图构图一致。
                val art = Bitmap.createBitmap(
                    bitmap,
                    0,
                    0,
                    bitmap.width,
                    (bitmap.height * TEMPLATE_TOP_RATIO).toInt().coerceAtLeast(1)
                )
                val vector = vectorOf(art)
                result += Template(id, vector, pool(vector))
                art.recycle()
                bitmap.recycle()
            }
        } catch (_: Exception) {
            // 没有模板时 App 仍可用，只是所有格子显示为未识别。
        }
        return result
    }

    // 每个通道已经居中。2×2 池化后重新归一化。
    private fun pool(v: FloatArray): FloatArray {
        val side = SIZE / 2
        val result = FloatArray(3 * side * side)
        for (c in 0..2) {
            val start = c * side * side
            var squares = 0f
            for (y in 0 until side) for (x in 0 until side) {
                val i = c * SIZE * SIZE + 2 * (y * SIZE + x)
                val value = v[i] + v[i + 1] + v[i + SIZE] + v[i + SIZE + 1]
                result[start + y * side + x] = value
                squares += value * value
            }
            val scale = side / sqrt(squares.coerceAtLeast(1e-6f))
            for (i in start until start + side * side) result[i] *= scale
        }
        return result
    }

    /** 24×24 RGB，逐通道做均值/标准差归一化，对整体亮度差异不敏感。 */
    private fun vectorOf(source: Bitmap): FloatArray {
        val scaled = if (source.width == SIZE && source.height == SIZE) {
            source
        } else {
            Bitmap.createScaledBitmap(source, SIZE, SIZE, true)
        }
        val pixels = IntArray(SIZE * SIZE)
        scaled.getPixels(pixels, 0, SIZE, 0, 0, SIZE, SIZE)
        if (scaled !== source) scaled.recycle()

        val count = pixels.size
        val result = FloatArray(count * 3)
        for (channel in 0..2) {
            var sum = 0f
            for (i in 0 until count) sum += channelValue(pixels[i], channel)
            val mean = sum / count
            var variance = 0f
            for (i in 0 until count) {
                val d = channelValue(pixels[i], channel) - mean
                variance += d * d
            }
            val sd = sqrt(variance / count).coerceAtLeast(1f)
            for (i in 0 until count) {
                result[channel * count + i] = (channelValue(pixels[i], channel) - mean) / sd
            }
        }
        return result
    }

    private fun channelValue(argb: Int, channel: Int): Float = when (channel) {
        0 -> ((argb shr 16) and 0xFF).toFloat()
        1 -> ((argb shr 8) and 0xFF).toFloat()
        else -> (argb and 0xFF).toFloat()
    }

    private fun correlation(a: FloatArray, b: FloatArray): Float {
        var dot = 0f
        var i = 0
        while (i < a.size) {
            dot += a[i] * b[i]
            i++
        }
        return dot / a.size
    }

    private companion object {
        const val SIZE = 24
        // 清单内素材最低 0.80、清单外最高 0.66，取 0.75 可干净分开。
        const val MIN_SCORE = 0.75f
        const val TEMPLATE_TOP_RATIO = 0.88f
    }
}
