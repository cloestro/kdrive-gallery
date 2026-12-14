package com.cloestro.kdrivegallery

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.fragment.app.FragmentActivity
import com.cloestro.kdrivegallery.ui.navigation.AppNavigation
import com.cloestro.kdrivegallery.ui.theme.KDriveGalleryTheme

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            KDriveGalleryTheme {
                AppNavigation()
            }
        }
    }
}
