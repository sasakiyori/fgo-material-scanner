package com.example.fgoscanner.capture

import com.example.fgoscanner.data.Materials

/** 每次截取独立记录。只在成功识别且通过相邻屏重叠检查后推进。 */
internal class MaterialProgress {
    private val remaining = Materials.BY_ID.keys.toMutableSet()
    private var started = false

    fun finished(counted: Set<String>, classItems: Set<String>): Boolean {
        if (remaining.removeAll(counted)) started = true
        // 道具一览中银棋和金像排在素材之后。要求同屏至少两种，避免单次误读。
        return remaining.isEmpty() || (started && classItems.size >= 2)
    }
}
