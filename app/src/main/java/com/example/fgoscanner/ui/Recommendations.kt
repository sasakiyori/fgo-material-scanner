package com.example.fgoscanner.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.fgoscanner.analysis.AnalysisResult
import com.example.fgoscanner.analysis.MaterialGap
import com.example.fgoscanner.analysis.NodeScore
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

private val Gold = Color(0xFFFFDC8E)
private val Ink = Color(0xFF142744)
private val Blue = Color(0xFF195CB9)
private val secondary: Color
    @Composable get() = if (isSystemInDarkTheme()) Color(0xFFBBCBE0) else Color(0xFF526583)

private fun fmt(value: Double) = String.format(Locale.getDefault(), "%.1f", value)

@Composable
internal fun RecommendationSummary(result: AnalysisResult, detected: Int) {
    val missing = result.gaps.size - detected
    val count = result.gaps.count { it.deficit > 0 }
    val pick = result.preferred
    val gap = result.dominant ?: pick?.let { result.deficitsFor(it).firstOrNull() }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("刷取建议", Modifier.weight(1f), fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text("已识别 $detected 种  ·  目标 ${result.gaps.first().target} 个", color = secondary, fontSize = 12.sp)
        }
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(
            Brush.linearGradient(listOf(Color(0xFF102950), Color(0xFF154896), Color(0xFF2365B8)))
        )) {
            Compass(Modifier.align(Alignment.TopEnd).offset(16.dp, (-20).dp).size(168.dp))
            Column(Modifier.fillMaxWidth().padding(18.dp)) {
                Text(if (pick != null) "◆  本次首选" else "◆  库存总结", color = Gold, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Text(buildAnnotatedString {
                    when {
                        pick != null -> {
                            append("优先刷 ")
                            withStyle(SpanStyle(color = Gold)) { append(pick.node.name) }
                        }
                        count == 0 -> append("全部达标")
                        else -> append("检查副本设置")
                    }
                }, Modifier.padding(vertical = 5.dp), color = Color.White, fontSize = 32.sp,
                    lineHeight = 40.sp, fontWeight = FontWeight.Bold)
                val reason = when {
                    count == 0 -> "所有素材都已达到目标，暂时无需刷本。"
                    pick == null && gap != null -> "${gap.material.name}还差 ${gap.deficit} 个，请启用对应副本。"
                    pick == null || gap == null -> "请在设置中勾选能补足缺口的副本。"
                    result.dominant != null -> "${gap.material.name}缺口最大，还差 ${gap.deficit} 个"
                    else -> "可补 ${pick.coveredMaterials} 种素材，其中${gap.material.name}还差 ${gap.deficit} 个"
                }
                Text(reason, color = Color.White, fontSize = 14.sp)
                HorizontalDivider(Modifier.padding(vertical = 14.dp), color = Color.White.copy(alpha = .22f))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Metric("未达标", "$count 种")
                    Metric("平均缺口", fmt(result.meanDeficit))
                    Metric("中位数", fmt(result.medianDeficit))
                }
            }
        }
        if (missing > 0) {
            Text("有 $missing 种素材未检测到，可能未持有或未识别，暂按 0 计算。", color = secondary, fontSize = 13.sp)
        }
    }
}

@Composable
private fun RowScope.Metric(label: String, value: String) {
    Text(buildAnnotatedString {
        append("$label ")
        withStyle(SpanStyle(color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)) { append(value) }
    }, Modifier.weight(1f, fill = false), fontSize = 12.sp, color = Color(0xFFD6E6FF))
}

@Composable
private fun Compass(modifier: Modifier) {
    Canvas(modifier) {
        val tint = Color(0xFF9ACEFF).copy(alpha = .25f)
        val r = size.minDimension / 2
        drawCircle(tint, r * .77f, style = Stroke(1.dp.toPx()))
        val star = Path()
        repeat(64) { i ->
            val angle = i * Math.PI / 32
            val v = Offset(cos(angle).toFloat(), sin(angle).toFloat()) * r
            drawLine(tint, center + v * .65f, center + v * .7f, strokeWidth = 1.dp.toPx())
            if (i % 8 == 0) {
                val point = center + v * if (i % 16 == 0) .95f else .35f
                if (i == 0) star.moveTo(point.x, point.y) else star.lineTo(point.x, point.y)
            }
        }
        star.close()
        drawPath(star, tint, style = Stroke(1.dp.toPx()))
        drawPath(star, tint.copy(alpha = .10f))
    }
}

@Composable
internal fun RankingHeader(size: Int) {
    Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("副本排名", fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Text("TOP $size", Modifier.weight(1f).padding(start = 8.dp),
            color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        Text("按综合优先级排序", color = secondary, fontSize = 12.sp)
    }
}

@Composable
internal fun RankedNode(rank: Int, node: NodeScore, gaps: List<MaterialGap>) {
    val dark = isSystemInDarkTheme()
    var expanded by rememberSaveable(node.node.id) { mutableStateOf(false) }
    val expandable = gaps.size > 1
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (dark) MaterialTheme.colorScheme.surfaceContainer else Color.White,
        border = BorderStroke(1.dp, when {
            rank == 1 -> Color(0xFF92B6EE)
            dark -> Color(0xFF384351)
            else -> Color(0xFFE3E9F1)
        })
    ) {
        Row(Modifier.fillMaxWidth().clickable(enabled = expandable,
            onClickLabel = if (expanded) "收起" else "查看全部缺口"
        ) { expanded = !expanded }.padding(13.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(38.dp).background(if (rank == 1) Blue else Color(0xFFEEF3FA), RoundedCornerShape(11.dp)),
                contentAlignment = Alignment.Center) {
                Text("0$rank", fontWeight = FontWeight.Bold, fontSize = 18.sp,
                    color = if (rank == 1) Color.White else Color(0xFF526583))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(node.node.name, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = if (dark) Color.White else Ink)
                    Text("覆盖 ${node.coveredMaterials} 种缺口", Modifier.weight(1f).padding(horizontal = 7.dp), color = secondary, fontSize = 12.sp)
                    Text("优先级 ", color = secondary, fontSize = 12.sp)
                    Text(fmt(node.score), fontWeight = FontWeight.Bold, fontSize = 18.sp, color = MaterialTheme.colorScheme.primary)
                }
                for (gap in if (expanded) gaps else gaps.take(1)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        MaterialIcon(gap.material.id, Modifier.size(26.dp))
                        Text(buildAnnotatedString {
                            append("${gap.material.name}  ")
                            withStyle(SpanStyle(color = if (dark) Color(0xFFFFB77A) else Color(0xFFAD4E12), fontWeight = FontWeight.Bold)) {
                                append("缺 ${gap.deficit}")
                            }
                            if (!expanded && expandable) append("  ·  另有 ${gaps.size - 1} 种  ▾")
                        }, color = secondary, fontSize = 13.sp)
                    }
                }
                if (expanded) Text("收起", color = MaterialTheme.colorScheme.primary, fontSize = 12.sp)
            }
        }
    }
}
