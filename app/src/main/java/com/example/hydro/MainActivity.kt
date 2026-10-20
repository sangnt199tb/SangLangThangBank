package com.example.hydro

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.hydro.data.api.ApiClient
import com.example.hydro.navigation.AppNavHost
import com.example.hydro.ui.theme.HydroTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ApiClient.init(applicationContext)
        enableEdgeToEdge()
        setContent {
            HydroTheme {
                AppNavHost()
            }
        }
    }
}
