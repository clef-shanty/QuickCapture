package com.sa.quickcapture

import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

class MainActivity : ComponentActivity() {
    private val vm: CaptureViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) handleIntent(intent)
        setContent {
            AppTheme {
                App(vm, onClose = { finish() })
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    override fun onPause() {
        super.onPause()
        vm.saveDraft()
    }

    private fun handleIntent(i: Intent?) {
        i ?: return
        i.getStringExtra("mode")?.let { name ->
            runCatching { Mode.valueOf(name) }.getOrNull()?.let(vm::switchMode)
        }
        if (i.action == Intent.ACTION_SEND) {
            val text = i.getStringExtra(Intent.EXTRA_TEXT)
            if (!text.isNullOrBlank()) vm.appendShared(text, i.getStringExtra(Intent.EXTRA_SUBJECT))
        }
    }
}

private enum class Screen { POPUP, FULL, SETTINGS }

/** The window is see-through; the pop-up draws a dimmed backdrop, the other screens are opaque. */
@Composable
fun App(vm: CaptureViewModel, onClose: () -> Unit) {
    fun home() = if (vm.popup) Screen.POPUP else Screen.FULL
    var screen by rememberSaveable {
        mutableStateOf(if (vm.prefs.treeUri == null) Screen.SETTINGS else home())
    }
    when (screen) {
        Screen.SETTINGS -> SettingsScreen(vm, onBack = { screen = home() })
        Screen.FULL -> CaptureScreen(vm, onSettings = { screen = Screen.SETTINGS })
        Screen.POPUP -> PopupCapture(
            vm,
            onExpand = { screen = Screen.FULL },
            onSettings = { screen = Screen.SETTINGS },
            onClose = onClose,
        )
    }
}

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val ctx = LocalContext.current
    val scheme = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        dark -> darkColorScheme(primary = Color(0xFFC4B5FF), onPrimary = Color(0xFF2A1377))
        else -> lightColorScheme(primary = Color(0xFF6D4AFF), onPrimary = Color.White)
    }
    MaterialTheme(colorScheme = scheme, content = content)
}
