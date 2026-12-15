package com.example.fgoscanner.analysis

import com.example.fgoscanner.data.FarmNode
import com.example.fgoscanner.data.GroupKey
import com.example.fgoscanner.data.Material
import com.example.fgoscanner.data.Materials
import kotlin.math.max
import kotlin.math.min

data class MaterialGap(
    val material: Material,
    val current: Int,
    val target: Int,
    val deficit: Int,
    val weight: Double
)

data class NodeScore(
    val node: FarmNode,
    val score: Double,
    val coveredMaterials: Int,
    val reason: String
)

data class AnalysisResult(
    val gaps: List<MaterialGap>,
    val meanDeficit: Double,
    val medianDeficit: Double,
    val dominant: MaterialGap?,
    val rankedNodes: List<NodeScore>,
    /** 素材详情展示顺序：按推荐刷本优先级对应的职阶组排序，未参与推荐的组附在末尾。 */
    val groupOrder: List<GroupKey>,
    val summary: String,
    val preferred: NodeScore?
) {
    val topNodes = rankedNodes.filter { it.coveredMaterials > 0 }.take(3)

    fun deficitsFor(node: NodeScore) = gaps.filter {
        it.deficit > 0 && it.material.id in node.node.materialIds && node.node.rateOf(it.material.id) > 0
    }.sortedByDescending { it.deficit }
}

/**
 * 木桶效应：
 * - 若某一项缺口显著大于其它项（同时超过均值与中位数的 1.5 倍，且是第二名的 1.4 倍），
 *   视为唯一短板，优先刷能补它的本；
 * - 否则按"均值 + 中位数"混合权重打分，再用有限次数的边际收益（min(掉率×次数, 缺口)）
 *   避免把已经刷满的材料重复计入收益。
 */
object GapAnalyzer {
    private const val HORIZON_RUNS = 10

    fun analyze(
        counts: Map<String, Int>,
        targets: Map<String, Int>,
        nodes: List<FarmNode>
    ): AnalysisResult {
        val gaps = Materials.ALL.map { material ->
            val current = counts[material.id] ?: 0
            val target = targets[material.id] ?: Materials.DEFAULT_TARGET
            val deficit = (target - current).coerceAtLeast(0)
            MaterialGap(material, current, target, deficit, 0.0)
        }

        val positive = gaps.filter { it.deficit > 0 }.map { it.deficit.toDouble() }.sorted()
        val mean = if (positive.isEmpty()) 0.0 else positive.average()
        val median = if (positive.isEmpty()) 0.0 else positive[positive.size / 2]

        val weighted = gaps.map { gap ->
            val score = if (gap.deficit <= 0) 0.0 else {
                val meanPart = if (mean > 0.0) gap.deficit / mean else 1.0
                val medianPart = if (median > 0.0) gap.deficit / median else 1.0
                0.6 * meanPart + 0.4 * medianPart
            }
            gap.copy(weight = score)
        }

        val descending = weighted.sortedByDescending { it.deficit }
        val dominant = if (
            descending.size >= 2 && descending[0].deficit > 0 &&
            descending[0].deficit >= max(mean * 1.5, median * 1.5) &&
            descending[0].deficit >= descending[1].deficit * 1.4
        ) descending[0] else null

        val byId = weighted.associateBy { it.material.id }
        val ranked = nodes.map { node ->
            var value = 0.0
            var covered = 0
            val contributors = mutableListOf<String>()
            for (id in node.materialIds) {
                val gap = byId[id] ?: continue
                if (gap.deficit <= 0) continue
                val expected = node.rateOf(id) * HORIZON_RUNS
                val filled = min(expected, gap.deficit.toDouble())
                if (filled <= 0.0) continue
                value += gap.weight * filled
                covered++
                contributors += "${gap.material.name}(缺${gap.deficit})"
            }
            val score = value / node.apCost.coerceAtLeast(1)
            val reason = if (contributors.isEmpty()) "该本没有纳入统计的缺口材料"
            else "补足：${contributors.joinToString("、")}"
            NodeScore(node, score, covered, reason)
        }.sortedByDescending { it.score }

        // 推荐刷本顺序 → 职阶组顺序；被关闭/未参与推荐的组放在末尾，保证 48 种素材仍全部展示。
        val recommendedGroups = ranked.mapNotNull { it.node.group }
        val groupOrder = recommendedGroups + GroupKey.values().filter { it !in recommendedGroups }

        val preferred = ranked.firstOrNull {
            it.coveredMaterials > 0 && (dominant == null || dominant.material.id in it.node.materialIds)
        }
        val summary = if (dominant != null) {
            "木桶短板是「${dominant.material.name}」，还差 ${dominant.deficit} 个，" +
                "明显高于均值 ${fmt(mean)} 和中位数 ${fmt(median)}。" +
                if (preferred != null) " 建议优先刷「${preferred.node.name}」。" else " 请检查该材料的刷取本是否已勾选。"
        } else if (positive.isEmpty()) {
            "所有材料都已达到期望值，暂时不需要刷本。"
        } else {
            "有 ${positive.size} 项材料存在缺口：均值 ${fmt(mean)}、中位数 ${fmt(median)}。" +
                if (preferred != null) " 按综合权重建议优先刷「${preferred.node.name}」。" else " 当前没有可用的刷取本。"
        }

        return AnalysisResult(
            gaps = gaps,
            meanDeficit = mean,
            medianDeficit = median,
            dominant = dominant,
            rankedNodes = ranked,
            groupOrder = groupOrder,
            summary = summary,
            preferred = preferred
        )
    }

    private fun fmt(value: Double): String = String.format("%.1f", value)
}
