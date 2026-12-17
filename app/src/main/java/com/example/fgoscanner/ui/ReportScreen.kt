package com.example.fgoscanner.ui

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.example.fgoscanner.FgoScannerApp
import com.example.fgoscanner.analysis.MaterialGap

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportScreen(
    viewModel: ScannerViewModel,
    onSettings: () -> Unit
) {
    val context = LocalContext.current
    val snapshot = viewModel.snapshot.collectAsState().value
    val analysis by viewModel.analysis.collectAsState()
    val message by viewModel.message.collectAsState()

    Scaffold(
        containerColor = if (isSystemInDarkTheme()) MaterialTheme.colorScheme.background else Color(0xFFF3F6FB),
        topBar = {
            TopAppBar(
                title = { Text(if (snapshot == null) "终章柱子战素材统计" else "素材统计") },
                actions = {
                    if (snapshot != null) {
                        TextButton(onClick = { openAccessibilitySettings(context) }) { Text("无障碍") }
                        TextButton(onClick = { shareReport(context) }) { Text("分享报告") }
                    }
                    TextButton(onClick = onSettings) { Text("设置") }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (snapshot == null) item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp)) {
                        Text("首次使用请开启无障碍。进入 FGO「持有道具一览」，点悬浮按钮 → 开始截取。自动对齐并回顶，无需校准。截取期间请勿滑动或切换应用。", style = MaterialTheme.typography.bodyMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { openAccessibilitySettings(context) }) { Text("开启无障碍") }
                        }
                        Text(
                            "若截图失败，请在系统无障碍设置中确认本服务的「允许截图 / 截取屏幕」已开启。",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }

            message?.let { reason ->
                item {
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(14.dp)) {
                            Text("截图未完成", style = MaterialTheme.typography.titleMedium)
                            Text(reason, style = MaterialTheme.typography.bodyMedium)
                            TextButton(onClick = { openAccessibilitySettings(context) }) {
                                Text("打开无障碍设置")
                            }
                        }
                    }
                }
            }

            if (snapshot == null) {
                item {
                    Card(Modifier.fillMaxWidth()) {
                        Text(
                            "还没有截图数据。先完成一次识别，或在设置里调整期望值后再回来查看。",
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            } else {
                analysis?.let { result ->
                    snapshot.reviewNotes().forEach { note ->
                        item {
                            Card(Modifier.fillMaxWidth()) {
                                Text(note, modifier = Modifier.padding(14.dp), style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                    item { RecommendationSummary(result, snapshot.counts.size) }
                    if (result.topNodes.isNotEmpty()) {
                        item { RankingHeader(result.topNodes.size) }
                        itemsIndexed(result.topNodes, key = { _, it -> it.node.id }) { i, node ->
                            RankedNode(i + 1, node, result.deficitsFor(node))
                        }
                    }
                    item {
                        Text(
                            "素材详情（按推荐刷本顺序）",
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.padding(top = 8.dp, start = 4.dp)
                        )
                    }
                    result.groupOrder.forEach { group ->
                        val gaps = result.gaps.filter { it.material.group == group }
                        if (gaps.isEmpty()) return@forEach
                        item {
                            Text(
                                "${group.label}组",
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.padding(top = 8.dp, start = 4.dp)
                            )
                        }
                        items(gaps, key = { it.material.id }) { gap ->
                            MaterialRow(gap, gap.material.id in snapshot.counts)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MaterialRow(gap: MaterialGap, detected: Boolean) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                MaterialIcon(gap.material.id, Modifier.padding(end = 10.dp).size(36.dp))
                Column(Modifier.weight(1f)) {
                    Text(gap.material.name)
                    Text(
                        "${if (detected) "持有 ${gap.current}" else "未检测到"}　期望 ${gap.target}　缺口 ${gap.deficit}",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
            val progress = if (gap.target <= 0) 1f else (gap.current.toFloat() / gap.target).coerceIn(0f, 1f)
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
        }
    }
}

private fun openAccessibilitySettings(context: Context) {
    context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

private fun shareReport(context: Context) {
    val file = FgoScannerApp.instance.store.currentReport() ?: return
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/html"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, "分享报告"))
}
