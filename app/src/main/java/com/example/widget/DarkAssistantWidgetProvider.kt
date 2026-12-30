package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.example.R
import com.example.overlay.AssistantOverlayActivity
import com.example.overlay.OverlayUtils

class DarkAssistantWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (widgetId in appWidgetIds) {
            updateWidget(context, appWidgetManager, widgetId)
        }
    }

    companion object {
        fun updateWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            widgetId: Int
        ) {
            val views = RemoteViews(context.packageName, R.layout.widget_dark_assistant)

            val openOverlayIntent = Intent(context, AssistantOverlayActivity::class.java).apply {
                action = Intent.ACTION_ASSIST
                putExtra(OverlayUtils.EXTRA_AUTO_LISTEN, false)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val openOverlayPending = PendingIntent.getActivity(
                context,
                widgetId * 2,
                openOverlayIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val voiceIntent = Intent(context, AssistantOverlayActivity::class.java).apply {
                action = Intent.ACTION_ASSIST
                putExtra(OverlayUtils.EXTRA_AUTO_LISTEN, true)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val voicePending = PendingIntent.getActivity(
                context,
                widgetId * 2 + 1,
                voiceIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            views.setOnClickPendingIntent(R.id.widget_root, openOverlayPending)
            views.setOnClickPendingIntent(R.id.widget_mic_button, voicePending)

            appWidgetManager.updateAppWidget(widgetId, views)
        }
    }
}
