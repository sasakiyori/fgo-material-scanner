package com.example.fgoscanner.capture

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/** 截图流程的状态广播，UI 与服务之间不需要互相持有引用。 */
object CaptureBus {
    private val _events = MutableSharedFlow<CaptureEvent>(extraBufferCapacity = 16)
    val events: SharedFlow<CaptureEvent> = _events.asSharedFlow()

    fun emit(event: CaptureEvent) {
        _events.tryEmit(event)
    }
}

sealed interface CaptureEvent {
    data object Captured : CaptureEvent
    data object Analyzing : CaptureEvent
    data object Done : CaptureEvent
    data class Failed(val reason: String) : CaptureEvent
}
