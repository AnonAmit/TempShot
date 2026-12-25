package dev.tempshot

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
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
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.tempshot.core.MAX_BATCH
import dev.tempshot.core.Origin
import dev.tempshot.ui.Event
import dev.tempshot.ui.TempShotUI
import dev.tempshot.ui.TempShotViewModel
import dev.tempshot.ui.theme.AppTheme
import dev.tempshot.ui.theme.TempShotTheme

class MainActivity : ComponentActivity() {
    private val model: TempShotViewModel by viewModels()
    private val picker = registerForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(MAX_BATCH)) {
        model.selected(it, Origin.PICKER)
    }
    private val documents = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) {
        model.selected(it, Origin.DOCUMENT)
    }
    private val folder = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { tree ->
        if (tree != null) model.folder(tree)
    }
    private val removeOriginal = registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
        model.originalResult(it.resultCode == Activity.RESULT_OK)
    }
    private val requestNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        model.notificationResult(it)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(false)
        if (savedInstanceState == null) handleShare(intent)
        setContent {
            val settings by model.settings.collectAsStateWithLifecycle()
            val dark = when (settings?.theme ?: AppTheme.SYSTEM) {
                AppTheme.DARK -> true
                AppTheme.LIGHT -> false
                AppTheme.SYSTEM -> isSystemInDarkTheme()
            }
            LaunchedEffect(dark) {
                val style = SystemBarStyle.auto(0, 0) { dark }
                enableEdgeToEdge(style, style)
            }
            TempShotTheme(dark) { TempShotUI(model, ::externalAction) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleShare(intent)
    }

    private fun handleShare(incoming: Intent) {
        if (incoming.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        if (incoming.action == Intent.ACTION_SEND || incoming.action == Intent.ACTION_SEND_MULTIPLE) {
            model.receive(incoming)
            // Drop the stream on a cold start. onNewIntent doesn't replace getIntent(),
            // so a warm share must preserve the original launcher task and categories.
            if (incoming === intent) {
                setIntent(Intent(this, MainActivity::class.java).setAction(Intent.ACTION_MAIN)
                    .addCategory(Intent.CATEGORY_LAUNCHER))
            }
        }
    }

    override fun onResume() {
        super.onResume()
        model.onResume()
    }

    private fun externalAction(event: Event) {
        try {
            when (event) {
                is Event.Pick -> when (event.origin) {
                    Origin.PICKER -> picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    Origin.DOCUMENT -> documents.launch(arrayOf("image/*"))
                    Origin.TREE -> folder.launch(null)
                    else -> Unit
                }
                is Event.RemoveOriginal -> removeOriginal.launch(IntentSenderRequest.Builder(event.request).build())
                is Event.Share -> startActivity(event.chooser)
                Event.AllowNotification -> if (Build.VERSION.SDK_INT >= 33) {
                    requestNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
                Event.NotificationSettings -> startActivity(
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
                )
                is Event.Message -> Unit
            }
        } catch (_: ActivityNotFoundException) {
            model.message("This Android action isn’t available here. Try another option.")
        } catch (_: SecurityException) {
            model.message("Access expired. Please select the file again.")
        }
    }
}
