package com.example.fgoscanner.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.fgoscanner.FgoScannerApp
import com.example.fgoscanner.analysis.AnalysisResult
import com.example.fgoscanner.analysis.GapAnalyzer
import com.example.fgoscanner.analysis.ReportGenerator
import com.example.fgoscanner.capture.CaptureBus
import com.example.fgoscanner.capture.CaptureEvent
import com.example.fgoscanner.data.FarmNodes
import com.example.fgoscanner.data.ScanSnapshot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class ScannerViewModel : ViewModel() {
    private val store = FgoScannerApp.instance.store

    private val _snapshot = MutableStateFlow<ScanSnapshot?>(null)
    val snapshot: StateFlow<ScanSnapshot?> = _snapshot

    private val _target = MutableStateFlow(store.target())
    val target: StateFlow<Int> = _target

    private val _targets = MutableStateFlow(store.targets())
    val targets: StateFlow<Map<String, Int>> = _targets

    private val _analysis = MutableStateFlow<AnalysisResult?>(null)
    val analysis: StateFlow<AnalysisResult?> = _analysis

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message

    private fun readNodeStates(): Map<String, Boolean> =
        FarmNodes.ALL.associate { it.id to store.nodeEnabled(it.id) }

    private val _nodeStates = MutableStateFlow(readNodeStates())
    val nodeStates: StateFlow<Map<String, Boolean>> = _nodeStates

    init {
        refresh()
        viewModelScope.launch {
            CaptureBus.events.collect { event ->
                when (event) {
                    CaptureEvent.Captured -> _message.value = null
                    is CaptureEvent.Done -> {
                        _message.value = null
                        refresh()
                    }
                    is CaptureEvent.Failed -> _message.value = event.reason
                    else -> Unit
                }
            }
        }
    }

    fun refresh() {
        _snapshot.value = store.latestSnapshot()
        _target.value = store.target()
        _targets.value = store.targets()
        _nodeStates.value = readNodeStates()
        regenerateReport()
    }

    fun setTarget(value: Int) {
        store.setTarget(value)
        _target.value = store.target()
        _targets.value = store.targets()
        regenerateReport()
    }

    fun resetTarget() {
        store.resetTarget()
        _target.value = store.target()
        _targets.value = store.targets()
        regenerateReport()
    }

    fun setNodeEnabled(nodeId: String, enabled: Boolean) {
        store.setNodeEnabled(nodeId, enabled)
        _nodeStates.value = readNodeStates()
        regenerateReport()
    }

    /** 期望值或节点勾选变化时重新生成报告，满足"只有重新获取/调整期望值才覆盖"。 */
    private fun regenerateReport() {
        val snapshot = _snapshot.value ?: run {
            _analysis.value = null
            return
        }
        val nodes = FarmNodes.ALL.filter { store.nodeEnabled(it.id) }
        val result = GapAnalyzer.analyze(
            counts = snapshot.counts,
            targets = _targets.value,
            nodes = nodes
        )
        _analysis.value = result
        store.saveReport(ReportGenerator.generate(result, snapshot), snapshot.timestamp)
    }
}
