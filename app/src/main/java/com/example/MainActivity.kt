package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ai.configureAppCheck
import com.example.ui.PinkLineLiveScreen
import com.example.ui.theme.PinkLineTheme
import com.example.viewmodel.PinkLineViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: PinkLineViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent BEFORE UI, ViewModels, or AI calls
        configureAppCheck(this, intent)

        enableEdgeToEdge()

        setContent {
            // Collect only themeConfig here so audio meter or feed changes never recompose the root theme
            val themeConfig by viewModel.themeConfig.collectAsStateWithLifecycle()
            PinkLineTheme(
                darkTheme = themeConfig.darkTheme,
                highContrast = themeConfig.highContrast,
                textScale = themeConfig.textScale
            ) {
                PinkLineLiveScreen(viewModel = viewModel)
            }
        }
    }
}
