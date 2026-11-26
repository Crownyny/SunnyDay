package com.apppao.couplecanvas

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.apppao.couplecanvas.ui.PaoApp
import com.apppao.couplecanvas.ui.PaoTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            PaoTheme {
                PaoApp()
            }
        }
    }
}
