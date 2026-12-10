package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.example.ui.RevenApp
import com.example.ui.RevenViewModel
import com.example.ui.performance.FrameRateCapController

class MainActivity : ComponentActivity() {
    private val viewModel: RevenViewModel by viewModels()
    private var frameRateCapController: FrameRateCapController? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        frameRateCapController = FrameRateCapController(this).also { it.attach() }
        setContent {
            RevenApp(viewModel = viewModel)
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            frameRateCapController?.reapply()
        }
    }

    override fun onDestroy() {
        frameRateCapController?.detach()
        frameRateCapController = null
        super.onDestroy()
    }
}
