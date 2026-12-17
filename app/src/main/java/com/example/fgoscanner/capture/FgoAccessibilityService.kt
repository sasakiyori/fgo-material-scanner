package com.example.fgoscanner.capture

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Path
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.accessibilityservice.GestureDescription
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.example.fgoscanner.FgoScannerApp
import com.example.fgoscanner.analysis.GapAnalyzer
import com.example.fgoscanner.analysis.ReportGenerator
import com.example.fgoscanner.data.FarmNodes
import com.example.fgoscanner.vision.PageNotFound
import com.example.fgoscanner.vision.InventoryPage
import com.example.fgoscanner.vision.InventoryViewport
import kotlinx.coroutines.cancel
import kotlinx.coroutines.CancellationException
import com.example.fgoscanner.data.ScanSnapshot
import com.example.fgoscanner.data.mergeCounts
import com.example.fgoscanner.data.reviewIds
import com.example.fgoscanner.vision.MaterialScanner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

class FgoAccessibilityService : AccessibilityService() {
    private var running = false
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private fun launcherPackages(): Set<String> {
        val home = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_HOME)
        return packageManager.queryIntentActivities(home, 0)
            .map { it.activityInfo.packageName }
            .toSet()
    }

    companion object {
        private const val MAX_PAGES = 240 // 安全上限，达到时不保存不完整报告
        private val FGO_PACKAGES = setOf(
            "com.aniplex.fategrandorder",
            "com.aniplex.fategrandorder.en",
            "com.bilibili.fatego"
        )
    }

    private fun canTakeScreenshot(): Boolean =
        serviceInfo.capabilities and AccessibilityServiceInfo.CAPABILITY_CAN_TAKE_SCREENSHOT != 0

    private fun canPerformGestures(): Boolean =
        serviceInfo.capabilities and AccessibilityServiceInfo.CAPABILITY_CAN_PERFORM_GESTURES != 0

    override fun onServiceConnected() {
        super.onServiceConnected()
        FloatingController.setConfirmAction { startCaptureSequence() }
        FloatingController.attach(this)
        if (rootInActiveWindow?.packageName?.toString() in FGO_PACKAGES) FloatingController.show(this)

        // 系统设置里的能力开关可能被厂商改动；缺任一能力都直接给出可操作的提示。
        when {
            !canTakeScreenshot() -> notifyFailed(
                "无障碍服务未开启截图能力。请进入系统设置 → 无障碍 → 本服务，打开「允许截图 / 截取屏幕」后重试。"
            )
            !canPerformGestures() -> notifyFailed(
                "无障碍服务未开启手势能力。请重新开启本服务的无障碍权限。"
            )
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
            event.eventType != AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
        ) return
        val packageName = event.packageName?.toString() ?: return
        when {
            packageName in FGO_PACKAGES -> FloatingController.show(this)
            packageName in launcherPackages() -> FloatingController.hide()
            // 悬浮窗自身属于本应用，会产生 packageName=本应用 的事件；
            // 不能据此隐藏，否则按钮刚加上就被自己移除。其它系统包事件同样忽略。
            else -> Unit
        }
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        scope.cancel()
        FloatingController.detach()
        super.onDestroy()
    }

    /** 二次确认后：连续截图 + 上滑，覆盖整个素材列表，再合并成一份快照。 */
    private fun startCaptureSequence() {
        if (running) return
        CaptureBus.emit(CaptureEvent.Captured)
        val store = FgoScannerApp.instance.store
        running = true
        FloatingController.setBusy(true)
        scope.launch {
            CaptureBus.emit(CaptureEvent.Analyzing)
            try {
                val snapshots = collectPages()
                val merged = merge(snapshots)
                val enabledNodes = FarmNodes.ALL.filter { store.nodeEnabled(it.id) }
                val analysis = GapAnalyzer.analyze(
                    counts = merged.counts,
                    targets = store.targets(),
                    nodes = enabledNodes
                )
                store.saveReport(ReportGenerator.generate(analysis, merged), merged.timestamp)
                store.saveSnapshot(merged)

                CaptureBus.emit(CaptureEvent.Done)
                withContext(Dispatchers.Main) {
                    val hint = if (merged.reviewNotes().isEmpty()) {
                        "报告已生成，请回到应用查看。"
                    } else {
                        "部分素材需核对，请查看报告中的提示。"
                    }
                    FloatingController.showResult(this@FgoAccessibilityService, "截取完成\n已扫描 ${snapshots.size} 屏，识别到 ${merged.counts.size} 种目标素材。\n$hint")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val reason = e.message ?: "请重新截取"
                CaptureBus.emit(CaptureEvent.Failed(reason))
                withContext(Dispatchers.Main) {
                    FloatingController.showResult(this@FgoAccessibilityService, "截取未完成\n$reason")
                }
            } finally {
                withContext(Dispatchers.Main) {
                    running = false
                    FloatingController.setBusy(false)
                }
            }
        }
    }

    private fun merge(snapshots: List<ScanSnapshot>): ScanSnapshot {
        val reads = snapshots.flatMap { it.reads }
        return snapshots.first().copy(
            timestamp = System.currentTimeMillis(),
            reads = reads,
            counts = mergeCounts(reads),
            needsReview = reviewIds(reads)
        )
    }

    private suspend fun takeScreenshotOnce(onError: (String) -> Unit): Bitmap? = withTimeoutOrNull(6_000L) {
        suspendCancellableCoroutine<Bitmap?> { cont ->
            takeScreenshot(
                Display.DEFAULT_DISPLAY,
                ContextCompat.getMainExecutor(this@FgoAccessibilityService),
                object : AccessibilityService.TakeScreenshotCallback {
                    override fun onSuccess(result: AccessibilityService.ScreenshotResult) {
                        val wrapped = Bitmap.wrapHardwareBuffer(result.hardwareBuffer, result.colorSpace)
                        val bitmap = wrapped?.copy(Bitmap.Config.ARGB_8888, false)
                        result.hardwareBuffer.close()
                        if (cont.isActive) cont.resume(bitmap)
                        else bitmap?.recycle()
                    }

                    override fun onFailure(errorCode: Int) {
                        val message = when (errorCode) {
                            ERROR_TAKE_SCREENSHOT_NO_ACCESSIBILITY_ACCESS -> "系统未授予无障碍截图权限"
                            ERROR_TAKE_SCREENSHOT_INTERVAL_TIME_SHORT -> "截图过于频繁，请稍后再试"
                            ERROR_TAKE_SCREENSHOT_INVALID_DISPLAY -> "显示对象无效"
                            ERROR_TAKE_SCREENSHOT_INVALID_WINDOW -> "当前窗口无法截图"
                            ERROR_TAKE_SCREENSHOT_SECURE_WINDOW -> "当前页面是安全窗口，系统禁止截图"
                            ERROR_TAKE_SCREENSHOT_INTERNAL_ERROR -> "系统截图接口内部错误"
                            else -> "未知错误（$errorCode）"
                        }
                        onError(message)
                        if (cont.isActive) cont.resume(null)
                    }
                }
            )
        }
    }

    private suspend fun collectPages(): List<ScanSnapshot> {
        val scanner = MaterialScanner(this)
        val snapshots = mutableListOf<ScanSnapshot>()
        val progress = MaterialProgress()
        var previous: InventoryPage? = null
        var resets = 0
        var stalled = 0
        var failures = 0
        var problem = "未能读取道具列表，请重新截取。"
        try {
            while (snapshots.size < MAX_PAGES) {
                delay(600)
                check(++failures <= 3) { problem }
                checkGameWindow()
                problem = "系统截图超时，请检查无障碍服务后重试。"
                val bitmap = takeScreenshotOnce { problem = it } ?: continue
                try {
                    val viewport = InventoryViewport(bitmap.width, bitmap.height)
                    val page = try {
                        InventoryPage.detect(bitmap, viewport)
                    } catch (e: PageNotFound) {
                        problem = e.message.orEmpty()
                        continue
                    }
                    val h = viewport.height.toFloat()
                    val gridTop = bitmap.height * page.grid.top
                    val rowHeight = bitmap.height * (page.grid.bottom - page.grid.top) / page.grid.rows
                    val touchX = bitmap.width * (page.grid.left + .72f * (page.grid.right - page.grid.left))
                    val prior = previous
                    if (prior == null && !page.atTop) {
                        check(++resets <= 3) { "无法回到列表顶部，请手动回顶后重试。" }
                        // 滑块接近顶端时仍可能露出半行，最后一小段直接拖动列表。
                        if (page.thumbY < viewport.screenY(.24f)) {
                            val start = gridTop + rowHeight * .45f
                            swipe(touchX, start, start + .42f * h)
                        } else {
                            swipe(page.thumbX, page.thumbY, viewport.screenY(.14f))
                        }
                        failures = 0
                        continue
                    }
                    val overlap = prior?.overlap(page) ?: 0
                    if (prior != null && (overlap == 0 || page.thumbY < prior.thumbY - 1)) {
                        problem = "相邻页面不连续，请勿触碰屏幕并重新截取。"
                        continue
                    }
                    val unchanged = prior != null && overlap == prior.grid.rows &&
                        overlap == page.grid.rows && kotlin.math.abs(page.thumbY - prior.thumbY) <= 1f
                    if (unchanged && page.atBottom && prior?.atBottom == true) return snapshots
                    if (unchanged) {
                        check(++stalled < 3) { "列表未滚动，请检查是否有弹窗遮挡后重试。" }
                    } else {
                        stalled = 0
                        val snapshot = withTimeoutOrNull(20_000L) {
                            scanner.scan(bitmap, page.grid)
                        }
                        if (snapshot == null) {
                            problem = "识别超时，请重试。"
                            continue
                        }
                        snapshots += snapshot
                        if (progress.finished(snapshot.counts.keys, snapshot.classItems)) return snapshots
                        previous = page
                    }
                    failures = 0
                    // 行间空隙不接受拖动，从完整卡片中部起滑。
                    val start = gridTop + rowHeight * (if (page.grid.rows >= 3) 2.45f else 1.45f)
                    swipe(touchX, start, start - 1.4f * rowHeight)
                } finally {
                    bitmap.recycle()
                }
            }
            error("已达到安全翻页上限，未确认列表底部。")
        } finally {
            scanner.close()
        }
    }

    private fun checkGameWindow() {
        check(rootInActiveWindow?.packageName?.toString() in FGO_PACKAGES) { "请保持 FGO 在前台。" }
    }

    private suspend fun swipe(x: Float, startY: Float, endY: Float) {
        checkGameWindow()
        val path = Path().apply {
            moveTo(x, startY)
            lineTo(x, endY)
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 700))
            .build()
        val success = withTimeoutOrNull(2_000L) {
            suspendCancellableCoroutine<Boolean> { cont ->
                val dispatched = dispatchGesture(gesture, object : GestureResultCallback() {
                    override fun onCompleted(gestureDescription: GestureDescription?) {
                        if (cont.isActive) cont.resume(true)
                    }

                    override fun onCancelled(gestureDescription: GestureDescription?) {
                        if (cont.isActive) cont.resume(false)
                    }
                }, null)
                if (!dispatched && cont.isActive) cont.resume(false)
            }
        }
        check(success == true) { "滑动被中断，请重新截取。" }
    }

    private fun notifyFailed(message: String) {
        CaptureBus.emit(CaptureEvent.Failed(message))
        scope.launch {
            withContext(Dispatchers.Main) {
                Toast.makeText(this@FgoAccessibilityService, message, Toast.LENGTH_LONG).show()
            }
        }
    }
}
