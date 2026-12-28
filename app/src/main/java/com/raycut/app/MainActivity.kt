package com.raycut.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import com.raycut.app.ui.RayCutApp
import com.raycut.app.ui.RayCutViewModel
import com.raycut.app.ui.theme.RayCutTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            RayCutTheme {
                val vm: RayCutViewModel = viewModel()
                RayCutApp(viewModel = vm)
            }
        }
    }
}
