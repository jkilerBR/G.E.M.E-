package com.example.overlay

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object OverlayUtils {
    const val EXTRA_AUTO_LISTEN = "com.example.overlay.EXTRA_AUTO_LISTEN"
    const val EXTRA_INITIAL_TAB = "com.example.overlay.EXTRA_INITIAL_TAB"

    private val _isBubbleActive = MutableStateFlow(false)
    val isBubbleActive: StateFlow<Boolean> = _isBubbleActive.asStateFlow()

    internal fun setBubbleActive(active: Boolean) {
        _isBubbleActive.value = active
    }

    fun canDrawOverlays(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Settings.canDrawOverlays(context)
        } else {
            true
        }
    }

    fun buildOverlayPermissionIntent(context: Context): Intent {
        return Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    fun openOverlayPermissionSettings(context: Context): Boolean {
        return runCatching {
            context.startActivity(buildOverlayPermissionIntent(context))
            true
        }.getOrElse {
            runCatching {
                val fallback = Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:${context.packageName}")
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(fallback)
                true
            }.getOrDefault(false)
        }
    }

    fun launchAssistantOverlay(context: Context, autoListen: Boolean = true) {
        val intent = Intent(context, AssistantOverlayActivity::class.java).apply {
            action = Intent.ACTION_ASSIST
            putExtra(EXTRA_AUTO_LISTEN, autoListen)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        runCatching {
            context.startActivity(intent)
        }
    }

    fun startFloatingBubble(context: Context): Boolean {
        if (!canDrawOverlays(context)) {
            return false
        }
        return runCatching {
            context.startService(Intent(context, DarkOverlayService::class.java))
            true
        }.getOrDefault(false)
    }

    fun stopFloatingBubble(context: Context) {
        runCatching {
            context.stopService(Intent(context, DarkOverlayService::class.java))
        }
        setBubbleActive(false)
    }
}
