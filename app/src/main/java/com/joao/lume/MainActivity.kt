package com.joao.lume

import android.Manifest
import android.app.Activity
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
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.joao.lume.ui.LumeAppRoot
import com.joao.lume.ui.LumeViewModel
import com.joao.lume.ui.SystemActionEvent
import kotlinx.coroutines.launch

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

    private val galleryPickerLauncher = registerForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.handleGalleryImagePicked(uri)
        }
    }

    private val backupExportLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            viewModel.performBackupExport(uri)
        }
    }

    private val backupImportLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.performBackupImport(uri)
        }
    }

    private val intentSenderLauncher = registerForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        viewModel.onSystemPermissionResult(result.resultCode == Activity.RESULT_OK)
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

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.systemEvents.collect { event ->
                    when (event) {
                        is SystemActionEvent.LaunchGalleryPicker -> {
                            galleryPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                        is SystemActionEvent.LaunchBackupExport -> {
                            backupExportLauncher.launch("lume_backup_v3.json")
                        }
                        SystemActionEvent.LaunchBackupImport -> {
                            backupImportLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                        }
                        is SystemActionEvent.RequestWriteOrDeletePermission -> {
                            val req = IntentSenderRequest.Builder(event.intentSender).build()
                            intentSenderLauncher.launch(req)
                        }
                    }
                }
            }
        }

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
        if (viewModel.hasAudioPermission()) {
            isPermissionPermanentlyDenied = false
            showPermissionRationale = false
            if (viewModel.allTracks.value.isEmpty()) {
                viewModel.refreshLibrary()
            }
        }
        // Silent status refresh on resume (no spurious toast)
        viewModel.refreshSpotifyStatus(silent = true)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.getBooleanExtra(EXTRA_OPEN_NOW_PLAYING, false)) {
            viewModel.openNowPlaying()
        }
        val dataUri = intent.data
        if (dataUri != null) {
            if (dataUri.scheme == "lume" && dataUri.host == "spotify-callback") {
                viewModel.handleSpotifyOAuthCallback(dataUri.toString())
                return
            }
            val rawUri = dataUri.toString()
            if (com.joao.lume.spotify.SpotifyLinkParser.containsSpotifyLink(rawUri)) {
                viewModel.openSpotifyLink(rawUri)
                return
            }
        }
        if (intent.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
            if (sharedText.isNotBlank()) {
                when {
                    com.joao.lume.spotify.SpotifyLinkParser.containsSpotifyLink(sharedText) -> {
                        viewModel.openSpotifyLink(sharedText)
                    }
                    com.joao.lume.data.youtube.YouTubeLinkParser.parse(sharedText).kind != com.joao.lume.data.youtube.YouTubeLinkKind.INVALID -> {
                        viewModel.saveYouTubeMusicLink(sharedText, linkedLocalTrackId = null)
                    }
                }
            }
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
