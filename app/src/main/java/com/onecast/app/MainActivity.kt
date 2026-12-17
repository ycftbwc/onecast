package com.onecast.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.Window
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.onecast.app.ui.OneCastViewModel
import com.onecast.app.ui.navigation.OneCastApp

fun applySystemBarsFullscreen(window: Window, fullscreen: Boolean) {
    val controller = WindowCompat.getInsetsController(window, window.decorView)
    if (fullscreen) {
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
    } else {
        controller.show(WindowInsetsCompat.Type.systemBars())
    }
}

class MainActivity : ComponentActivity() {
    private val viewModel: OneCastViewModel by viewModels()

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        val grantedAudio = grants[Manifest.permission.READ_MEDIA_AUDIO] == true ||
            grants[Manifest.permission.READ_EXTERNAL_STORAGE] == true
        if (grantedAudio) {
            viewModel.rescanLocalFolders()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)

        requestRuntimePermissionsIfNeeded()
        handleIntent(intent)

        setContent {
            OneCastApp(viewModel = viewModel)
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && viewModel.settings.value.alwaysFullscreen) {
            applySystemBarsFullscreen(window, true)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        val dataUri = intent?.data?.toString() ?: return
        val titleHint = intent.data?.lastPathSegment ?: "Opened Audio"
        viewModel.handleIncomingUri(dataUri, titleHint)
    }

    private fun requestRuntimePermissionsIfNeeded() {
        fun missing(permission: String): String? = permission.takeIf {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        val toRequest = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            listOf(Manifest.permission.POST_NOTIFICATIONS, Manifest.permission.READ_MEDIA_AUDIO).mapNotNull { missing(it) }
        } else {
            listOf(Manifest.permission.READ_EXTERNAL_STORAGE).mapNotNull { missing(it) }
        }
        if (toRequest.isNotEmpty()) permissionLauncher.launch(toRequest.toTypedArray()) else viewModel.rescanLocalFolders()
    }
}
