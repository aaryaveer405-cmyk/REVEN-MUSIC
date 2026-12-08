package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.example.ui.RevenApp
import com.example.ui.RevenViewModel

class MainActivity : ComponentActivity() {
    private val viewModel: RevenViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            RevenApp(viewModel = viewModel)
        }
    }
}
