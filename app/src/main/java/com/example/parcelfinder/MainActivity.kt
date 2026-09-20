package com.example.parcelfinder

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.example.parcelfinder.ui.ParcelFinderApp
import com.example.parcelfinder.ui.theme.ParcelFinderTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            ParcelFinderTheme {
                ParcelFinderApp()
            }
        }
    }
}
