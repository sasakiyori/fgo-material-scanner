package com.example.fgoscanner.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext

/** 从 assets/icons 读取材料图标，和识别模板共用同一份资源。 */
@Composable
fun MaterialIcon(materialId: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val bitmap = remember(materialId) {
        try {
            context.assets.open("icons/$materialId.png").use { BitmapFactory.decodeStream(it) }
                ?.asImageBitmap()
        } catch (_: Exception) {
            null
        }
    }
    if (bitmap != null) {
        Image(bitmap = bitmap, contentDescription = materialId, modifier = modifier)
    }
}
