package com.example.fgoscanner.analysis

import android.util.Base64
import com.example.fgoscanner.FgoScannerApp
import com.example.fgoscanner.data.ScanSnapshot
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.min

/** 生成可离线打开的 HTML 报告，保存到应用私有目录，不联网。 */
object ReportGenerator {
    fun generate(analysis: AnalysisResult, snapshot: ScanSnapshot): String {
        val time = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
            .format(Date(snapshot.timestamp))
        val sb = StringBuilder()
        sb.append(HEAD)
        sb.append("<h1>FGO终章柱子战素材报告</h1>")
        sb.append("<p class='meta'>截图时间：${esc(time)}　分辨率：${snapshot.imageWidth}×${snapshot.imageHeight}　" +
            "已识别目标素材：${snapshot.counts.size} / ${analysis.gaps.size} 种</p>")

        snapshot.reviewNotes().forEach { sb.append("<p class='card'>${esc(it)}</p>") }
        sb.append("<div class='card'><h2>刷取建议</h2><p class='summary'>${esc(analysis.summary)}</p>")
        sb.append("<p class='meta'>缺口均值 ${fmt(analysis.meanDeficit)}　中位数 ${fmt(analysis.medianDeficit)}" +
            "　短板：${analysis.dominant?.material?.name?.let { esc(it) } ?: "无"}</p></div>")

        sb.append("<div class='card'><h2>刷本优先级</h2><table>")
        sb.append("<tr><th>排名</th><th>关卡</th><th>综合得分</th><th>覆盖缺口</th><th>说明</th></tr>")
        analysis.rankedNodes.forEachIndexed { index, node ->
            sb.append("<tr><td>${index + 1}</td><td>${esc(node.node.name)}</td>" +
                "<td>${fmt(node.score)}</td><td>${node.coveredMaterials}</td>" +
                "<td>${esc(node.reason)}</td></tr>")
        }
        sb.append("</table><p class='meta'>得分 = Σ(权重 × min(掉率×10次, 缺口)) / AP，默认掉率权重为 1，可按实际掉率修正。</p></div>")

        sb.append("<p class='meta'>下方素材详情按推荐刷本优先级对应的职阶顺序排列。</p>")
        analysis.groupOrder.forEach { group ->
            val items = analysis.gaps.filter { it.material.group == group }
            if (items.isEmpty()) return@forEach
            sb.append("<div class='card'><h2>${group.label}　<span class='sub'>${items.size} 种</span></h2><table>")
            sb.append("<tr><th>材料</th><th>当前</th><th>期望</th><th>缺口</th><th style='width:30%'>进度</th></tr>")
            items.forEach { gap ->
                val percent = if (gap.target <= 0) 100 else min(100, (gap.current * 100) / gap.target)
                val color = if (gap.deficit == 0) "#2e7d32" else if (gap.weight >= 2.0) "#c62828" else "#ef6c00"
                sb.append("<tr><td><img src='${iconUri(gap.material.id)}' width='28' height='28' style='vertical-align:middle;margin-right:6px'>" +
                    "${esc(gap.material.name)}</td><td>${gap.current}</td><td>${gap.target}</td>" +
                    "<td>${gap.deficit}</td><td><div class='bar'><i style='width:${percent}%;background:$color'></i></div>" +
                    "<span class='meta'>${percent}%</span></td></tr>")
            }
            sb.append("</table></div>")
        }

        val missing = analysis.gaps.filter { it.material.id !in snapshot.counts }
        if (missing.isNotEmpty()) {
            sb.append("<div class='card'><h2>未检测到的目标素材</h2><p class='meta'>" +
                missing.joinToString("、") { esc(it.material.name) } +
                "。可能未持有或未识别，暂按 0 计算，请对照仓库核实。</p></div>")
        }

        sb.append("<p class='meta'>报告仅在重新截取或调整期望值时覆盖；历史版本按时间戳另存。</p>")
        sb.append(TAIL)
        return sb.toString()
    }

    private fun iconUri(materialId: String): String = try {
        val bytes = FgoScannerApp.instance.assets.open("icons/$materialId.png").use { it.readBytes() }
        val mime = if (bytes.firstOrNull() == 0xff.toByte()) "image/jpeg" else "image/png"
        "data:$mime;base64,${Base64.encodeToString(bytes, Base64.NO_WRAP)}"
    } catch (_: Exception) {
        ""
    }

    private fun esc(value: String): String = value
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")

    private fun fmt(value: Double): String = String.format(Locale.getDefault(), "%.1f", value)

    private const val HEAD = """<!doctype html><html lang="zh-CN"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<title>FGO 材料报告</title><style>
body{font-family:-apple-system,"Segoe UI",Roboto,"Microsoft YaHei",sans-serif;margin:20px;color:#222;background:#fafafa}
h1{font-size:22px}h2{font-size:17px;margin:0 0 10px}.sub{font-size:12px;color:#888;font-weight:normal}
.meta{font-size:12px;color:#666}.summary{font-size:15px;line-height:1.7}
.card{background:#fff;border-radius:10px;padding:16px;margin:14px 0;box-shadow:0 1px 4px rgba(0,0,0,.08)}
table{border-collapse:collapse;width:100%;font-size:13px}
th,td{border-bottom:1px solid #eee;padding:7px 6px;text-align:left}
th{background:#f5f5f5;color:#555}
.bar{background:#eee;border-radius:6px;height:8px;overflow:hidden;display:inline-block;width:90%;vertical-align:middle}
.bar i{display:block;height:100%}
</style></head><body>"""

    private const val TAIL = "</body></html>"
}
