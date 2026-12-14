package com.joao.lume

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.joao.lume.ui.LumeAppRoot
import com.joao.lume.ui.LumeViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: LumeViewModel by viewModels {
        LumeViewModel.Factory((application as LumeApplication).container)
    }

    private var isPermissionPermanentlyDenied by mutableStateOf(false)
    private var showPermissionRationale by mutableStateOf(false)
    private var notificationPromptedThisSession = false

    private val audioPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            isPermissionPermanentlyDenied = false
            showPermissionRationale = false
            viewModel.refreshLibrary()
        } else {
            val perm = viewModel.requiredAudioPermission()
            val rationale = shouldShowRequestPermissionRationale(perm)
            showPermissionRationale = rationale
            isPermissionPermanentlyDenied = !rationale
        }
    }

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ ->
        // Playback works regardless; Media3 & Live Updates dynamically check permission at post time.
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }

        handleIncomingIntent(intent)

        setContent {
            LumeAppRoot(
                viewModel = viewModel,
                isPermissionPermanentlyDenied = isPermissionPermanentlyDenied,
                showPermissionRationale = showPermissionRationale,
                onRequestAudioPermission = ::requestAudioPermissionSafely,
                onOpenAppSettings = ::openAppSettings,
                onRequestNotificationPermissionIfNeeded = ::requestNotificationPermissionIfNeeded
            )
        }
    }

    override fun onResume() {
        super.onResume()
        // Re-check dynamically whenever returning from system settings (never trust stale cached grants)
        if (viewModel.hasAudioPermission()) {
            isPermissionPermanentlyDenied = false
            showPermissionRationale = false
            if (viewModel.allTracks.value.isEmpty()) {
                viewModel.refreshLibrary()
            }
        }
        viewModel.refreshSpotifyStatus()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_OPEN_NOW_PLAYING, false) == true) {
            viewModel.openNowPlaying()
        }
    }

    private fun requestAudioPermissionSafely() {
        val permission = viewModel.requiredAudioPermission()
        when {
            ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED -> {
                isPermissionPermanentlyDenied = false
                viewModel.refreshLibrary()
            }
            else -> {
                audioPermissionLauncher.launch(permission)
            }
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (notificationPromptedThisSession) return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val granted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) {
            notificationPromptedThisSession = true
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    private fun openAppSettings() {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", packageName, null)
        }
        startActivity(intent)
    }

    companion object {
        const val EXTRA_OPEN_NOW_PLAYING = "com.joao.lume.extra.OPEN_NOW_PLAYING"
    }
}
