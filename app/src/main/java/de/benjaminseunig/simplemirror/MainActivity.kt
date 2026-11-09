package de.benjaminseunig.simplemirror

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import de.benjaminseunig.simplemirror.ui.SimpleMirrorApp
import de.benjaminseunig.simplemirror.ui.theme.SimpleMirrorTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SimpleMirrorTheme {
                SimpleMirrorApp()
            }
        }
    }
}
