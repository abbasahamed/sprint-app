package com.sprint.health.showcase

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.sprint.health.ui.theme.SprintTheme

/**
 * Debug-only entry point for the Sprint Design System Showcase.
 * Strictly excluded from release builds.
 */
class DesignSystemShowcaseActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            SprintTheme {
                if (intent.getBooleanExtra("dial", false)) DialGallery(
                    intent.getLongExtra("steps", 8432), intent.getStringExtra("state") ?: "Available",
                    intent.getBooleanExtra("context", false)
                )
                else if (intent.getBooleanExtra("prototypes", false)) SprintDesignPrototypesGallery()
                else if (intent.getBooleanExtra("components", false)) ComponentGallery(intent.getIntExtra("section", 0))
                else if (intent.getBooleanExtra("motion", false)) SprintMotionGallery()
                else if (intent.getBooleanExtra("typography", false)) AthleticTypographyComparisonScreen()
                else DesignSystemShowcaseScreen()
            }
        }
    }
}
