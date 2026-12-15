package com.example.fgoscanner.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.AlertDialog
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.fgoscanner.data.FarmNodes
import com.example.fgoscanner.data.Materials

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(viewModel: ScannerViewModel, onBack: () -> Unit) {
    val target by viewModel.target.collectAsState()
    val nodeStates by viewModel.nodeStates.collectAsState()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("设置") },
                actions = { TextButton(onClick = onBack) { Text("返回") } }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.padding(padding).fillMaxSize().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Text("素材期望值", style = MaterialTheme.typography.titleMedium)
                Text(
                    "所有素材共用同一个期望值，默认 ${Materials.DEFAULT_TARGET}。",
                    style = MaterialTheme.typography.bodySmall
                )
                var text by remember(target) { mutableStateOf(target.toString()) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = text,
                        onValueChange = { value ->
                            text = value
                            value.toIntOrNull()?.let { viewModel.setTarget(it) }
                        },
                        label = { Text("每种素材期望个数") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    TextButton(onClick = { viewModel.resetTarget() }) { Text("恢复默认") }
                }
            }

            item {
                Text("刷取本", style = MaterialTheme.typography.titleMedium)
                Text(
                    "打不了或已被击破的本取消勾选，将不再纳入建议。除Extra 本默认关闭外，其余默认开启；你的勾选会被保存，下次打开仍保持。",
                    style = MaterialTheme.typography.bodySmall
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    FarmNodes.ALL.forEach { node ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = nodeStates[node.id] ?: true,
                                onCheckedChange = { viewModel.setNodeEnabled(node.id, it) }
                            )
                            Text(node.name)
                            Spacer(Modifier.width(10.dp))
                        }
                    }
                }
            }

            item { NoticeViewer() }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun NoticeViewer() {
    val context = LocalContext.current
    var selected by remember { mutableStateOf<String?>(null) }
    val choices = mapOf("MIT 许可" to "MIT.txt", "第三方依赖" to "dependencies.txt",
        "Apache 2.0" to "apache.txt", "SDK 声明" to "sdk.txt")
    Column {
        Text("许可与声明", style = MaterialTheme.typography.titleMedium)
        choices.keys.chunked(2).forEach { row ->
            Row {
                row.forEach { label -> TextButton(onClick = { selected = label }) { Text(label) } }
            }
        }
    }
    selected?.let { label ->
        var sections by remember(label) { mutableStateOf(emptyList<String>()) }
        LaunchedEffect(label) {
            sections = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                context.assets.open("notices/" + choices.getValue(label))
                    .bufferedReader().use { it.readText() }.split("\n\n").filter { it.isNotBlank() }
            }
        }
        AlertDialog(
            onDismissRequest = { selected = null },
            title = { Text(label) },
            text = { LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(sections) { Text(it, style = MaterialTheme.typography.bodySmall) }
            } },
            confirmButton = { TextButton(onClick = { selected = null }) { Text("关闭") } }
        )
    }
}
