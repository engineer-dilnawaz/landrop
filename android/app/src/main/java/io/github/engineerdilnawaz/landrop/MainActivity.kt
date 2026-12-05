package io.github.engineerdilnawaz.landrop

import android.Manifest
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.mutableStateOf
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import io.github.engineerdilnawaz.landrop.ui.App
import io.github.engineerdilnawaz.landrop.ui.LanDropTheme

/** The one screen: the splash with LANDrop's mark, then the app. */
class MainActivity : ComponentActivity() {
    /** Where a notification asked to go ("chat/<id>", "devices"). */
    private val route = mutableStateOf<String?>(null)
    private val askNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        route.value = intent.getStringExtra(ROUTE)
        LanDropService.start(this)
        askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        val app = application as LanDropApp
        setContent { LanDropTheme { App(app, route) } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.getStringExtra(ROUTE)?.let { route.value = it }
    }

    companion object {
        const val ROUTE = "route"
    }
}
