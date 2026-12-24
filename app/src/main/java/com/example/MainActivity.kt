package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.example.ui.MainScreen
import com.example.ui.theme.TractorBookTheme
import com.example.viewmodel.TractorViewModel

class MainActivity : ComponentActivity() {
    private val viewModel: TractorViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            TractorBookTheme {
                MainScreen(viewModel = viewModel)
            }
        }
    }
}
