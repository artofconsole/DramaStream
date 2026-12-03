package com.example

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.example.ui.DramaStreamApp
import com.example.ui.DramaViewModel
import com.example.ui.theme.DramaStreamTheme

class MainActivity : ComponentActivity() {

  private val viewModel: DramaViewModel by viewModels {
    val app = application as DramaStreamApplication
    DramaViewModel.factory(app.settingsRepository, app.watchlistRepository)
  }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge(
      statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
      navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
    )
    setContent {
      DramaStreamTheme {
        DramaStreamApp(viewModel = viewModel)
      }
    }
  }
}
