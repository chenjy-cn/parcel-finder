package com.example.parcelfinder

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import com.example.parcelfinder.ui.ParcelFinderApp
import com.example.parcelfinder.ui.ParcelFinderViewModel
import com.example.parcelfinder.ui.theme.ParcelFinderTheme

class MainActivity : ComponentActivity() {
    private val parcelFinderViewModel by viewModels<ParcelFinderViewModel>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            ParcelFinderTheme {
                ParcelFinderApp(parcelFinderViewModel)
            }
        }
    }
}
