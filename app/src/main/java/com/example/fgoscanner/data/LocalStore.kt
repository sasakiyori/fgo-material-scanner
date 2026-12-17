package com.example.fgoscanner.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 全部状态都保存在本机：偏好用 SharedPreferences，快照/报告用 filesDir 下的 JSON 与 HTML。 */
class LocalStore(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("fgo_scanner", Context.MODE_PRIVATE)
    private val root = File(appContext.filesDir, "fgo_scanner").apply { mkdirs() }
    private val reportDir = File(root, "reports").apply { mkdirs() }
    private val snapshotDir = File(root, "snapshots").apply { mkdirs() }
    private val latestSnapshotFile = File(snapshotDir, "latest.json")
    private val currentReportFile = File(reportDir, "current.html")

    init {
        // 旧版本按素材分别保存期望值；升级到全局单一期望值后清理残留键。
        val editor = prefs.edit()
        prefs.all.keys.filter { it.startsWith("target_") && it != GLOBAL_TARGET_KEY }
            .forEach(editor::remove)
        editor.apply()
    }

    // ---------- 全局期望值 ----------

    fun target(): Int = prefs.getInt(GLOBAL_TARGET_KEY, Materials.DEFAULT_TARGET).coerceAtLeast(0)

    /** 报告与分析仍按素材 id 取值，但所有素材共用同一个期望值。 */
    fun targets(): Map<String, Int> = Materials.ALL.associate { it.id to target() }

    fun setTarget(value: Int) {
        prefs.edit().putInt(GLOBAL_TARGET_KEY, value.coerceAtLeast(0)).apply()
    }

    fun resetTarget() {
        prefs.edit().remove(GLOBAL_TARGET_KEY).apply()
    }

    private companion object {
        const val GLOBAL_TARGET_KEY = "target_global"
    }

    // ---------- 节点勾选 ----------

    /** 未保存过选择时按节点默认值（Extra 本默认关闭）；一旦用户勾选/取消就长期跟随其选择。 */
    fun nodeEnabled(nodeId: String): Boolean =
        prefs.getBoolean("node_$nodeId", FarmNodes.BY_ID[nodeId]?.defaultEnabled ?: true)

    fun setNodeEnabled(nodeId: String, enabled: Boolean) {
        prefs.edit().putBoolean("node_$nodeId", enabled).apply()
    }

    // ---------- 快照 ----------

    fun saveSnapshot(snapshot: ScanSnapshot) {
        val json = snapshotToJson(snapshot).toString()
        latestSnapshotFile.writeText(json, Charsets.UTF_8)
        File(snapshotDir, "${snapshot.timestamp}.json").writeText(json, Charsets.UTF_8)
    }

    fun latestSnapshot(): ScanSnapshot? = try {
        if (latestSnapshotFile.exists()) jsonToSnapshot(JSONObject(latestSnapshotFile.readText(Charsets.UTF_8)))
        else null
    } catch (_: Exception) {
        null
    }

    private fun snapshotToJson(s: ScanSnapshot): JSONObject {
        val counts = JSONObject()
        s.counts.forEach { (id, count) -> counts.put(id, count) }

        return JSONObject()
            .put("timestamp", s.timestamp)
            .put("imageWidth", s.imageWidth)
            .put("imageHeight", s.imageHeight)
            .put("counts", counts)
            .put("needsReview", JSONArray(s.needsReview.toList()))
    }

    private fun jsonToSnapshot(obj: JSONObject): ScanSnapshot {
        val counts = mutableMapOf<String, Int>()
        val countObj = obj.getJSONObject("counts")
        countObj.keys().forEach { key -> counts[key] = countObj.getInt(key) }
        return ScanSnapshot(
            timestamp = obj.getLong("timestamp"),
            imageWidth = obj.getInt("imageWidth"),
            imageHeight = obj.getInt("imageHeight"),
            reads = emptyList(),
            counts = counts,
            needsReview = obj.optJSONArray("needsReview")?.let { ids ->
                (0 until ids.length()).map { ids.getString(it) }.toSet()
            }.orEmpty()
        )
    }

    // ---------- 报告 ----------

    /**
     * 报告只在"重新截取"或"调整期望值"时调用本方法覆盖 current.html，
     * 同时保留一份带时间戳的归档，避免历史丢失。
     */
    fun saveReport(html: String, timestamp: Long) {
        currentReportFile.writeText(html, Charsets.UTF_8)
        File(reportDir, "report_${stamp(timestamp)}.html").writeText(html, Charsets.UTF_8)
    }

    fun currentReport(): File? = currentReportFile.takeIf { it.exists() }

    private fun stamp(timeMillis: Long): String =
        SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date(timeMillis))
}
