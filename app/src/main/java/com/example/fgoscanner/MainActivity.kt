package com.example.fgoscanner

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.example.fgoscanner.capture.FloatingController
import com.example.fgoscanner.ui.App
import com.example.fgoscanner.ui.PillarBattleTheme

class MainActivity : ComponentActivity() {
    override fun onResume() {
        super.onResume()
        FloatingController.hide()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            PillarBattleTheme {
                App()
            }
        }
    }
}
