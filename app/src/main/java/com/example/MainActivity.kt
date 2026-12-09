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
        handleIncomingIntent(intent)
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

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onDestroy() {
        frameRateCapController?.detach()
        frameRateCapController = null
        super.onDestroy()
    }

    private fun handleIncomingIntent(intent: Intent?) {
        val data = intent?.data ?: return
        if (data.scheme.equals("reven", ignoreCase = true) &&
            data.host.equals("callback", ignoreCase = true)
        ) {
            viewModel.handleOAuthCallback(data)
        }
    }
}
