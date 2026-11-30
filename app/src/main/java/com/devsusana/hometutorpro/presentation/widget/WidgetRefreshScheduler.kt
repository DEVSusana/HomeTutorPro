package com.devsusana.hometutorpro.presentation.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import java.time.LocalDate
import java.time.ZoneId

/**
 * Schedules or cancels non-exact midnight widget refreshes so future-day classes
 * automatically enable their start button when the scheduled day arrives.
 */
internal object WidgetRefreshScheduler {

    private const val RQ_MIDNIGHT_REFRESH = 204

    fun scheduleMidnightRefresh(context: Context) {
        try {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val midnightMillis = LocalDate.now().plusDays(1)
                .atStartOfDay(ZoneId.systemDefault())
                .toInstant()
                .toEpochMilli()
            alarmManager.set(AlarmManager.RTC, midnightMillis, buildMidnightPendingIntent(context))
        } catch (_: Throwable) {
            // Ignored in unit tests or environments without AlarmManager
        }
    }

    fun cancelMidnightRefresh(context: Context) {
        try {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            alarmManager.cancel(buildMidnightPendingIntent(context))
        } catch (_: Throwable) {
            // Ignored in unit tests
        }
    }

    private fun buildMidnightPendingIntent(context: Context): PendingIntent {
        val ids = AppWidgetManager.getInstance(context).getAppWidgetIds(
            ComponentName(context, ClassTimerWidget::class.java)
        )
        val intent = Intent(context, ClassTimerWidget::class.java).apply {
            action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
            `package` = context.packageName
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
        }
        return PendingIntent.getBroadcast(
            context,
            RQ_MIDNIGHT_REFRESH,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
