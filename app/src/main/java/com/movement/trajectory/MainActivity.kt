package com.movement.trajectory

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import com.movement.trajectory.ui.navigation.AppNavigation
import com.movement.trajectory.ui.theme.TrajectoryTheme

class MainActivity : AppCompatActivity() {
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
