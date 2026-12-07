package com.movement.trajectory

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.movement.trajectory.ui.navigation.AppNavigation
import com.movement.trajectory.ui.theme.TrajectoryTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            TrajectoryTheme {
                AppNavigation()
            }
        }
    }
}
